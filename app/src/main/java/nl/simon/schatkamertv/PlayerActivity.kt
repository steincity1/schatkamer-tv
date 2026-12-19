package nl.simon.schatkamertv

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

@OptIn(UnstableApi::class)
class PlayerActivity : Activity() {

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_SUBTITLE = "subtitle"
        const val EXTRA_IMAGE = "image"
        const val EXTRA_DATE = "date"
        const val EXTRA_MEDIATYPE = "mediaType"
    }

    private var player: ExoPlayer? = null
    private lateinit var view: PlayerView
    private lateinit var status: TextView
    private var destroyed = false
    private lateinit var self: Item
    private val saver = android.os.Handler(android.os.Looper.getMainLooper())
    private val saveTick = object : Runnable {
        override fun run() {
            saveProgress()
            saver.postDelayed(this, 10_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_ID) ?: run { finish(); return }
        val title = intent.getStringExtra(EXTRA_TITLE) ?: ""
        self = Item(
            Kind.PROGRAM, id, title,
            intent.getStringExtra(EXTRA_SUBTITLE) ?: "",
            intent.getStringExtra(EXTRA_IMAGE),
            true,
            intent.getStringExtra(EXTRA_DATE),
            intent.getStringExtra(EXTRA_MEDIATYPE)
        )

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        view = PlayerView(this)
        view.keepScreenOn = true
        view.setShowNextButton(false)
        view.setShowPreviousButton(false)
        view.controllerShowTimeoutMs = 3500
        root.addView(view, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        status = TextView(this).apply {
            text = "Laden: $title"
            setTextColor(Color.WHITE)
            textSize = 22f
            gravity = Gravity.CENTER
        }
        root.addView(status, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)

        Thread {
            try {
                val st = Api.stream(id)
                runOnUiThread { if (!destroyed) start(st, title) }
            } catch (e: Exception) {
                runOnUiThread { fail("Kan de video niet ophalen: ${e.message}") }
            }
        }.start()
    }

    private fun start(st: Stream, title: String) {
        val upstream = DefaultHttpDataSource.Factory()
            .setUserAgent(Api.UA)
            .setDefaultRequestProperties(mapOf("Referer" to Api.SITE + "/", "Origin" to Api.SITE))
            .setAllowCrossProtocolRedirects(true)

        // Alle verzoeken naar het videonetwerk krijgen de ondertekening mee.
        val signed = ResolvingDataSource.Factory(upstream) { spec ->
            val u = spec.uri
            if (u.host == Api.CDN_HOST && u.getQueryParameter("Key-Pair-Id") == null) {
                spec.withUri(u.buildUpon().encodedQuery(st.query).build())
            } else spec
        }

        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(signed))
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
        player = p
        view.player = p

        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                fail("Afspelen mislukt (${error.errorCodeName})")
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) status.text = ""
                if (state == Player.STATE_ENDED) finish()
            }
        })

        val item = MediaItem.Builder()
            .setUri(st.url)
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
            .setDrmConfiguration(
                MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
                    .setLicenseUri(Api.LICENSE)
                    .build()
            )
            .build()
        p.setMediaItem(item)
        p.prepare()
        val resume = Store.resumePos(this, self.id)
        if (resume > 0) {
            p.seekTo(resume)
            Toast.makeText(this, "Verdergegaan waar je gebleven was", Toast.LENGTH_SHORT).show()
        }
        p.playWhenReady = true
        saver.postDelayed(saveTick, 10_000)
    }

    private fun saveProgress() {
        val p = player ?: return
        val dur = if (p.duration > 0) p.duration else 0L
        Store.saveProgress(this, self, p.currentPosition, dur)
    }

    private fun toggleFavorite() {
        val now = Store.toggleFavorite(this, self)
        Toast.makeText(this, if (now) "Toegevoegd aan favorieten" else "Uit favorieten gehaald",
            Toast.LENGTH_SHORT).show()
    }

    private fun fail(msg: String) {
        if (destroyed) return
        status.text = msg
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val p = player
        if (p != null && event.action == KeyEvent.ACTION_DOWN && !view.isControllerFullyVisible) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                    p.seekBack(); view.showController(); return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                    p.seekForward(); view.showController(); return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    if (p.isPlaying) p.pause() else p.play()
                    view.showController(); return true
                }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    view.showController(); return true
                }
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_BOOKMARK, KeyEvent.KEYCODE_PROG_YELLOW -> {
                    toggleFavorite(); return true
                }
            }
        }
        return view.dispatchKeyEvent(event) || super.dispatchKeyEvent(event)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (player != null && view.isControllerFullyVisible) {
            view.hideController()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    override fun onPause() {
        super.onPause()
        saveProgress()
        player?.pause()
    }

    override fun onDestroy() {
        destroyed = true
        saver.removeCallbacks(saveTick)
        saveProgress()
        player?.release()
        player = null
        super.onDestroy()
    }
}
