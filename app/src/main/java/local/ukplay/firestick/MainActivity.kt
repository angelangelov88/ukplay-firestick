package local.ukplay.firestick

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// The guide: one row per channel, two hours across, as on Freely, from up to 30 days back
// to tomorrow. The remote moves a yellow box: Up/Down change channel, Left/Right the
// programme, « / » a day back or forward, Play/Pause back to now.
// OK on a programme on now or later watches the channel live: in ukPLAY's player when
// it has a stream address, else in its broadcaster's app (Hold OK always uses the app).
// OK on a past programme opens it on the broadcaster's catch-up. ≡ shows the chosen
// programme's picture and summary in place of the rows; ≡ or Back hides them.
// Hold ≡: the channel menu, to star the channel (My channels, see Favourites), move it in
// the list shown, as in tPLAY, or open Settings (region, channel order). Hold ▶❚❚ shows
// only My channels. The first start opens Settings to choose the region.
class MainActivity : Activity() {

    companion object {
        private const val MINUTE = 60_000L
        private const val DAY = 24 * 60 * MINUTE
        private const val SLOT = 30 * MINUTE
        private const val WINDOW = 4 * SLOT
        private const val RELOAD_MS = 60 * MINUTE
        private const val SEARCH_PRESS_MS = 6_000L  // as long as the message shows
        private const val RESET_LABEL = "Put all channels back in ukPLAY's order"
        private val UK: TimeZone = TimeZone.getTimeZone("Europe/London")

        // "21:05", UK time.
        fun time(ms: Long): String = format("H:mm", ms)

        fun format(pattern: String, ms: Long): String =
            SimpleDateFormat(pattern, Locale.UK).apply { timeZone = UK }.format(Date(ms))

        // The half hour at or before ms.
        fun floorSlot(ms: Long): Long = ms / SLOT * SLOT
    }

    private val main = Handler(Looper.getMainLooper())
    private var programmes: List<List<Programme>> = Channels.ALL.map { emptyList() }
    private var loadedAt = 0L
    // The region the listings shown are for (see Regions).
    private var loadedNetwork = 0
    private var loading = false
    private var channelIndex = 0
    // The first channel shown: the rows scroll when they don't all fit.
    private var firstRow = 0
    private var focusTime = System.currentTimeMillis()
    private var windowStart = floorSlot(focusTime)
    // True while the box is on the programme on now: the guide then moves on with time.
    private var followNow = true
    private var okHandled = false
    private var menuHandled = false
    private var playHandled = false
    private lateinit var favourites: Favourites

    // Hold ≡: the channel menu's rows and what each does, the row the remote is on, and
    // whether "back to ukPLAY's order" was pressed once (it needs a second OK).
    private var options: List<Pair<String, () -> Unit>> = emptyList()
    private var optionIndex = 0
    private var resetArmed = false

    // Moving a channel: the list being reordered (the channel is channelIndex), and the
    // order before, to save or put back.
    private var moving: MutableList<Int>? = null

    // A programme not on catch-up: the first OK explains, a second OK within
    // SEARCH_PRESS_MS opens the app to search for it there.
    private var searchOffer: Programme? = null
    private var searchOfferAt = 0L

    // ≡: the info panel is up, showing infoFor (null: nothing yet, or load again).
    private var infoOpen = false
    private var infoFor: Programme? = null

    private lateinit var rows: LinearLayout
    private lateinit var timeHeader: FrameLayout
    private lateinit var status: TextView
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var temperature: TextView
    private lateinit var listName: TextView
    private lateinit var optionsBox: LinearLayout
    private lateinit var info: View
    private lateinit var infoPicture: ImageView
    private lateinit var infoAccess: TextView
    private lateinit var infoSummary: TextView

    // Every 30 seconds: the clock, the "now" mark, and a reload once an hour.
    private val tick = object : Runnable {
        override fun run() {
            clock.text = time(System.currentTimeMillis())
            date.text = format("EEE d MMM", System.currentTimeMillis())
            val degrees = Weather.temperature
            temperature.text = degrees
            temperature.visibility = if (degrees.isEmpty()) View.GONE else View.VISIBLE
            render()
            if (System.currentTimeMillis() - loadedAt > RELOAD_MS) reload()
            main.postDelayed(this, 30_000)
        }
    }

    private val clearStatus = Runnable { status.text = "" }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        rows = findViewById(R.id.rows)
        timeHeader = findViewById(R.id.timeHeader)
        status = findViewById(R.id.status)
        clock = findViewById(R.id.clock)
        date = findViewById(R.id.date)
        temperature = findViewById(R.id.temperature)
        listName = findViewById(R.id.listName)
        favourites = Favourites(this)
        if (favourites.onlyMine) {
            val mine = favourites.indexes()
            if (mine.isEmpty()) favourites.onlyMine = false else channelIndex = mine.first()
        }
        if (!favourites.onlyMine) channelIndex = favourites.allIndexes().first()
        if (Regions.saved(this) == null) {
            // Versions before 1.16 always showed Cambs & Beds: an update keeps it. They kept
            // the listings in the cache, and saved My channels and the order.
            val updated = File(cacheDir, "guide").exists() || getSharedPreferences("favourites", MODE_PRIVATE).all.isNotEmpty()
            if (updated) {
                Regions.save(this, Regions.CAMBS_AND_BEDS)
            } else {
                startActivity(Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_FIRST_RUN, true))
            }
        }
        optionsBox = findViewById(R.id.options)
        info = findViewById(R.id.info)
        infoPicture = findViewById(R.id.infoPicture)
        infoAccess = findViewById(R.id.infoAccess)
        infoSummary = findViewById(R.id.infoSummary)
        Weather.start(this)
        Updates.check(this) { runOnUiThread { render() } }
        // Drawn again once the rows have their width.
        rows.post { render() }
    }

    override fun onResume() {
        super.onResume()
        // Settings may have changed the lists, their order or the region.
        favourites = Favourites(this)
        if (favourites.onlyMine && favourites.indexes().isEmpty()) favourites.onlyMine = false
        if (channelIndex !in shown()) channelIndex = shown().first()
        if (loadedNetwork != 0 && loadedNetwork != Regions.current(this).networkId) startOver()
        // Once a day or so, a new version: the top bar says so (see Updates).
        Updates.check(this) { runOnUiThread { render() } }
        main.removeCallbacks(tick)
        tick.run()
    }

    // Another region: its listings replace the old ones, loaded as on the first start.
    private fun startOver() {
        programmes = Channels.ALL.map { emptyList() }
        Guide.latest = emptyList()
        loadedAt = 0L
        loadedNetwork = 0
        infoOpen = false
        infoFor = null
        goToNow()
    }

    override fun onPause() {
        super.onPause()
        main.removeCallbacks(tick)
    }

    // Today and tomorrow first, so the guide shows quickly; then the past week.
    private fun reload() {
        // First start: nothing until the region is chosen.
        if (loading || Regions.saved(this) == null) return
        loading = true
        val first = loadedAt == 0L
        val region = Regions.current(this)
        if (first) showStatus("Loading today's TV guide for ${region.name}…", false)
        Thread {
            if (first) {
                val quick = try {
                    Guide.load(this, false)
                } catch (_: Exception) {
                    null
                }
                if (quick != null) main.post { if (isRegion(region)) applyListings(quick, region) }
            }
            val full = try {
                Guide.load(this, true)
            } catch (_: Exception) {
                null
            }
            main.post {
                loading = false
                if (!isRegion(region)) {
                    // The region changed while loading: load the new one.
                    reload()
                } else if (full != null) {
                    applyListings(full, region)
                } else if (loadedAt == 0L) {
                    // Try again at the next tick that is a minute later.
                    loadedAt = System.currentTimeMillis() - RELOAD_MS + MINUTE
                    showStatus("Can't load the TV guide. Check the internet; trying again in a minute. OK still plays the channel.", false)
                    render()
                }
            }
        }.start()
    }

    private fun isRegion(region: Region): Boolean = Regions.current(this) == region

    private fun applyListings(result: List<List<Programme>>, region: Region) {
        programmes = result
        Guide.latest = result
        loadedAt = System.currentTimeMillis()
        loadedNetwork = region.networkId
        if (status.text.startsWith("Loading") || status.text.startsWith("Can't load")) status.text = ""
        render()
    }

    // The programme the yellow box is on in a row: the one on at focusTime, else the next.
    private fun selected(index: Int): Programme? {
        val list = programmes[index]
        return list.firstOrNull { it.start <= focusTime && focusTime < it.end }
            ?: list.firstOrNull { it.start > focusTime }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (moving != null) return movingKey(event)
        if (options.isNotEmpty()) return optionsKey(event)
        val isDown = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (isDown) {
                    val step = if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP) -1 else 1
                    val shown = shown()
                    val at = shown.indexOf(channelIndex).coerceAtLeast(0)
                    channelIndex = shown[(at + step).coerceIn(0, shown.size - 1)]
                    render()
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (isDown) move(event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
                return true
            }
            KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                if (isDown) jumpDay(if (event.keyCode == KeyEvent.KEYCODE_MEDIA_REWIND) -1 else 1)
                return true
            }
            // Short press: back to now; held: All channels / My channels.
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY -> {
                if (isDown && event.repeatCount == 0) {
                    playHandled = false
                } else if (isDown && event.isLongPress && !playHandled) {
                    playHandled = true
                    switchList()
                } else if (event.action == KeyEvent.ACTION_UP && !playHandled) {
                    playHandled = true
                    goToNow()
                }
                return true
            }
            // Short press: watch (or catch-up); held: the app.
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (isDown && event.repeatCount == 0) {
                    okHandled = false
                } else if (isDown && event.isLongPress && !okHandled) {
                    okHandled = true
                    openInApp()
                } else if (event.action == KeyEvent.ACTION_UP && !okHandled) {
                    okHandled = true
                    pressOk()
                }
                return true
            }
            // Short press: the info panel; held: the channel menu.
            KeyEvent.KEYCODE_MENU -> {
                if (isDown && event.repeatCount == 0) {
                    menuHandled = false
                } else if (isDown && event.isLongPress && !menuHandled) {
                    menuHandled = true
                    openOptions()
                } else if (event.action == KeyEvent.ACTION_UP && !menuHandled) {
                    menuHandled = true
                    infoOpen = !infoOpen
                    infoFor = null
                    render()
                }
                return true
            }
            KeyEvent.KEYCODE_BACK -> {
                if (!infoOpen) return super.dispatchKeyEvent(event)
                if (event.action == KeyEvent.ACTION_UP) {
                    infoOpen = false
                    infoFor = null
                    render()
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    // The channels in the guide, in the viewer's order: all of them, or only My channels.
    private fun shown(): List<Int> = moving ?: favourites.shown()

    // Hold ≡: what can be done with the channel the remote is on.
    private fun openOptions() {
        val channel = Channels.ALL[channelIndex]
        val list = if (favourites.onlyMine) "My channels" else "all channels"
        val items = mutableListOf<Pair<String, () -> Unit>>()
        items += (if (favourites.contains(channel)) "Remove from My channels" else "★  Add to My channels") to { toggleFavourite() }
        if (favourites.shown().size > 1) items += "Move ${channel.name} in $list" to { startMove() }
        if (!favourites.onlyMine && !favourites.isStandardOrder()) items += RESET_LABEL to { resetOrder() }
        items += "Settings: region, channel order, updates" to { startActivity(Intent(this, SettingsActivity::class.java)) }
        items += "Cancel" to {}
        options = items
        optionIndex = 0
        resetArmed = false
        infoOpen = false
        infoFor = null
        render()
    }

    // The keys while the channel menu is up: Up/Down choose, OK does it, ≡ or Back close it.
    private fun optionsKey(event: KeyEvent): Boolean {
        val isDown = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> if (isDown) {
                val step = if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP) -1 else 1
                optionIndex = (optionIndex + step).coerceIn(0, options.size - 1)
                resetArmed = false
                render()
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (isDown && event.repeatCount == 0) {
                    okHandled = false
                } else if (!isDown && !okHandled) {
                    okHandled = true
                    val (label, action) = options[optionIndex]
                    if (label == RESET_LABEL && !resetArmed) {
                        resetArmed = true
                        render()
                    } else {
                        options = emptyList()
                        render()
                        action()
                    }
                }
            }
            KeyEvent.KEYCODE_MENU -> {
                if (isDown && event.repeatCount == 0) {
                    menuHandled = false
                } else if (!isDown && !menuHandled) {
                    menuHandled = true
                    options = emptyList()
                    render()
                }
            }
            KeyEvent.KEYCODE_BACK -> if (!isDown) {
                options = emptyList()
                render()
            }
        }
        return true
    }

    private fun startMove() {
        moving = favourites.shown().toMutableList()
        render()
    }

    // The keys while moving a channel: Up/Down one place, « » first or last, OK saves,
    // Back puts it back where it was.
    private fun movingKey(event: KeyEvent): Boolean {
        val list = moving ?: return true
        val isDown = event.action == KeyEvent.ACTION_DOWN
        val at = list.indexOf(channelIndex)
        val name = Channels.ALL[channelIndex].name
        val listLabel = if (favourites.onlyMine) "My channels" else "all channels"
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> if (isDown) placeAt(list, at, at - 1)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (isDown) placeAt(list, at, at + 1)
            KeyEvent.KEYCODE_MEDIA_REWIND -> if (isDown) placeAt(list, at, 0)
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> if (isDown) placeAt(list, at, list.size - 1)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (isDown && event.repeatCount == 0) {
                    okHandled = false
                } else if (!isDown && !okHandled) {
                    okHandled = true
                    favourites.saveOrder(list)
                    moving = null
                    showStatus("$name is now number ${at + 1} in $listLabel.", true)
                    render()
                }
            }
            KeyEvent.KEYCODE_BACK -> if (!isDown) {
                moving = null
                showStatus("$name is back where it was.", true)
                render()
            }
        }
        return true
    }

    private fun placeAt(list: MutableList<Int>, from: Int, to: Int) {
        val target = to.coerceIn(0, list.size - 1)
        if (target == from) return
        list.removeAt(from)
        list.add(target, channelIndex)
        render()
    }

    private fun resetOrder() {
        favourites.resetOrder()
        firstRow = 0
        showStatus("All channels are back in ukPLAY's order.", true)
        render()
    }

    private fun toggleFavourite() {
        val channel = Channels.ALL[channelIndex]
        val before = favourites.indexes()
        val added = favourites.toggle(channel)
        var message = if (added) "${channel.name} added to My channels." else "${channel.name} removed from My channels."
        if (!added && favourites.onlyMine) {
            val mine = favourites.indexes()
            if (mine.isEmpty()) {
                favourites.onlyMine = false
                message += " My channels is empty, so all channels are shown."
            } else {
                channelIndex = mine[before.indexOf(channelIndex).coerceIn(0, mine.size - 1)]
            }
        }
        showStatus(message, true)
        render()
    }

    private fun switchList() {
        val mine = favourites.indexes()
        if (!favourites.onlyMine && mine.isEmpty()) {
            showStatus("My channels is empty. Hold ≡ on a channel to add it.", true)
            return
        }
        favourites.onlyMine = !favourites.onlyMine
        if (favourites.onlyMine && channelIndex !in mine) channelIndex = mine.first()
        firstRow = 0
        showStatus(if (favourites.onlyMine) "My channels" else "All channels", true)
        render()
    }

    // Right: the next programme. Left: the one before.
    private fun move(forward: Boolean) {
        val current = selected(channelIndex) ?: return
        val list = programmes[channelIndex]
        if (forward) {
            if (list.none { it.start >= current.end }) return
            focusTime = current.end
        } else {
            if (list.none { it.end <= current.start }) return
            focusTime = current.start - 1
        }
        afterMove()
    }

    // The same time a day back (-1) or forward (+1), within the listings.
    private fun jumpDay(days: Int) {
        val all = programmes.flatten()
        if (all.isEmpty()) return
        val first = all.minOf { it.start }
        val last = all.maxOf { it.end } - 1
        focusTime = (focusTime + days * DAY).coerceIn(first, last)
        afterMove()
    }

    private fun goToNow() {
        focusTime = System.currentTimeMillis()
        windowStart = floorSlot(focusTime)
        followNow = true
        render()
    }

    // Keeps the chosen programme in the two hours shown.
    private fun afterMove() {
        val now = System.currentTimeMillis()
        val chosen = selected(channelIndex)
        if (chosen != null) {
            val shownFrom = maxOf(chosen.start, focusTime - WINDOW / 2)
            if (shownFrom < windowStart || chosen.start >= windowStart + WINDOW) windowStart = floorSlot(shownFrom)
            followNow = chosen.start <= now && now < chosen.end
            if (followNow) focusTime = now
        } else {
            followNow = false
        }
        render()
    }

    private fun pressOk() {
        val programme = selected(channelIndex)
        if (programme != null && programme.end <= System.currentTimeMillis()) {
            openCatchUp(programme)
            return
        }
        val channel = Channels.ALL[channelIndex]
        if (channel.stream.isEmpty()) {
            openApp(channel, channel.liveLink)
            return
        }
        startActivity(Intent(this, PlayerActivity::class.java).putExtra(PlayerActivity.EXTRA_CHANNEL, channelIndex))
    }

    private fun openInApp() {
        val programme = selected(channelIndex)
        if (programme != null && programme.end <= System.currentTimeMillis()) {
            openCatchUp(programme)
            return
        }
        val channel = Channels.ALL[channelIndex]
        openApp(channel, channel.liveLink)
    }

    private fun openCatchUp(programme: Programme) {
        val channel = Channels.ALL[channelIndex]
        val now = System.currentTimeMillis()
        if (programme.catchUpUntil <= now) {
            if (searchOffer == programme && now - searchOfferAt < SEARCH_PRESS_MS) {
                searchOffer = null
                showStatus("Opening ${channel.appName}…", true)
                Thread {
                    val link = Apps.searchLink(channel, programme.title)
                    main.post {
                        showStatus(
                            if (link.isEmpty()) "Search for \"${programme.title}\" in ${channel.appName}." else "",
                            true,
                        )
                        openApp(channel, link)
                    }
                }.start()
                return
            }
            searchOffer = programme
            searchOfferAt = now
            showStatus("\"${programme.title}\" has no catch-up link. Press OK again to find it in ${channel.appName}.", true)
            return
        }
        // No direct link (ITV): the app opens and the programme is found there.
        if (programme.catchUp.isEmpty()) showStatus("Find \"${programme.title}\" in ${channel.appName}.", true)
        openApp(channel, programme.catchUp)
    }

    private fun openApp(channel: Channel, link: String) {
        val problem = Apps.open(this, channel, link)
        if (problem != null) showStatus(problem, true)
    }

    private fun showStatus(text: String, clearLater: Boolean) {
        status.text = text
        main.removeCallbacks(clearStatus)
        if (clearLater) main.postDelayed(clearStatus, 6000)
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

    // Draws the times, the rows and the details from the current state.
    private fun render() {
        val now = System.currentTimeMillis()
        // On the programme on now: stay on what's on; once now nears the right edge, the
        // window starts again at the current half hour.
        if (followNow) {
            focusTime = now
            if (now >= windowStart + WINDOW - SLOT || now < windowStart) windowStart = floorSlot(now)
        }

        val timelineWidth = rows.width - resources.getDimensionPixelSize(R.dimen.channel_width)
        if (timelineWidth <= 0) return
        val pxPerMs = timelineWidth.toDouble() / WINDOW
        val windowEnd = windowStart + WINDOW

        // The times across the top; the day too, when it isn't today.
        timeHeader.removeAllViews()
        var slot = windowStart
        while (slot < windowEnd) {
            val label = TextView(this)
            val sameDay = format("yyyyMMdd", slot) == format("yyyyMMdd", now)
            label.text = if (slot == windowStart && !sameDay) format("EEE d MMM  H:mm", slot) else time(slot)
            label.setTextColor(0xFFBBBBBB.toInt())
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            val params = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT)
            params.leftMargin = ((slot - windowStart) * pxPerMs).toInt() + dp(6f)
            timeHeader.addView(label, params)
            slot += SLOT
        }
        // The orange "now" mark in the time bar.
        if (now in windowStart until windowEnd) {
            val line = View(this)
            line.setBackgroundColor(0xFFFF7A00.toInt())
            val params = FrameLayout.LayoutParams(dp(3f), FrameLayout.LayoutParams.MATCH_PARENT)
            params.leftMargin = ((now - windowStart) * pxPerMs).toInt()
            timeHeader.addView(line, params)
        }

        rows.removeAllViews()
        val rowHeight = resources.getDimensionPixelSize(R.dimen.row_height)
        val fits = maxOf(1, (rows.height + dp(4f)) / (rowHeight + dp(4f)))
        val shown = shown()
        val at = shown.indexOf(channelIndex).coerceAtLeast(0)
        firstRow = firstRow.coerceIn(maxOf(0, at - fits + 1), at)
        firstRow = firstRow.coerceAtMost(maxOf(0, shown.size - fits))
        val isMoving = moving != null
        val newer = Updates.available
        listName.text = if (isMoving) {
            "Moving ${Channels.ALL[channelIndex].name}     ▲▼  move     « »  first / last     OK  done     Back  cancel"
        } else {
            val list = if (favourites.onlyMine) "My channels" else "All channels"
            if (newer == null) {
                list + "     hold ≡  channel menu, settings     hold ▶❚❚  " + (if (favourites.onlyMine) "all channels" else "my channels")
            } else {
                // In orange, in place of the key hints (both don't fit): a newer ukPLAY,
                // installed from Settings → Updates.
                val update = "     ukPLAY ${newer.version} available: hold ≡ → Settings → Updates"
                SpannableString(list + update).apply {
                    setSpan(ForegroundColorSpan(0xFFFF9A33.toInt()), list.length, list.length + update.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
        }
        listName.setTextColor(if (isMoving) 0xFFFFD400.toInt() else 0xFF999999.toInt())
        for (index in shown.subList(firstRow, minOf(shown.size, firstRow + fits))) {
            val channel = Channels.ALL[index]
            val isRow = index == channelIndex
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL

            // The channel; the second line, smaller and grey: where OK plays it live.
            val name = TextView(this)
            val how = if (channel.stream.isEmpty()) channel.appName else "plays in ukPLAY"
            // While moving, each channel shows its number in the list.
            val number = if (isMoving) "${shown.indexOf(index) + 1}  " else ""
            val title = number + (if (favourites.contains(channel)) channel.name + "  ★" else channel.name)
            val text = SpannableString(title + "\n" + how)
            if (favourites.contains(channel)) {
                text.setSpan(ForegroundColorSpan(0xFFFFD400.toInt()), title.length - 1, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            val from = title.length + 1
            text.setSpan(RelativeSizeSpan(0.72f), from, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(ForegroundColorSpan(0xFF999999.toInt()), from, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            name.text = text
            name.setTextColor(0xFFFFFFFF.toInt())
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            name.setLineSpacing(0f, 0.9f)
            name.gravity = Gravity.CENTER_VERTICAL
            name.setPadding(dp(10f), 0, dp(6f), 0)
            name.setBackgroundResource(
                when {
                    isRow && isMoving -> R.drawable.channel_moving
                    isRow -> R.drawable.channel_selected
                    else -> R.drawable.channel_background
                },
            )
            if (isRow && isMoving) name.setTextColor(0xFF000000.toInt())
            row.addView(name, LinearLayout.LayoutParams(resources.getDimensionPixelSize(R.dimen.channel_width) - dp(4f), LinearLayout.LayoutParams.MATCH_PARENT).apply { rightMargin = dp(4f) })

            val timeline = FrameLayout(this)
            val chosen = if (isRow) selected(index) else null
            val visible = programmes[index].filter { it.end > windowStart && it.start < windowEnd }
            if (visible.isEmpty()) {
                val empty = TextView(this)
                empty.text = if (loadedAt == 0L) "" else "No listings"
                empty.setTextColor(0xFF888888.toInt())
                empty.gravity = Gravity.CENTER_VERTICAL
                empty.setPadding(dp(10f), 0, 0, 0)
                empty.setBackgroundResource(if (isRow) R.drawable.programme_selected else R.drawable.programme_background)
                timeline.addView(empty, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            }
            for (programme in visible) {
                val left = ((maxOf(programme.start, windowStart) - windowStart) * pxPerMs).toInt()
                val right = ((minOf(programme.end, windowEnd) - windowStart) * pxPerMs).toInt()
                val isPast = programme.end <= now
                val block = TextView(this)
                block.text = programme.title
                // Past programmes are grey; brighter when they're still on catch-up.
                block.setTextColor(
                    when {
                        !isPast -> 0xFFFFFFFF.toInt()
                        programme.catchUpUntil > now -> 0xFFC8C8C8.toInt()
                        else -> 0xFF7A7A7A.toInt()
                    },
                )
                block.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                block.maxLines = 1
                block.ellipsize = TextUtils.TruncateAt.END
                block.gravity = Gravity.CENTER_VERTICAL
                block.setPadding(dp(8f), 0, dp(4f), 0)
                block.setBackgroundResource(
                    when {
                        programme == chosen -> R.drawable.programme_selected
                        isPast -> R.drawable.programme_past
                        programme.start <= now -> R.drawable.programme_now
                        else -> R.drawable.programme_background
                    },
                )
                val params = FrameLayout.LayoutParams(maxOf(right - left - dp(3f), dp(3f)), FrameLayout.LayoutParams.MATCH_PARENT)
                params.leftMargin = left
                timeline.addView(block, params)
            }
            row.addView(timeline, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))

            val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, rowHeight)
            params.bottomMargin = dp(4f)
            rows.addView(row, params)
        }

        renderDetails(now)
        renderOptions()
    }

    // Hold ≡: the channel menu over the rows; the row the remote is on has the yellow edge.
    private fun renderOptions() {
        optionsBox.removeAllViews()
        optionsBox.visibility = if (options.isEmpty()) View.GONE else View.VISIBLE
        if (options.isEmpty()) return
        val heading = TextView(this)
        heading.text = Channels.ALL[channelIndex].name
        heading.setTextColor(0xFFFF9A33.toInt())
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        heading.setPadding(dp(12f), 0, dp(12f), dp(6f))
        optionsBox.addView(heading)
        options.forEachIndexed { at, (label, _) ->
            val row = TextView(this)
            row.text = if (label == RESET_LABEL && resetArmed) "Press OK again to put back ukPLAY's order" else label
            row.setTextColor(0xFFFFFFFF.toInt())
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            row.setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
            row.setBackgroundResource(if (at == optionIndex) R.drawable.programme_selected else R.drawable.channel_background)
            optionsBox.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4f) })
        }
    }

    private fun renderDetails(now: Long) {
        val channel = Channels.ALL[channelIndex]
        val programme = selected(channelIndex)
        val whenText = findViewById<TextView>(R.id.detailWhen)
        val title = findViewById<TextView>(R.id.detailTitle)
        val subtitle = findViewById<TextView>(R.id.detailSubtitle)
        val keys = findViewById<TextView>(R.id.detailKeys)
        val moveKeys = if (infoOpen) "        ≡ or Back  close" else "        ≡  info        « »  day        ▶❚❚  now"
        renderInfo(programme)

        if (programme == null) {
            whenText.text = channel.name
            title.text = if (loadedAt == 0L) "" else "No listings"
            subtitle.text = ""
            keys.text = "OK  watch ${channel.name} live$moveKeys"
            return
        }

        val isPast = programme.end <= now
        val isOn = programme.start <= now && !isPast
        val day = if (format("yyyyMMdd", programme.start) == format("yyyyMMdd", now)) "" else format("EEE d MMM  ", programme.start)
        val extra = when {
            isOn -> "   ·   on now, " + ((programme.end - now + MINUTE - 1) / MINUTE) + " min left"
            isPast && programme.catchUpUntil > now -> "   ·   on ${channel.appName} until " + format(if (format("yyyy", programme.catchUpUntil) == format("yyyy", now)) "d MMM" else "d MMM yyyy", programme.catchUpUntil)
            isPast -> "   ·   not on catch-up"
            else -> ""
        }
        whenText.text = channel.name + "   ·   " + day + time(programme.start) + " – " + time(programme.end) + extra
        title.text = programme.title
        subtitle.text = programme.subtitle

        keys.text = when {
            isPast && programme.catchUpUntil > now -> "OK  watch on ${channel.appName}$moveKeys"
            isPast -> "OK twice  find in ${channel.appName}$moveKeys"
            // OK plays what's on now, also from a later programme.
            channel.stream.isEmpty() -> "OK  watch ${channel.name} live in ${channel.appName}$moveKeys"
            else -> "OK  watch ${channel.name} live     Hold OK  ${channel.appName}$moveKeys"
        }
    }

    // ≡: the chosen programme's picture and summary in place of the rows, from Info.
    private fun renderInfo(programme: Programme?) {
        info.visibility = if (infoOpen) View.VISIBLE else View.GONE
        rows.visibility = if (infoOpen) View.INVISIBLE else View.VISIBLE
        timeHeader.visibility = rows.visibility
        if (!infoOpen || (infoFor != null && infoFor == programme)) return
        infoFor = programme
        infoPicture.setImageDrawable(null)
        infoAccess.visibility = View.GONE
        if (programme == null || programme.id.isEmpty()) {
            infoSummary.text = "No summary for this programme."
            return
        }
        infoSummary.text = "Loading the summary…"
        Thread {
            val details = Info.load(programme.id, Guide.serviceId(Channels.ALL[channelIndex]))
            main.post {
                if (infoFor != programme) return@post
                if (details == null) {
                    infoSummary.text = "Can't reach freeview.co.uk for the summary. Press ≡ twice to try again."
                    return@post
                }
                infoPicture.setImageBitmap(details.picture)
                infoAccess.text = listOfNotNull(
                    details.guidance.ifEmpty { null },
                    "Subtitles".takeIf { details.subtitles },
                    "Audio description".takeIf { details.audioDescription },
                    "Sign language".takeIf { details.signing },
                ).joinToString("   ·   ")
                infoAccess.visibility = if (infoAccess.text.isEmpty()) View.GONE else View.VISIBLE
                infoSummary.text = details.summary.ifEmpty { "No summary for this programme." }
            }
        }.start()
    }
}
