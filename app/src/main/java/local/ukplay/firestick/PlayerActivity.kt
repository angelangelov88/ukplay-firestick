package local.ukplay.firestick

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

// Plays a channel live from its address in streams.properties. Up/Down change to the
// previous/next channel that has an address, OK shows the info bar, Play/Pause pauses,
// Menu (≡) opens the channel in its broadcaster's app instead, Back returns to the guide.
class PlayerActivity : Activity() {

    companion object {
        const val EXTRA_CHANNEL = "channel"
    }

    private var player: ExoPlayer? = null
    private var channelIndex = 0
    private var retried = false
    private val main = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private lateinit var clock: TextView
    private lateinit var temperature: TextView
    private lateinit var bar: LinearLayout
    private lateinit var barTitle: TextView
    private lateinit var barTime: TextView
    private lateinit var barNext: TextView
    private lateinit var barKeys: TextView
    private lateinit var barProgress: ProgressBar

    private val channel get() = Channels.ALL[channelIndex]

    // While the info bar shows: what's on and how far through, every 5 seconds.
    private val barTick = object : Runnable {
        override fun run() {
            fillBar()
            main.postDelayed(this, 5000)
        }
    }

    // Hides the info bar 5 seconds after it was last shown, unless paused.
    private val barHide = Runnable {
        if (player?.isPlaying == true) hideBar()
    }

    private val clockTick = object : Runnable {
        override fun run() {
            clock.text = MainActivity.time(System.currentTimeMillis())
            val degrees = Weather.temperature
            temperature.text = degrees
            temperature.visibility = if (degrees.isEmpty()) View.GONE else View.VISIBLE
            main.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        channelIndex = intent.getIntExtra(EXTRA_CHANNEL, 0).coerceIn(0, Channels.ALL.size - 1)
        status = findViewById(R.id.status)
        clock = findViewById(R.id.clock)
        temperature = findViewById(R.id.temperature)
        bar = findViewById(R.id.bar)
        barTitle = findViewById(R.id.barTitle)
        barTime = findViewById(R.id.barTime)
        barNext = findViewById(R.id.barNext)
        barKeys = findViewById(R.id.barKeys)
        barProgress = findViewById(R.id.barProgress)
        Weather.start(this)

        val exo = ExoPlayer.Builder(this).build()
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    status.visibility = View.GONE
                    retried = false
                }
            }

            // Paused, the bar stays; playing again, it hides after 5 seconds.
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (bar.visibility == View.VISIBLE) showBar()
            }

            override fun onPlayerError(error: PlaybackException) {
                // Fallen too far behind live (e.g. after a long pause): back to live.
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    exo.seekToDefaultPosition()
                    exo.prepare()
                    return
                }
                // A dropped connection: one more try.
                if (!retried) {
                    retried = true
                    exo.prepare()
                    return
                }
                showStatus("Can't play ${channel.name} (${error.errorCodeName}).\nPress ≡ to open ${channel.appName}, or Back for the guide.")
            }
        })
        player = exo
        findViewById<PlayerView>(R.id.player).player = exo
        play()
    }

    // Starts the current channel from its live point.
    private fun play() {
        val exo = player ?: return
        retried = false
        showStatus(channel.name + "  ·  loading…")
        exo.setMediaItem(MediaItem.fromUri(channel.stream))
        exo.prepare()
        exo.playWhenReady = true
        showBar()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val isDown = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                if (isDown && event.repeatCount == 0) {
                    val up = event.keyCode == KeyEvent.KEYCODE_DPAD_UP || event.keyCode == KeyEvent.KEYCODE_CHANNEL_UP
                    switchChannel(if (up) -1 else 1)
                }
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (isDown && event.repeatCount == 0) togglePause(event.keyCode)
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_INFO -> {
                if (isDown && event.repeatCount == 0) {
                    if (bar.visibility == View.VISIBLE && event.keyCode != KeyEvent.KEYCODE_INFO) {
                        togglePause(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                    } else {
                        showBar()
                    }
                }
                return true
            }
            KeyEvent.KEYCODE_MENU -> {
                if (isDown && event.repeatCount == 0) {
                    val problem = Apps.open(this, channel, channel.liveLink)
                    if (problem != null) showStatus(problem) else finish()
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    // The previous (-1) or next (+1) channel with a stream address in the guide's list
    // (the viewer's order; only My channels when the guide shows those), going round.
    private fun switchChannel(step: Int) {
        val order = Favourites(this).shown().ifEmpty { Channels.ALL.indices.toList() }
        val count = order.size
        var at = order.indexOf(channelIndex).coerceAtLeast(0)
        repeat(count) {
            at = ((at + step) % count + count) % count
            val index = order[at]
            if (Channels.ALL[index].stream.isNotEmpty()) {
                if (index != channelIndex) {
                    channelIndex = index
                    play()
                } else {
                    showBar()
                }
                return
            }
        }
    }

    private fun togglePause(keyCode: Int) {
        val exo = player ?: return
        exo.playWhenReady = when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY -> true
            KeyEvent.KEYCODE_MEDIA_PAUSE -> false
            else -> !exo.playWhenReady
        }
        // Resuming live after a pause: jump back to the live point.
        if (exo.playWhenReady && exo.isCurrentMediaItemLive) exo.seekToDefaultPosition()
        showBar()
    }

    // The channel and what's on, from the guide's last listings.
    private fun fillBar() {
        val now = System.currentTimeMillis()
        val list = Guide.latest.getOrNull(channelIndex).orEmpty()
        val current = list.firstOrNull { it.start <= now && now < it.end }
        val next = list.firstOrNull { it.start >= (current?.end ?: now) }
        barTitle.text = channel.name + if (current != null) "   ·   " + current.title else ""
        if (current != null) {
            barTime.text = MainActivity.time(current.start) + " – " + MainActivity.time(current.end)
            barProgress.progress = ((now - current.start) * 1000 / (current.end - current.start)).toInt()
            barProgress.visibility = View.VISIBLE
        } else {
            barTime.text = ""
            barProgress.visibility = View.INVISIBLE
        }
        barNext.text = if (next != null) "Next: " + MainActivity.time(next.start) + "  " + next.title else ""
        barNext.visibility = if (next != null) View.VISIBLE else View.GONE
        val paused = player?.playWhenReady == false
        barKeys.text = (if (paused) "Paused     " else "") +
            "▲ ▼  channel     OK  pause     ≡  open ${channel.appName}     Back  guide"
    }

    private fun showBar() {
        bar.visibility = View.VISIBLE
        main.removeCallbacks(barTick)
        barTick.run()
        main.removeCallbacks(barHide)
        main.postDelayed(barHide, 5000)
    }

    private fun hideBar() {
        bar.visibility = View.GONE
        main.removeCallbacks(barTick)
        main.removeCallbacks(barHide)
    }

    // Back first closes the info bar, then returns to the guide.
    @Deprecated("Still called on every Android version the stick runs")
    override fun onBackPressed() {
        if (bar.visibility == View.VISIBLE) {
            hideBar()
            return
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    private fun showStatus(text: String) {
        status.text = text
        status.visibility = View.VISIBLE
    }

    override fun onStart() {
        super.onStart()
        clockTick.run()
        // Back from the home screen: carry on from the live point.
        val exo = player ?: return
        if (exo.currentMediaItem != null && !exo.playWhenReady) {
            exo.seekToDefaultPosition()
            exo.playWhenReady = true
        }
    }

    override fun onStop() {
        super.onStop()
        main.removeCallbacks(clockTick)
        hideBar()
        player?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
        player = null
    }
}
