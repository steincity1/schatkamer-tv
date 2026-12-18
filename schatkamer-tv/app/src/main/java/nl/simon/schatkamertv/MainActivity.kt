package nl.simon.schatkamertv

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast

class MainActivity : Activity() {

    companion object {
        const val HOME = "https://schatkamer.beeldengeluid.nl/"
        const val ORIGIN = "https://schatkamer.beeldengeluid.nl"
        private const val REQ_PLAYER = 1
        private val MEDIA = Regex("""\.(m3u8|mpd|mp4|m4a|m4v|mp3|aac)(\?|#|$)""")
    }

    private lateinit var root: FrameLayout
    private lateinit var web: WebView
    private var tvJs = ""

    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null

    private val main = Handler(Looper.getMainLooper())
    private val mediaUrls = mutableListOf<String>()
    private val fallbackPages = mutableSetOf<String>()
    private var launching = false
    private var lastPage = ""

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tvJs = assets.open("tv.js").bufferedReader().use { it.readText() }

        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        web = WebView(this)
        web.setBackgroundColor(Color.BLACK)
        root.addView(web, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
        }
        web.isFocusable = true
        web.isFocusableInTouchMode = true
        web.addJavascriptInterface(Bridge(), "SchatkamerTV")

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val host = request.url.host ?: return true
                // Alleen binnen Beeld & Geluid blijven; andere links negeren.
                return !host.endsWith("beeldengeluid.nl")
            }

            override fun onPageFinished(view: WebView, url: String) {
                inject()
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                synchronized(mediaUrls) { mediaUrls.clear() }
                inject()
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val u = request.url.toString()
                if (MEDIA.containsMatchIn(u.lowercase())) {
                    synchronized(mediaUrls) { if (!mediaUrls.contains(u)) mediaUrls.add(u) }
                }
                return null
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (customView != null) { callback.onCustomViewHidden(); return }
                customView = view
                customCallback = callback
                root.addView(view, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                web.visibility = View.GONE
                view.keepScreenOn = true
            }

            override fun onHideCustomView() {
                hideCustomView()
            }
        }

        if (savedInstanceState != null) web.restoreState(savedInstanceState) else web.loadUrl(HOME)
        web.requestFocus()
    }

    private fun inject() {
        web.evaluateJavascript(tvJs, null)
    }

    private fun hideCustomView() {
        val v = customView ?: return
        root.removeView(v)
        customView = null
        customCallback = null
        web.visibility = View.VISIBLE
        web.requestFocus()
    }

    inner class Bridge {
        @JavascriptInterface
        fun onMediaPlay(src: String, page: String) {
            main.post { handlePlay(src, page) }
        }
    }

    private fun handlePlay(src: String, page: String) {
        if (launching || fallbackPages.contains(page)) return
        launching = true
        lastPage = page
        web.evaluateJavascript("window.__skPauseAll && window.__skPauseAll()", null)
        // Even wachten zodat de website de videolijst (m3u8/mpd) kan opvragen.
        main.postDelayed({ choose(src, page) }, 1500)
    }

    private fun choose(src: String, page: String) {
        val list = synchronized(mediaUrls) { mediaUrls.toList() }
        val direct = if (src.startsWith("http")) src else null
        val manifest = list.firstOrNull {
            val l = it.lowercase(); l.contains(".m3u8") || l.contains(".mpd")
        }
        val url = direct ?: manifest ?: list.firstOrNull()
        if (url == null) {
            launching = false
            fallback(page)
            return
        }
        val cookie = CookieManager.getInstance().getCookie(url) ?: ""
        val pageCookie = CookieManager.getInstance().getCookie(page) ?: ""
        val i = Intent(this, PlayerActivity::class.java)
            .putExtra(PlayerActivity.EXTRA_URL, url)
            .putExtra(PlayerActivity.EXTRA_PAGE, page)
            .putExtra(PlayerActivity.EXTRA_UA, web.settings.userAgentString)
            .putExtra(PlayerActivity.EXTRA_COOKIE, cookie.ifEmpty { pageCookie })
        @Suppress("DEPRECATION")
        startActivityForResult(i, REQ_PLAYER)
    }

    private fun fallback(page: String) {
        fallbackPages.add(page)
        Toast.makeText(this, "Afspelen met de speler van de website", Toast.LENGTH_SHORT).show()
        web.evaluateJavascript("window.__skFallback && window.__skFallback()", null)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_PLAYER) return
        launching = false
        if (resultCode == PlayerActivity.RESULT_FAILED) fallback(lastPage)
        web.requestFocus()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            customView != null -> {
                customCallback?.onCustomViewHidden()
                hideCustomView()
            }
            web.canGoBack() -> web.goBack()
            else -> {
                @Suppress("DEPRECATION")
                super.onBackPressed()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
    }

    override fun onPause() {
        web.onPause()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
