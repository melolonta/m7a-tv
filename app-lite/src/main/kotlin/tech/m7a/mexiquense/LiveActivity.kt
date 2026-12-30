package tech.m7a.mexiquense

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.WindowCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@UnstableApi
class LiveActivity : Activity(), Player.Listener {
    private lateinit var video: PlayerView
    private lateinit var splash: ImageView
    private lateinit var message: TextView
    private lateinit var screen: FrameLayout
    private lateinit var scope: CoroutineScope
    private lateinit var player: ExoPlayer
    private val prefs by lazy { getSharedPreferences("live", Context.MODE_PRIVATE) }
    private var timer: Job? = null
    private var lookup: Job? = null
    private var nextLookup = 0L
    private var candidate: String? = null
    private var current = Channel.DEFAULT
    private var failures = 0
    private var retrying = false
    private var paused = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        video = PlayerView(this).apply { useController = false }
        val density = resources.displayMetrics.density
        val pad = (18 * density).toInt()
        message = TextView(this).apply {
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(pad, pad / 2, pad, pad / 2)
            background = GradientDrawable().apply {
                setColor(0xED10151F.toInt())
                cornerRadius = 14 * density
                setStroke((2 * density).toInt(), 0xFFE43586.toInt())
            }
        }
        splash = ImageView(this).apply {
            setBackgroundColor(Color.WHITE)
            setImageResource(R.drawable.mexiquense)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val inset = resources.displayMetrics.heightPixels / 4
            setPadding(0, inset, 0, inset)
        }
        screen = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(video, FrameLayout.LayoutParams(-1, -1))
            addView(splash, FrameLayout.LayoutParams(-1, -1))
            addView(message, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
            setOnClickListener { confirm() }
        }
        setContentView(screen)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.insetsController?.apply {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsets.Type.systemBars())
        }
    }

    override fun onStart() {
        super.onStart()
        scope = MainScope()
        player = ExoPlayer.Builder(this).build().apply {
            setAudioAttributes(AudioAttributes.DEFAULT, true)
            addListener(this@LiveActivity)
        }
        video.player = player
        failures = 0
        tune(savedUrl())
    }

    override fun onStop() {
        scope.cancel()
        player.removeListener(this)
        video.player = null
        player.release()
        screen.keepScreenOn = false
        super.onStop()
    }

    private fun savedUrl() = prefs.getString("url", null)?.takeIf(Channel::valid) ?: Channel.DEFAULT

    private fun show(text: String, info: Boolean = false) {
        val params = message.layoutParams as FrameLayout.LayoutParams
        params.gravity = if (info) Gravity.BOTTOM or Gravity.START else Gravity.CENTER
        params.setMargins(0, 0, 0, 0)
        if (info) {
            val margin = (32 * resources.displayMetrics.density).toInt()
            params.setMargins(margin, 0, margin, margin)
        }
        message.layoutParams = params
        message.text = text
        message.visibility = View.VISIBLE
    }

    private fun tune(url: String) {
        timer?.cancel()
        current = url
        paused = false
        retrying = false
        screen.keepScreenOn = true
        if (failures == 0) {
            splash.visibility = View.VISIBLE
            message.visibility = View.GONE
        } else {
            show(getString(R.string.recovering))
        }
        player.setMediaItem(MediaItem.Builder().setUri(url).setMimeType(MimeTypes.APPLICATION_M3U8).build())
        player.prepare()
        player.play()
        watchdog()
    }

    private fun watchdog() {
        timer?.cancel()
        timer = scope.launch {
            delay(25_000)
            if (!player.isPlaying && !paused && !retrying) failed()
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (paused || retrying) return
        when (playbackState) {
            Player.STATE_ENDED -> failed()
            Player.STATE_BUFFERING -> {
                if (player.currentPosition > 0) show(getString(R.string.recovering))
                watchdog()
            }
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (!isPlaying || paused || retrying) return
        timer?.cancel()
        lookup?.cancel()
        candidate = null
        failures = 0
        message.visibility = View.GONE
        screen.keepScreenOn = true
    }

    override fun onRenderedFirstFrame() {
        // Only persist the master URL after decoding an actual frame.
        if (!retrying && current == player.currentMediaItem?.localConfiguration?.uri.toString()) {
            splash.visibility = View.GONE
            prefs.edit().putString("url", current).apply()
        }
    }

    override fun onPlayerError(error: PlaybackException) = failed()

    private fun online(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.getNetworkCapabilities(cm.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    private fun failed() {
        if (retrying || paused) return
        splash.visibility = View.GONE
        retrying = true
        timer?.cancel()
        player.stop()
        val connected = online()
        val reason = getString(if (connected) R.string.unavailable else R.string.offline)
        val wait = Channel.retrySeconds(failures++)
        if (failures >= 4) screen.keepScreenOn = false
        if (connected && lookup?.isActive != true && SystemClock.elapsedRealtime() >= nextLookup) {
            nextLookup = SystemClock.elapsedRealtime() + 300_000
            lookup = scope.launch {
                candidate = withContext(Dispatchers.IO) { discover() }
            }
        }
        timer = scope.launch {
            for (seconds in wait downTo 1) {
                show(getString(R.string.retry, reason, seconds))
                delay(1000)
            }
            retry()
        }
    }

    private fun retry() {
        val url = candidate ?: if (failures % 2 == 1) Channel.DEFAULT else savedUrl()
        candidate = null
        tune(url)
    }

    private fun discover(): String? = try {
        val request = URL(Channel.DIRECTORY).openConnection() as HttpsURLConnection
        try {
            request.connectTimeout = 5000
            request.readTimeout = 5000
            request.inputStream.bufferedReader().useLines { Channel.find(it.take(10000)) }
        } finally {
            request.disconnect()
        }
    } catch (_: IOException) {
        null
    }

    private fun confirm() {
        when {
            retrying -> retry()
            paused -> tune(current)
            player.isPlaying -> {
                timer?.cancel()
                show(getString(R.string.live), info = true)
                timer = scope.launch {
                    delay(3000)
                    message.visibility = View.GONE
                }
            }
        }
    }

    private fun pauseLive() {
        if (retrying) return
        paused = true
        timer?.cancel()
        player.pause()
        screen.keepScreenOn = false
        show(getString(R.string.paused))
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.repeatCount > 0) return super.onKeyDown(keyCode, event)
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> confirm()
            KeyEvent.KEYCODE_MEDIA_PLAY -> if (!player.isPlaying) confirm()
            KeyEvent.KEYCODE_MEDIA_PAUSE -> pauseLive()
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> if (paused || retrying) confirm() else pauseLive()
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }
}
