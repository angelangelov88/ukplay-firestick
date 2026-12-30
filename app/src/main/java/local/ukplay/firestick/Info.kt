package local.ukplay.firestick

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.Html
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// A programme's summary, picture and access services, as freeview.co.uk shows them when a
// programme is picked in its guide. The day feed (see Guide) doesn't carry these, so they
// are fetched one programme at a time, when ≡ opens the info panel.
data class ProgrammeInfo(
    val summary: String,
    val picture: Bitmap?,
    val subtitles: Boolean,
    val audioDescription: Boolean,
    val signing: Boolean,
    val guidance: String,
)

object Info {
    private const val DETAILS = "https://www.freeview.co.uk/api/program?pid="
    // img.freeviewplay.tv refuses requests from apps; the same pictures are on .net.
    private const val PICTURES = "https://img.freeviewplay.net/"
    private const val PICTURE_WIDTH = 480
    private const val KEEP = 60

    // The last KEEP programmes looked at, by programme id.
    private val cache = object : LinkedHashMap<String, ProgrammeInfo>(KEEP, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ProgrammeInfo>) = size > KEEP
    }

    // Blocks: call it off the main thread. null when freeview.co.uk can't be reached.
    // serviceId: the channel's id in the feed; without it the access services are missing.
    fun load(programmeId: String, serviceId: String): ProgrammeInfo? {
        synchronized(cache) { cache[programmeId] }?.let { return it }
        val info = try {
            val json = read(DETAILS + Uri.encode(programmeId) + "&sid=" + Uri.encode(serviceId)) ?: return null
            val programme = JSONObject(json).getJSONObject("data").getJSONArray("programs").getJSONObject(0)
            val synopsis = programme.optJSONObject("synopsis")
            val summary = listOf("long", "medium", "short")
                .map { synopsis?.optString(it).orEmpty() }
                .firstOrNull { it.isNotBlank() }
                .orEmpty()
            val access = programme.optJSONArray("events")?.optJSONObject(0)
                ?.optJSONObject("access_services")?.optJSONObject("tv")
            val pictureId = programme.optString("image_url").substringAfterLast('/', "")
            ProgrammeInfo(
                clean(summary),
                if (pictureId.isEmpty()) null else picture(pictureId),
                access?.optBoolean("subtitles") == true,
                access?.optBoolean("audio_description") == true,
                access?.optBoolean("signing") == true,
                // For example "Contains strong language"; usually empty.
                clean(programme.optJSONObject("parental_guidance")?.optString("explanatory_text").orEmpty()),
            )
        } catch (_: Exception) {
            return null
        }
        synchronized(cache) { cache[programmeId] = info }
        return info
    }

    // Entities such as &amp; decoded, and the "[AD,S,SL]" access tags at the end dropped:
    // the panel shows those itself.
    @Suppress("DEPRECATION")  // the newer form needs Android 7; minSdk is 5.1
    private fun clean(text: String): String =
        Html.fromHtml(text).toString()
            .replace(Regex("""\s*\[[A-Z,]+]\s*$"""), "")
            .trim()

    private fun picture(id: String): Bitmap? =
        try {
            val connection = URL("$PICTURES$id?w=$PICTURE_WIDTH").openConnection() as HttpURLConnection
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            try {
                if (connection.responseCode != 200) null else connection.inputStream.use { BitmapFactory.decodeStream(it) }
            } finally {
                connection.disconnect()
            }
        } catch (_: Exception) {
            null
        }

    private fun read(link: String): String? {
        val connection = URL(link).openConnection() as HttpURLConnection
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        return try {
            if (connection.responseCode != 200) null else connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
