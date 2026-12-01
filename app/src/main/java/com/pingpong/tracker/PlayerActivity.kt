package com.pingpong.tracker

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

class PlayerActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var fullscreenContainer: FrameLayout
    private lateinit var contentLayout: View

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private var youtubeUrl: String = ""
    private var lequipeUrl: String = ""

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false

        val root = findViewById<View>(R.id.player_root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Live PingPong" }
        val subtitle = intent.getStringExtra(EXTRA_SUBTITLE).orEmpty()
        youtubeUrl = intent.getStringExtra(EXTRA_YOUTUBE_URL).orEmpty()
        lequipeUrl = intent.getStringExtra(EXTRA_LEQUIPE_URL).orEmpty()
        val vpnRequired = intent.getBooleanExtra(EXTRA_VPN_REQUIRED, false)
        val vpnNote = intent.getStringExtra(EXTRA_VPN_NOTE).orEmpty()

        findViewById<TextView>(R.id.player_title).text = title
        findViewById<TextView>(R.id.player_subtitle).text = subtitle
        findViewById<View>(R.id.player_btn_back).setOnClickListener { finish() }

        val btnLequipe = findViewById<TextView>(R.id.player_btn_lequipe)
        val btnExternal = findViewById<TextView>(R.id.player_btn_external)
        val vpnHint = findViewById<TextView>(R.id.player_vpn_hint)

        if (vpnRequired) {
            vpnHint.visibility = View.VISIBLE
            vpnHint.text = vpnNote.ifBlank { "VPN conseillé sur YouTube (ou cliquez sur L'ÉQUIPE ↗)" }
        }

        if (lequipeUrl.isNotBlank()) {
            btnLequipe.visibility = View.VISIBLE
            btnLequipe.setOnClickListener { openExternal(lequipeUrl) }
        }

        btnExternal.setOnClickListener { openExternal(youtubeUrl.ifBlank { lequipeUrl }) }

        progressBar = findViewById(R.id.player_progress)
        fullscreenContainer = findViewById(R.id.player_fullscreen_container)
        contentLayout = findViewById(R.id.player_content)
        webView = findViewById(R.id.player_webview)

        configureWebView()
        loadCleanYoutubePlayer(youtubeUrl)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.setBackgroundColor(Color.BLACK)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                if (url.isNullOrBlank()) return false
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    return false
                }
                return true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.progress = newProgress
                progressBar.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                fullscreenContainer.addView(view)
                fullscreenContainer.visibility = View.VISIBLE
                contentLayout.visibility = View.GONE
            }

            override fun onHideCustomView() {
                exitFullscreenVideo()
            }
        }
    }

    /**
     * Loads a pure distraction-free full-bleed YouTube embed (no comments, no YT chrome)
     * for both direct video URLs and known official channels (@WTTGlobal, @ITTFWorld).
     */
    private fun loadCleanYoutubePlayer(url: String) {
        if (url.isBlank()) return
        val embedSrc = resolveCleanEmbedUrl(url)
        if (embedSrc != null) {
            val html = """
                <!doctype html>
                <html>
                <head>
                  <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1" />
                  <style>
                    html, body { margin:0; padding:0; width:100%; height:100%; background:#000; overflow:hidden; }
                    iframe { position:fixed; inset:0; width:100%; height:100%; border:0; }
                  </style>
                </head>
                <body>
                  <iframe
                    src="$embedSrc"
                    allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; fullscreen"
                    allowfullscreen>
                  </iframe>
                </body>
                </html>
            """.trimIndent()
            webView.loadDataWithBaseURL(
                "https://www.youtube-nocookie.com",
                html,
                "text/html",
                "utf-8",
                null,
            )
        } else {
            webView.loadUrl(url)
        }
    }

    private fun resolveCleanEmbedUrl(url: String): String? {
        val videoId = Regex("(?:youtube\\.com/watch\\?v=|youtu\\.be/)([A-Za-z0-9_-]{11})")
            .find(url)
            ?.groupValues
            ?.getOrNull(1)
        if (videoId != null) {
            return "https://www.youtube-nocookie.com/embed/$videoId?autoplay=1&playsinline=1&rel=0&modestbranding=1"
        }

        val lower = url.lowercase()
        val channelId = when {
            lower.contains("@wttglobal") -> CHANNEL_WTT
            lower.contains("@ittfworld") -> CHANNEL_ITTF
            else -> null
        }
        return channelId?.let {
            "https://www.youtube-nocookie.com/embed/live_stream?channel=$it&autoplay=1&playsinline=1&rel=0&modestbranding=1"
        }
    }

    private fun openExternal(url: String) {
        if (url.isBlank()) return
        if (url.contains("lequipe.fr", ignoreCase = true)) {
            try {
                startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        setPackage("fr.lequipe.lequipedetout")
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                )
                return
            } catch (_: Exception) {
                // fallback
            }
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(this, "Impossible d'ouvrir l'application externe.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun exitFullscreenVideo() {
        customView?.let { fullscreenContainer.removeView(it) }
        customView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        fullscreenContainer.visibility = View.GONE
        contentLayout.visibility = View.VISIBLE
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        when {
            customView != null -> exitFullscreenVideo()
            webView.canGoBack() -> webView.goBack()
            else -> super.onBackPressed()
        }
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_WTT = "UC9ckyA_A3MfXUa0ttxMoIZw"
        private const val CHANNEL_ITTF = "UC2ySPiV4DZp58qQ4KES2o1g"

        private const val EXTRA_TITLE = "title"
        private const val EXTRA_SUBTITLE = "subtitle"
        private const val EXTRA_YOUTUBE_URL = "youtube_url"
        private const val EXTRA_LEQUIPE_URL = "lequipe_url"
        private const val EXTRA_VPN_REQUIRED = "vpn_required"
        private const val EXTRA_VPN_NOTE = "vpn_note"

        fun launch(
            context: Context,
            title: String,
            subtitle: String,
            youtubeUrl: String,
            lequipeUrl: String = "",
            vpnRequired: Boolean = false,
            vpnNote: String = "",
        ) {
            val intent = Intent(context, PlayerActivity::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_YOUTUBE_URL, youtubeUrl)
                putExtra(EXTRA_LEQUIPE_URL, lequipeUrl)
                putExtra(EXTRA_VPN_REQUIRED, vpnRequired)
                putExtra(EXTRA_VPN_NOTE, vpnNote)
            }
            context.startActivity(intent)
        }
    }
}
