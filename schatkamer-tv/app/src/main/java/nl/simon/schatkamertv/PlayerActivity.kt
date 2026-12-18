package nl.simon.schatkamertv

import android.app.Activity
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

@OptIn(UnstableApi::class)
class PlayerActivity : Activity() {

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_PAGE = "page"
        const val EXTRA_UA = "ua"
        const val EXTRA_COOKIE = "cookie"
        const val RESULT_FAILED = RESULT_FIRST_USER
    }

    private lateinit var player: ExoPlayer
    private lateinit var view: PlayerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL) ?: run { finish(); return }
        val page = intent.getStringExtra(EXTRA_PAGE) ?: MainActivity.HOME
        val ua = intent.getStringExtra(EXTRA_UA) ?: "Mozilla/5.0"
        val cookie = intent.getStringExtra(EXTRA_COOKIE) ?: ""

        val headers = mutableMapOf(
            "Referer" to page,
            "Origin" to MainActivity.ORIGIN
        )
        if (cookie.isNotEmpty()) headers["Cookie"] = cookie

        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(ua)
            .setDefaultRequestProperties(headers)
            .setAllowCrossProtocolRedirects(true)

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(http))
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()

        val lower = url.lowercase()
        val item = MediaItem.Builder().setUri(url).apply {
            when {
                lower.contains(".m3u8") -> setMimeType(MimeTypes.APPLICATION_M3U8)
                lower.contains(".mpd") -> setMimeType(MimeTypes.APPLICATION_MPD)
            }
        }.build()

        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Toast.makeText(this@PlayerActivity,
                    "Kan niet afspelen in de app-speler", Toast.LENGTH_SHORT).show()
                setResult(RESULT_FAILED)
                finish()
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    setResult(RESULT_OK)
                    finish()
                }
            }
        })

        view = PlayerView(this)
        view.player = player
        view.keepScreenOn = true
        view.setShowNextButton(false)
        view.setShowPreviousButton(false)
        view.controllerShowTimeoutMs = 3500
        setContentView(view)

        player.setMediaItem(item)
        player.prepare()
        player.playWhenReady = true
        setResult(RESULT_OK)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && !view.isControllerFullyVisible) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                    player.seekBack(); view.showController(); return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                    player.seekForward(); view.showController(); return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    if (player.isPlaying) player.pause() else player.play()
                    view.showController(); return true
                }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    view.showController(); return true
                }
            }
        }
        return view.dispatchKeyEvent(event) || super.dispatchKeyEvent(event)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (view.isControllerFullyVisible) {
            view.hideController()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    override fun onPause() {
        super.onPause()
        player.pause()
    }

    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }
}
