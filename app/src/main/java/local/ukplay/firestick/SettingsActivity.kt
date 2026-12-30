package local.ukplay.firestick

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.widget.LinearLayout
import android.widget.TextView

// Settings, opened from the guide's channel menu (hold ≡), and by itself on the first start
// to choose the region. Three sections on the left; ▶ or OK goes into one, ◀ or Back out:
// - Region: the Freeview region the guide and the temperature are for (see Regions).
// - Channel order: every channel, numbered, in the guide's order. OK picks a channel up,
//   ▲▼ (« » first / last) move it, OK puts it down, Back puts it back. ≡ stars it for
//   My channels. The last row puts back ukPLAY's order (OK twice).
// - My channels: the same for the starred channels; ≡ takes a channel out.
// Every change is saved at once; the guide picks it up when it shows again.
class SettingsActivity : Activity() {

    companion object {
        // Set on the first start: straight to the region list, with a heading that says so.
        const val EXTRA_FIRST_RUN = "firstRun"
        private const val REGION = 0
        private const val ORDER = 1
        private const val MINE = 2
        private const val PAGE = 6
    }

    private val sectionNames = listOf("Region", "Channel order", "My channels")
    private val main = Handler(Looper.getMainLooper())
    private lateinit var favourites: Favourites
    private lateinit var sectionsBox: LinearLayout
    private lateinit var listBox: LinearLayout
    private lateinit var heading: TextView
    private lateinit var keys: TextView
    private lateinit var status: TextView

    private var firstRun = false
    private var section = REGION
    // True while the remote is in the list on the right.
    private var inList = false
    private var row = 0
    private var firstRow = 0
    // Moving a channel: the list being reordered, and the channel (index into Channels.ALL).
    private var moving: MutableList<Int>? = null
    private var movingChannel = -1
    private var resetArmed = false
    private var okHandled = false
    private var menuHandled = false

    private val clearStatus = Runnable { status.text = "" }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        sectionsBox = findViewById(R.id.sections)
        listBox = findViewById(R.id.list)
        heading = findViewById(R.id.heading)
        keys = findViewById(R.id.keys)
        status = findViewById(R.id.status)
        favourites = Favourites(this)
        firstRun = intent.getBooleanExtra(EXTRA_FIRST_RUN, false)
        if (firstRun) {
            inList = true
            row = Regions.ALL.indexOf(Regions.CAMBS_AND_BEDS)
        }
        listBox.post { render() }
    }

    // The rows of the list on the right, for the section shown.
    private fun rowCount(): Int = when (section) {
        REGION -> Regions.ALL.size
        ORDER -> favourites.allIndexes().size + (if (favourites.isStandardOrder()) 0 else 1)
        else -> favourites.indexes().size
    }

    // The channels of the list shown, in order (none for Region).
    private fun channels(): List<Int> = moving ?: when (section) {
        ORDER -> favourites.allIndexes()
        MINE -> favourites.indexes()
        else -> emptyList()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val isDown = event.action == KeyEvent.ACTION_DOWN
        if (moving != null) return movingKey(event, isDown)
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> if (isDown) {
                val step = if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP) -1 else 1
                if (inList) {
                    row = (row + step).coerceIn(0, maxOf(0, rowCount() - 1))
                } else {
                    section = (section + step).coerceIn(0, sectionNames.size - 1)
                    row = 0
                    firstRow = 0
                }
                resetArmed = false
                render()
            }
            KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> if (isDown && inList) {
                val step = if (event.keyCode == KeyEvent.KEYCODE_MEDIA_REWIND) -PAGE else PAGE
                row = (row + step).coerceIn(0, maxOf(0, rowCount() - 1))
                resetArmed = false
                render()
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (isDown && !inList) enterList()
            KeyEvent.KEYCODE_DPAD_LEFT -> if (isDown && inList) leaveList()
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (isDown && event.repeatCount == 0) {
                    okHandled = false
                } else if (!isDown && !okHandled) {
                    okHandled = true
                    if (inList) pressOk() else enterList()
                }
            }
            KeyEvent.KEYCODE_MENU -> {
                if (isDown && event.repeatCount == 0) {
                    menuHandled = false
                } else if (!isDown && !menuHandled) {
                    menuHandled = true
                    if (inList) toggleStar()
                }
            }
            KeyEvent.KEYCODE_BACK -> {
                if (!isDown) {
                    when {
                        // First start without a region: close ukPLAY; it asks again next time.
                        firstRun -> finishAffinity()
                        inList -> leaveList()
                        else -> finish()
                    }
                }
            }
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    private fun enterList() {
        if (rowCount() == 0) {
            showStatus("My channels is empty. Go to Channel order and press ≡ on a channel to add it.")
            return
        }
        inList = true
        row = if (section == REGION) Regions.ALL.indexOf(Regions.current(this)).coerceAtLeast(0) else 0
        firstRow = 0
        render()
    }

    private fun leaveList() {
        inList = false
        resetArmed = false
        render()
    }

    private fun pressOk() {
        when (section) {
            REGION -> {
                val region = Regions.ALL[row]
                val changed = Regions.saved(this) != region
                Regions.save(this, region)
                if (changed) Weather.regionChanged()
                if (firstRun) {
                    finish()
                    return
                }
                showStatus("Region: ${region.name}. The guide now shows its listings and temperature.")
                render()
            }
            else -> {
                val list = channels()
                if (row >= list.size) {
                    // The "ukPLAY's order" row.
                    if (!resetArmed) {
                        resetArmed = true
                    } else {
                        favourites.resetOrder()
                        resetArmed = false
                        row = 0
                        showStatus("All channels are back in ukPLAY's order.")
                    }
                    render()
                    return
                }
                if (list.size < 2) {
                    showStatus("There's nothing to move ${Channels.ALL[list[row]].name} past.")
                    return
                }
                moving = list.toMutableList()
                movingChannel = list[row]
                render()
            }
        }
    }

    // ≡ in Channel order: star or unstar; in My channels: take it out.
    private fun toggleStar() {
        val list = channels()
        if (section == REGION || row >= list.size) return
        val channel = Channels.ALL[list[row]]
        val added = favourites.toggle(channel)
        if (!added && favourites.indexes().isEmpty()) favourites.onlyMine = false
        showStatus(if (added) "${channel.name} added to My channels." else "${channel.name} removed from My channels.")
        if (section == MINE) {
            if (rowCount() == 0) {
                leaveList()
                return
            }
            row = row.coerceAtMost(rowCount() - 1)
        }
        render()
    }

    private fun movingKey(event: KeyEvent, isDown: Boolean): Boolean {
        val list = moving ?: return true
        val at = list.indexOf(movingChannel)
        val name = Channels.ALL[movingChannel].name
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
                    favourites.saveOrder(list, forMine = section == MINE)
                    moving = null
                    showStatus("$name is now number ${at + 1} in ${sectionNames[section]}.")
                    render()
                }
            }
            KeyEvent.KEYCODE_BACK -> if (!isDown) {
                moving = null
                row = channels().indexOf(movingChannel).coerceAtLeast(0)
                showStatus("$name is back where it was.")
                render()
            }
        }
        return true
    }

    private fun placeAt(list: MutableList<Int>, from: Int, to: Int) {
        val target = to.coerceIn(0, list.size - 1)
        if (target == from) return
        list.removeAt(from)
        list.add(target, movingChannel)
        row = target
        render()
    }

    private fun showStatus(text: String) {
        status.text = text
        main.removeCallbacks(clearStatus)
        main.postDelayed(clearStatus, 6000)
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

    private fun render() {
        val isMoving = moving != null
        heading.text = when {
            firstRun -> "Choose your TV region"
            isMoving -> "Moving ${Channels.ALL[movingChannel].name}"
            else -> "Settings"
        }
        heading.setTextColor(if (isMoving) 0xFFFFD400.toInt() else 0xFFFF9A33.toInt())

        // The sections; the one shown keeps its highlight, with the yellow edge while the
        // remote is on it.
        sectionsBox.removeAllViews()
        sectionNames.forEachIndexed { at, label ->
            val view = TextView(this)
            view.text = if (at == REGION) "$label\n${Regions.current(this).name}" else label
            view.setTextColor(0xFFFFFFFF.toInt())
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            view.setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
            view.setBackgroundResource(
                when {
                    at == section && !inList -> R.drawable.programme_selected
                    at == section -> R.drawable.channel_selected
                    else -> R.drawable.channel_background
                },
            )
            sectionsBox.addView(view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6f) })
        }

        // The list: as many rows as fit, scrolled to keep the remote's row in view.
        listBox.removeAllViews()
        val labels = listLabels()
        val rowHeight = dp(46f)
        val fits = maxOf(1, (listBox.height - dp(24f)) / (rowHeight + dp(4f)))
        firstRow = firstRow.coerceIn(maxOf(0, row - fits + 1), row.coerceAtLeast(0))
        firstRow = firstRow.coerceAtMost(maxOf(0, labels.size - fits))
        if (labels.isEmpty()) {
            val empty = TextView(this)
            empty.text = "No channels yet. Go to Channel order and press ≡ on a channel to add it."
            empty.setTextColor(0xFFBBBBBB.toInt())
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            empty.setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
            listBox.addView(empty)
        }
        for (at in firstRow until minOf(labels.size, firstRow + fits)) {
            val view = TextView(this)
            view.text = labels[at]
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            view.maxLines = 1
            view.ellipsize = TextUtils.TruncateAt.END
            view.gravity = Gravity.CENTER_VERTICAL
            view.setPadding(dp(12f), 0, dp(12f), 0)
            val isRow = inList && at == row
            view.setTextColor(if (isRow && isMoving) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
            view.setBackgroundResource(
                when {
                    isRow && isMoving -> R.drawable.channel_moving
                    isRow -> R.drawable.programme_selected
                    else -> R.drawable.channel_background
                },
            )
            listBox.addView(view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, rowHeight).apply { bottomMargin = dp(4f) })
        }

        keys.text = when {
            isMoving -> "▲▼  move     « »  first / last     OK  put it here     Back  put it back"
            !inList -> "▲▼  choose     OK or ▶  open     Back  guide"
            section == REGION && firstRun -> "▲▼  choose     « »  page     OK  use this region     Back  close ukPLAY"
            section == REGION -> "▲▼  choose     « »  page     OK  use this region     ◀ or Back  sections"
            section == ORDER && row >= channels().size -> "OK twice  put back ukPLAY's order     ◀ or Back  sections"
            section == ORDER -> "▲▼  choose     OK  move     ≡  ★ My channels     ◀ or Back  sections"
            else -> "▲▼  choose     OK  move     ≡  remove from My channels     ◀ or Back  sections"
        }
    }

    // What each row of the list says.
    private fun listLabels(): List<CharSequence> {
        if (section == REGION) {
            val current = Regions.saved(this)
            return Regions.ALL.map { region ->
                (if (region == current) "✓  " else "     ") + region.name + "   ·   " + region.places
            }
        }
        val list = channels()
        val labels = list.mapIndexed { at, index ->
            val channel = Channels.ALL[index]
            val star = if (section == ORDER && favourites.contains(channel)) "   ★" else ""
            "${at + 1}   ${channel.name}$star"
        }
        if (section == ORDER && moving == null && !favourites.isStandardOrder()) {
            return labels + (if (resetArmed) "Press OK again to put back ukPLAY's order" else "Put all channels back in ukPLAY's order")
        }
        return labels
    }
}
