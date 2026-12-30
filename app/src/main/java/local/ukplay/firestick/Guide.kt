package local.ukplay.firestick

import android.content.Context
import android.net.Uri
import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

// One programme. Times are milliseconds since 1970 (UTC).
// catchUp: a link that opens it in the broadcaster's app, or "" (see catchUpLink).
// catchUpUntil: when it leaves the broadcaster's catch-up, or 0 if it isn't on it.
// id: the feed's programme id, for its summary (see Info); "" in listings saved before 1.10.
data class Programme(
    val start: Long,
    val end: Long,
    val title: String,
    val subtitle: String,
    val catchUp: String,
    val catchUpUntil: Long,
    val id: String,
)

// The TV listings, from the guide feed behind freeview.co.uk (no sign-up needed): one
// download per day covers every channel (about 2 MB), and only our channels are kept.
// The feed has the last 7 days and tomorrow. Each day is kept on the stick for 30 days,
// so the guide builds up a month of history. Recent days are fetched again every 6 hours.
// The feed is per region (see Regions); each region's days are kept in their own folder.
object Guide {
    private const val FEED = "https://www.freeview.co.uk/api/tv-guide?nid="
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    private const val FRESH_MS = 6 * 60 * 60 * 1000L
    private const val FEED_DAYS_BACK = 7
    const val KEEP_DAYS = 30
    // Cache files are "<version>-<day>.json"; a new version drops the old files.
    private const val CACHE_VERSION = "c5"
    private const val SERVICES_KEY = "_services"

    // The last listings the guide loaded, for the player's info bar.
    @Volatile
    var latest: List<List<Programme>> = emptyList()

    // Per channel name, the feed id its listings came from, for the programme details (Info).
    @Volatile
    private var serviceIds: Map<String, String> = emptyMap()

    // The feed id for the channel's programme details.
    fun serviceId(channel: Channel): String = serviceIds[channel.name] ?: channel.serviceIds.firstOrNull().orEmpty()

    // For each channel in Channels.ALL (same order), its programmes sorted by start.
    // withPast: also the 7 days back the feed has (slower the first time: ~2 MB a day).
    // Throws only when there is nothing at all, not even an old copy.
    fun load(context: Context, withPast: Boolean): List<List<Programme>> {
        val today = System.currentTimeMillis() / DAY_MS * DAY_MS
        val networkId = Regions.current(context).networkId
        // In the app's files, not its cache: clearing the Fire TV's caches would lose the history.
        val dir = File(context.filesDir, "guide/$networkId").apply { mkdirs() }
        moveOldCache(File(context.cacheDir, "guide"), File(context.filesDir, "guide"))
        val kept = HashMap<Long, File>()
        dir.listFiles()?.forEach { file ->
            val day = file.nameWithoutExtension.removePrefix("$CACHE_VERSION-").toLongOrNull()
            if (!file.name.startsWith("$CACHE_VERSION-") || day == null || day < today - KEEP_DAYS * DAY_MS) {
                file.delete()
            } else {
                kept[day] = file
            }
        }

        // Newest first, so today shows up even if the network goes during the past days.
        val fetchDays = (if (withPast) (1 downTo -FEED_DAYS_BACK) else (1 downTo 0)).map { today + it * DAY_MS }
        var lastError: Exception? = null
        for (day in fetchDays) {
            val file = File(dir, "$CACHE_VERSION-$day.json")
            // Days 2+ back no longer change much: fetched once a day is plenty.
            val maxAge = if (day >= today - DAY_MS) FRESH_MS else DAY_MS
            // Saved before a channel was added, or before 1.10 kept programme ids: fetch it again.
            if (file.exists() && System.currentTimeMillis() - file.lastModified() < maxAge && isComplete(file)) continue
            try {
                file.writeText(toJson(download(networkId, day)).toString())
                kept[day] = file
            } catch (error: Exception) {
                // Keep any older copy of that day.
                lastError = error
            }
        }

        val merged = Channels.ALL.map { HashMap<Long, Programme>() }
        var anyDay = false
        for ((_, file) in kept.toSortedMap()) {
            val channels = try {
                val root = JSONObject(file.readText())
                // Newest day last, so its ids win.
                root.optJSONObject(SERVICES_KEY)?.let { ids ->
                    serviceIds = serviceIds + ids.keys().asSequence().associateWith { ids.getString(it) }
                }
                fromJson(root)
            } catch (error: Exception) {
                file.delete()
                lastError = error
                continue
            }
            anyDay = true
            channels.forEachIndexed { index, programmes ->
                for (programme in programmes) merged[index][programme.start] = programme
            }
        }
        if (!anyDay) throw lastError ?: IllegalStateException("No listings")
        return merged.map { byStart -> byStart.values.sortedBy { it.start } }
    }

    // One channel of a day's listings, with the feed id it came from ("" if none).
    private class Found(val serviceId: String, val programmes: List<Programme>)

    // One service in the feed: its id, its name (for example "BBC ONE EastHD") and programmes.
    private class Service(val id: String, val title: String, val programmes: List<Programme>)

    // Downloads one day (dayStart: a UTC midnight, the only start the feed answers) and
    // keeps our channels, reading the reply as it arrives so the 2 MB isn't held at once.
    private fun download(networkId: Int, dayStart: Long): List<Found> {
        val connection = URL("$FEED$networkId&start=${dayStart / 1000}").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 30000
            connection.readTimeout = 60000
            if (connection.responseCode != 200) throw IllegalStateException("HTTP ${connection.responseCode}")
            // In the feed's order.
            val services = ArrayList<Service>()
            // An empty reply (a day the feed doesn't have) fails here as an end-of-file error.
            JsonReader(InputStreamReader(connection.inputStream, Charsets.UTF_8)).use { reader ->
                readRoot(reader, services)
            }
            val withProgrammes = services.filter { it.programmes.isNotEmpty() }
            if (withProgrammes.isEmpty()) throw IllegalStateException("Empty guide")
            // The first of each channel's ids, or else names, that has programmes.
            return Channels.ALL.map { channel ->
                val service = channel.serviceIds.firstNotNullOfOrNull { id -> withProgrammes.firstOrNull { it.id == id } }
                    ?: channel.titles.firstNotNullOfOrNull { title -> withProgrammes.firstOrNull { title.containsMatchIn(it.title) } }
                if (service == null) Found("", emptyList()) else Found(service.id, service.programmes)
            }
        } finally {
            connection.disconnect()
        }
    }

    private val wantedIds = Channels.ALL.flatMap { it.serviceIds }.toSet()
    private val wantedTitles = Channels.ALL.flatMap { it.titles }

    private fun isWanted(id: String, title: String): Boolean =
        id in wantedIds || wantedTitles.any { it.containsMatchIn(title) }

    // {"status":…, "data":{"programs":[{"service_id":…, "title":…, "events":[…]}, …]}}
    private fun readRoot(reader: JsonReader, out: MutableList<Service>) {
        reader.beginObject()
        while (reader.hasNext()) {
            if (reader.nextName() != "data") {
                reader.skipValue()
                continue
            }
            reader.beginObject()
            while (reader.hasNext()) {
                if (reader.nextName() != "programs") {
                    reader.skipValue()
                    continue
                }
                reader.beginArray()
                while (reader.hasNext()) readService(reader, out)
                reader.endArray()
            }
            reader.endObject()
        }
        reader.endObject()
    }

    private fun readService(reader: JsonReader, out: MutableList<Service>) {
        var serviceId = ""
        var title = ""
        var events: List<Programme>? = null
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "service_id" -> serviceId = reader.nextString()
                "title" -> title = if (reader.peek() == JsonToken.STRING) reader.nextString() else "".also { reader.skipValue() }
                // service_id and title come first in the feed; if not, events are read
                // anyway and dropped below.
                "events" -> if (serviceId.isEmpty() || title.isEmpty() || isWanted(serviceId, title)) {
                    events = readEvents(reader)
                } else {
                    reader.skipValue()
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        val list = events
        if (list != null && isWanted(serviceId, title)) out.add(Service(serviceId, title, list))
    }

    private fun readEvents(reader: JsonReader): List<Programme> {
        val list = ArrayList<Programme>()
        reader.beginArray()
        while (reader.hasNext()) {
            var id = ""
            var title = ""
            var subtitle = ""
            var start = ""
            var duration = ""
            var onDemand = Pair("", 0L)
            reader.beginObject()
            while (reader.hasNext()) {
                val name = reader.nextName()
                if (reader.peek() == JsonToken.NULL) {
                    reader.skipValue()
                    continue
                }
                when (name) {
                    "program_id" -> id = reader.nextString()
                    "main_title" -> title = reader.nextString()
                    "secondary_title" -> subtitle = reader.nextString()
                    "start_time" -> start = reader.nextString()
                    "duration" -> duration = reader.nextString()
                    "on_demand" -> onDemand = readOnDemand(reader)
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            val startMs = parseTime(start) ?: continue
            val lengthMs = parseDuration(duration)
            if (lengthMs <= 0) continue
            // The feed often repeats the title as the "episode" title.
            if (subtitle == title) subtitle = ""
            list.add(Programme(startMs, startMs + lengthMs, title, subtitle, onDemand.first, onDemand.second, id))
        }
        reader.endArray()
        return list
    }

    // "on_demand": {"end_of_availability": "…", "player_links": {"tv": {"program_url": "…"}}}
    // → the app link (see catchUpLink) and when it stops being available.
    private fun readOnDemand(reader: JsonReader): Pair<String, Long> {
        var until = 0L
        var url = ""
        reader.beginObject()
        while (reader.hasNext()) {
            val name = reader.nextName()
            if (reader.peek() == JsonToken.NULL) {
                reader.skipValue()
                continue
            }
            when (name) {
                "end_of_availability" -> until = parseTime(reader.nextString()) ?: 0L
                "player_links" -> {
                    reader.beginObject()
                    while (reader.hasNext()) {
                        if (reader.nextName() != "tv" || reader.peek() != JsonToken.BEGIN_OBJECT) {
                            reader.skipValue()
                            continue
                        }
                        reader.beginObject()
                        while (reader.hasNext()) {
                            if (reader.nextName() == "program_url" && reader.peek() == JsonToken.STRING) {
                                url = reader.nextString()
                            } else {
                                reader.skipValue()
                            }
                        }
                        reader.endObject()
                    }
                    reader.endObject()
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return Pair(catchUpLink(url), until)
    }

    // The feed's links are for TV sets with Freeview Play; turned here into links the
    // Fire TV apps take:
    // BBC: …/iplayer.aitx?deeplink=tv/playback/urn:bbc:iplayer:episode:m0035vzx
    //   → the iPlayer TV app with that deeplink (as the Fire TV's own live guide does).
    // Channel 4: ait.channel4.com/ait/content?brand=brassed-off&programme=20051-001
    //   → channel4.com/programmes/brassed-off/on-demand/20051-001.
    // ITV: aitlauncher.10ft.itv.com/…/content/1_8694_10729.001 (a production id)
    //   → ITVX's own episode page, app.10ft.itv.com/amazonfiretv/vod/?productionId=….
    //   ITVX loads a link unchanged only when it has intent=programme; the page ignores that.
    private fun catchUpLink(url: String): String {
        if (url.isEmpty()) return ""
        val uri = Uri.parse(url)
        if (url.contains("bbctvapps.co.uk")) {
            val deeplink = uri.getQueryParameter("deeplink") ?: return ""
            return Channels.IPLAYER_TV_APP + "?deeplink=" + deeplink
        }
        if (url.contains("ait.channel4.com")) {
            val brand = uri.getQueryParameter("brand") ?: return ""
            val programme = uri.getQueryParameter("programme") ?: return ""
            return "https://www.channel4.com/programmes/$brand/on-demand/$programme"
        }
        if (url.contains("aitlauncher.10ft.itv.com")) {
            val productionId = uri.lastPathSegment ?: return ""
            return "https://app.10ft.itv.com/amazonfiretv/vod/?productionId=$productionId&intent=programme"
        }
        return ""
    }

    // For example "2026-12-29T21:00:00+0000".
    private fun parseTime(text: String): Long? =
        try {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).parse(text)?.time
        } catch (_: Exception) {
            null
        }

    private val durationPattern = Regex("""PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?""")

    // For example "PT1H25M" or "PT27M30S", in milliseconds.
    private fun parseDuration(text: String): Long {
        val match = durationPattern.matchEntire(text) ?: return 0
        val (hours, minutes, seconds) = match.destructured
        return ((hours.toLongOrNull() ?: 0) * 3600 + (minutes.toLongOrNull() ?: 0) * 60 + (seconds.toLongOrNull() ?: 0)) * 1000
    }

    // The cache: per channel name (so the guide's order can change), an array of
    // [start, end, title, subtitle, catchUp, catchUpUntil, id]; and under SERVICES_KEY, per
    // channel name, the feed id the listings came from.
    private fun toJson(channels: List<Found>): JSONObject {
        val root = JSONObject()
        val ids = JSONObject()
        Channels.ALL.forEachIndexed { index, channel ->
            val array = JSONArray()
            for (p in channels[index].programmes) {
                array.put(JSONArray().put(p.start).put(p.end).put(p.title).put(p.subtitle).put(p.catchUp).put(p.catchUpUntil).put(p.id))
            }
            root.put(channel.name, array)
            if (channels[index].serviceId.isNotEmpty()) ids.put(channel.name, channels[index].serviceId)
        }
        root.put(SERVICES_KEY, ids)
        return root
    }

    // Before 1.16 the days were kept in the cache's guide/ folder, and were always Cambs & Beds.
    private fun moveOldCache(oldDir: File, guideDir: File) {
        val old = oldDir.listFiles { file -> file.isFile } ?: return
        val target = File(guideDir, Regions.CAMBS_AND_BEDS.networkId.toString()).apply { mkdirs() }
        for (file in old) {
            val moved = File(target, file.name)
            if (moved.exists() || !file.renameTo(moved)) file.delete()
        }
        oldDir.delete()
    }

    // In Channels.ALL order; a channel the file doesn't have gets no programmes.
    private fun fromJson(root: JSONObject): List<List<Programme>> =
        Channels.ALL.map { channel ->
            val array = root.optJSONArray(channel.name) ?: JSONArray()
            (0 until array.length()).map { i ->
                val item = array.getJSONArray(i)
                Programme(item.getLong(0), item.getLong(1), item.getString(2), item.getString(3), item.getString(4), item.getLong(5), item.optString(6, ""))
            }
        }

    // Every channel there, each programme with its id (the 7th item), and the feed ids.
    private fun isComplete(file: File): Boolean =
        try {
            val root = JSONObject(file.readText())
            // Saved before 1.16, without the feed ids: fetched again.
            root.has(SERVICES_KEY) && Channels.ALL.all { channel ->
                val array = root.optJSONArray(channel.name)
                array != null && (array.length() == 0 || array.getJSONArray(0).length() > 6)
            }
        } catch (_: Exception) {
            false
        }
}
