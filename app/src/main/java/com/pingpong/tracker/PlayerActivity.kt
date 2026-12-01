package com.pingpong.tracker

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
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
    private lateinit var tabYoutube: TextView
    private lateinit var tabLequipe: TextView
    private lateinit var btnExternal: TextView

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private var youtubeUrl: String = ""
    private var lequipeUrl: String = ""
    private var activeUrl: String = ""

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
        val preferLequipe = intent.getBooleanExtra(EXTRA_PREFER_LEQUIPE, false)
        val vpnRequired = intent.getBooleanExtra(EXTRA_VPN_REQUIRED, false)
        val vpnNote = intent.getStringExtra(EXTRA_VPN_NOTE).orEmpty()

        findViewById<TextView>(R.id.player_title).text = title
        findViewById<TextView>(R.id.player_subtitle).text = subtitle
        findViewById<View>(R.id.player_btn_back).setOnClickListener { finish() }

        btnExternal = findViewById(R.id.player_btn_external)
        tabYoutube = findViewById(R.id.player_tab_youtube)
        tabLequipe = findViewById(R.id.player_tab_lequipe)
        val vpnHint = findViewById<TextView>(R.id.player_vpn_hint)

        if (vpnRequired) {
            vpnHint.visibility = View.VISIBLE
            vpnHint.text = vpnNote.ifBlank { "VPN conseillé (YT)" }
        }

        tabYoutube.visibility = if (youtubeUrl.isNotBlank()) View.VISIBLE else View.GONE
        tabLequipe.visibility = if (lequipeUrl.isNotBlank()) View.VISIBLE else View.GONE

        progressBar = findViewById(R.id.player_progress)
        fullscreenContainer = findViewById(R.id.player_fullscreen_container)
        contentLayout = findViewById(R.id.player_content)
        webView = findViewById(R.id.player_webview)

        configureWebView()

        tabYoutube.setOnClickListener { loadSource(isLequipe = false) }
        tabLequipe.setOnClickListener { loadSource(isLequipe = true) }
        btnExternal.setOnClickListener { openExternal(activeUrl) }

        val startWithLequipe = preferLequipe && lequipeUrl.isNotBlank() || youtubeUrl.isBlank()
        loadSource(isLequipe = startWithLequipe)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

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
                // Keep http/https navigation inside the in-app player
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

    private fun loadSource(isLequipe: Boolean) {
        val rawUrl = if (isLequipe && lequipeUrl.isNotBlank()) lequipeUrl else youtubeUrl
        if (rawUrl.isBlank()) return

        activeUrl = rawUrl
        tabYoutube.alpha = if (!isLequipe) 1f else 0.45f
        tabLequipe.alpha = if (isLequipe) 1f else 0.45f
        btnExternal.text = if (isLequipe) "App L'Équipe ↗" else "App YouTube ↗"

        val loadUrl = if (!isLequipe) toYoutubeEmbedIfVideo(rawUrl) else rawUrl
        webView.loadUrl(loadUrl)
    }

    private fun toYoutubeEmbedIfVideo(url: String): String {
        val videoId = Regex("(?:youtube\\.com/watch\\?v=|youtu\\.be/)([A-Za-z0-9_-]{11})")
            .find(url)
            ?.groupValues
            ?.getOrNull(1)
        return if (videoId != null) {
            "https://www.youtube.com/embed/$videoId?autoplay=1&playsinline=1&rel=0"
        } else {
            url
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

    @Deprecated("Deprecated in Java")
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
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_SUBTITLE = "subtitle"
        private const val EXTRA_YOUTUBE_URL = "youtube_url"
        private const val EXTRA_LEQUIPE_URL = "lequipe_url"
        private const val EXTRA_PREFER_LEQUIPE = "prefer_lequipe"
        private const val EXTRA_VPN_REQUIRED = "vpn_required"
        private const val EXTRA_VPN_NOTE = "vpn_note"

        fun launch(
            context: Context,
            title: String,
            subtitle: String,
            youtubeUrl: String,
            lequipeUrl: String = "",
            preferLequipe: Boolean = false,
            vpnRequired: Boolean = false,
            vpnNote: String = "",
        ) {
            val intent = Intent(context, PlayerActivity::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_YOUTUBE_URL, youtubeUrl)
                putExtra(EXTRA_LEQUIPE_URL, lequipeUrl)
                putExtra(EXTRA_PREFER_LEQUIPE, preferLequipe)
                putExtra(EXTRA_VPN_REQUIRED, vpnRequired)
                putExtra(EXTRA_VPN_NOTE, vpnNote)
            }
            context.startActivity(intent)
        }
    }
}
