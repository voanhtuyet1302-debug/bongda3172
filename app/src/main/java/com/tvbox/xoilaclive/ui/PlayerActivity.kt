package com.tvbox.xoilaclive.ui

import android.annotation.SuppressLint
import android.net.http.SslError
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.tvbox.xoilaclive.databinding.ActivityPlayerBinding
import com.tvbox.xoilaclive.network.DohHttpClient
import com.tvbox.xoilaclive.scraper.XoilacScraper

@OptIn(UnstableApi::class)
class PlayerActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_MATCH_TITLE = "extra_match_title"
        const val EXTRA_MATCH_URL = "extra_match_url"
        const val EXTRA_BASE_URL = "extra_base_url"
    }

    private lateinit var binding: ActivityPlayerBinding
    private var exoPlayer: ExoPlayer? = null
    private val uiHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var hasCapturedStream = false
    private var isWebMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val title = intent.getStringExtra(EXTRA_MATCH_TITLE).orEmpty()
        val matchUrl = intent.getStringExtra(EXTRA_MATCH_URL).orEmpty()
        val baseUrl = intent.getStringExtra(EXTRA_BASE_URL) ?: "https://xoilac40.me"

        binding.tvMatchTitle.text = title
        binding.btnToggleMode.setOnClickListener {
            togglePlaybackMode()
        }

        initExoPlayer(baseUrl)
        initStreamSnifferWebView(matchUrl)
        scheduleAutoHideOverlay()
    }

    private fun initExoPlayer(refererUrl: String) {
        val dataSourceFactory = OkHttpDataSource.Factory(DohHttpClient.instance)
            .setUserAgent(DohHttpClient.DESKTOP_USER_AGENT)
            .setDefaultRequestProperties(
                mapOf(
                    "Referer" to "$refererUrl/",
                    "Origin" to refererUrl
                )
            )

        exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .also { player ->
                binding.exoPlayerView.player = player
                player.playWhenReady = true
            }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun initStreamSnifferWebView(matchUrl: String) {
        val adblockJs = XoilacScraper.loadAssetScript(this, "adblock.js")

        binding.playerWebView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            userAgentString = DohHttpClient.DESKTOP_USER_AGENT
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            setSupportMultipleWindows(false)
        }

        binding.playerWebView.webChromeClient = WebChromeClient()
        binding.playerWebView.webViewClient = object : WebViewClient() {

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val target = request?.url?.toString().orEmpty()
                val isAdRedirect = target.contains("bet", true) ||
                    target.contains("casino", true) ||
                    target.contains("nhacai", true)
                return isAdRedirect
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val url = request?.url?.toString().orEmpty()
                if (!hasCapturedStream && (url.contains(".m3u8") || url.contains(".flv"))) {
                    hasCapturedStream = true
                    val referer = request?.requestHeaders?.get("Referer") ?: matchUrl
                    uiHandler.post {
                        playDirectStreamInExoPlayer(url, referer)
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                view?.evaluateJavascript(adblockJs, null)
            }

            @SuppressLint("WebViewClientOnReceivedSslError")
            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                handler?.proceed()
            }
        }

        binding.playerWebView.loadUrl(matchUrl)

        uiHandler.postDelayed({
            if (!hasCapturedStream && !isFinishing) {
                switchToWebMode("Phát qua Trình phát Web nhúng")
            }
        }, 9000L)
    }

    private fun playDirectStreamInExoPlayer(streamUrl: String, referer: String) {
        isWebMode = false
        binding.playerWebView.visibility = View.INVISIBLE
        binding.exoPlayerView.visibility = View.VISIBLE
        binding.tvStreamMode.text = "Luồng gốc HLS (.m3u8) - Mượt không quảng cáo"

        val dataSourceFactory = OkHttpDataSource.Factory(DohHttpClient.instance)
            .setUserAgent(DohHttpClient.DESKTOP_USER_AGENT)
            .setDefaultRequestProperties(mapOf("Referer" to referer))

        exoPlayer?.stop()
        exoPlayer?.release()

        exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .also { player ->
                binding.exoPlayerView.player = player
                player.setMediaItem(MediaItem.fromUri(streamUrl))
                player.prepare()
                player.playWhenReady = true
            }

        binding.playerWebView.loadUrl("about:blank")
    }

    private fun switchToWebMode(status: String) {
        isWebMode = true
        exoPlayer?.pause()
        binding.exoPlayerView.visibility = View.GONE
        binding.playerWebView.visibility = View.VISIBLE
        binding.tvStreamMode.text = status
    }

    private fun togglePlaybackMode() {
        val matchUrl = intent.getStringExtra(EXTRA_MATCH_URL).orEmpty()
        if (isWebMode) {
            hasCapturedStream = false
            isWebMode = false
            binding.playerWebView.visibility = View.INVISIBLE
            binding.exoPlayerView.visibility = View.VISIBLE
            binding.tvStreamMode.text = "Đang dò lại luồng .m3u8..."
            binding.playerWebView.loadUrl(matchUrl)
        } else {
            binding.playerWebView.loadUrl(matchUrl)
            switchToWebMode("Chế độ Trình phát Web")
        }
    }

    private fun scheduleAutoHideOverlay() {
        uiHandler.removeCallbacksAndMessages("hide_overlay")
        binding.topOverlay.visibility = View.VISIBLE
        uiHandler.postAtTime({
            binding.topOverlay.visibility = View.GONE
        }, "hide_overlay", SystemClock.uptimeMillis() + 5000L)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP || event.keyCode == KeyEvent.KEYCODE_MENU) {
                scheduleAutoHideOverlay()
                binding.btnToggleMode.requestFocus()
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStop() {
        super.onStop()
        exoPlayer?.pause()
    }

    override fun onDestroy() {
        uiHandler.removeCallbacksAndMessages(null)
        exoPlayer?.release()
        exoPlayer = null
        binding.playerWebView.destroy()
        super.onDestroy()
    }
}
