package com.tvbox.xoilaclive.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.http.SslError
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.SslErrorHandler
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.tvbox.xoilaclive.databinding.ActivityMainBinding
import com.tvbox.xoilaclive.model.MatchFilter
import com.tvbox.xoilaclive.model.MatchItem
import com.tvbox.xoilaclive.network.DohHttpClient
import com.tvbox.xoilaclive.scraper.XoilacScraper
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: MatchAdapter

    private val prefs by lazy { getSharedPreferences("xoilac_tv_prefs", Context.MODE_PRIVATE) }
    private val mainHandler = Handler(Looper.getMainLooper())

    private var allMatches: List<MatchItem> = emptyList()
    private var currentFilter: MatchFilter = MatchFilter.ALL

    companion object {
        private const val KEY_BASE_URL = "base_url"
        private const val DEFAULT_BASE_URL = "https://xoilac40.me"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupRecyclerView()
        setupFilterTabs()
        setupHeadlessWebView()

        loadMatchData()
    }

    private fun setupRecyclerView() {
        adapter = MatchAdapter { match ->
            val intent = Intent(this, PlayerActivity::class.java).apply {
                putExtra(PlayerActivity.EXTRA_MATCH_TITLE, "${match.homeName} vs ${match.awayName}")
                putExtra(PlayerActivity.EXTRA_MATCH_URL, match.matchUrl)
                putExtra(PlayerActivity.EXTRA_BASE_URL, getBaseUrl())
            }
            startActivity(intent)
        }
        binding.rvMatches.layoutManager = GridLayoutManager(this, 2)
        binding.rvMatches.adapter = adapter
    }

    private fun setupFilterTabs() {
        updateSelectedTabUI(MatchFilter.ALL)

        binding.tabAll.setOnClickListener { applyFilter(MatchFilter.ALL) }
        binding.tabLive.setOnClickListener { applyFilter(MatchFilter.LIVE) }
        binding.tabToday.setOnClickListener { applyFilter(MatchFilter.TODAY) }
        binding.tabTomorrow.setOnClickListener { applyFilter(MatchFilter.TOMORROW) }

        binding.btnRefresh.setOnClickListener { loadMatchData() }
        binding.btnDomainConfig.setOnClickListener { showDomainConfigDialog() }

        binding.tabAll.requestFocus()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupHeadlessWebView() {
        binding.headlessWebView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            userAgentString = DohHttpClient.DESKTOP_USER_AGENT
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            loadsImagesAutomatically = false
        }

        binding.headlessWebView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                mainHandler.postDelayed({
                    extractFromRenderedDom()
                }, 2800L)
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
    }

    private fun loadMatchData() {
        val baseUrl = getBaseUrl()
        binding.progressBar.visibility = View.VISIBLE
        binding.tvStatusInfo.text = "Đang kéo dữ liệu: $baseUrl"

        lifecycleScope.launch {
            val fastMatches = XoilacScraper.fetchViaJsoup(baseUrl)
            if (fastMatches.isNotEmpty()) {
                onMatchesLoaded(fastMatches, "Trực tuyến (${fastMatches.size} trận)")
            } else {
                binding.tvStatusInfo.text = "Đang đồng bộ DOM trực tiếp..."
                binding.headlessWebView.loadUrl(baseUrl)
            }
        }
    }

    private fun extractFromRenderedDom() {
        val baseUrl = getBaseUrl()
        val jsCode = XoilacScraper.loadAssetScript(this, "xoilac_scraper.js")
        binding.headlessWebView.evaluateJavascript(jsCode) { rawJson ->
            val domMatches = XoilacScraper.parseWebViewJson(rawJson, baseUrl)
            if (domMatches.isNotEmpty()) {
                onMatchesLoaded(domMatches, "Đã đồng bộ Web (${domMatches.size} trận)")
            } else if (allMatches.isEmpty()) {
                val demo = XoilacScraper.getDemoFallbackMatches(baseUrl)
                onMatchesLoaded(demo, "Chế độ mẫu (Kiểm tra tên miền ⚙)")
            } else {
                binding.progressBar.visibility = View.GONE
            }
        }
    }

    private fun onMatchesLoaded(matches: List<MatchItem>, statusLabel: String) {
        allMatches = matches
        binding.progressBar.visibility = View.GONE
        binding.tvStatusInfo.text = statusLabel

        val allCount = matches.size
        val liveCount = matches.count { it.categories.contains(MatchFilter.LIVE) }
        val todayCount = matches.count { it.categories.contains(MatchFilter.TODAY) }
        val tomorrowCount = matches.count { it.categories.contains(MatchFilter.TOMORROW) }

        binding.tabAll.text = "⚽ Tất cả  $allCount"
        binding.tabLive.text = "((•)) Đang Live  $liveCount"
        binding.tabToday.text = "📅 Hôm Nay  $todayCount"
        binding.tabTomorrow.text = "📅 Ngày Mai  $tomorrowCount"

        applyFilter(currentFilter)
    }

    private fun applyFilter(filter: MatchFilter) {
        currentFilter = filter
        updateSelectedTabUI(filter)
        val filtered = if (filter == MatchFilter.ALL) {
            allMatches
        } else {
            allMatches.filter { it.categories.contains(filter) }
        }
        adapter.submitList(filtered)
    }

    private fun updateSelectedTabUI(selected: MatchFilter) {
        binding.tabAll.isSelected = selected == MatchFilter.ALL
        binding.tabLive.isSelected = selected == MatchFilter.LIVE
        binding.tabToday.isSelected = selected == MatchFilter.TODAY
        binding.tabTomorrow.isSelected = selected == MatchFilter.TOMORROW
    }

    private fun getBaseUrl(): String =
        prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL

    private fun showDomainConfigDialog() {
        val input = EditText(this).apply {
            setText(getBaseUrl())
            setSelection(text.length)
        }
        AlertDialog.Builder(this)
            .setTitle("Cấu hình tên miền Xoilac")
            .setMessage("Khi trang đổi tên miền mới (ví dụ xoilac41...), bạn chỉ cần nhập URL mới vào đây:")
            .setView(input)
            .setPositiveButton("Lưu & Tải lại") { _, _ ->
                val newUrl = input.text.toString().trim().trimEnd('/')
                if (newUrl.startsWith("http")) {
                    prefs.edit().putString(KEY_BASE_URL, newUrl).apply()
                    loadMatchData()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        binding.headlessWebView.destroy()
        super.onDestroy()
    }
}
