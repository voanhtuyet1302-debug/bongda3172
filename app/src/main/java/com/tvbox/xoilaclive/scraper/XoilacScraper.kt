package com.tvbox.xoilaclive.scraper

import android.content.Context
import com.tvbox.xoilaclive.model.MatchFilter
import com.tvbox.xoilaclive.model.MatchItem
import com.tvbox.xoilaclive.network.DohHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONTokener
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object XoilacScraper {

    private val timeRegex = Regex("\\b\\d{1,2}:\\d{2}\\s*-?\\s*\\d{1,2}/\\d{1,2}\\b")
    private val scoreRegex = Regex("\\b\\d+\\s*-\\s*\\d+\\b")
    private val blvRegex = Regex("BLV[^X\\n]+")

    fun loadAssetScript(context: Context, fileName: String): String {
        return context.assets.open(fileName).bufferedReader().use { it.readText() }
    }

    /**
     * Lop 1: Thu cao truc tiep HTML qua OkHttp + DNS-over-HTTPS (1.1.1.1) + Jsoup.
     */
    suspend fun fetchViaJsoup(baseUrl: String): List<MatchItem> = withContext(Dispatchers.IO) {
        try {
            val cleanBase = baseUrl.trimEnd('/')
            val req = Request.Builder()
                .url(cleanBase)
                .header("User-Agent", DohHttpClient.DESKTOP_USER_AGENT)
                .header("Accept-Language", "vi-VN,vi;q=0.9,en-US;q=0.8")
                .build()

            DohHttpClient.instance.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return@withContext emptyList()
                val doc = Jsoup.parse(html, cleanBase)
                parseHtmlDocument(doc, cleanBase)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseHtmlDocument(doc: Element, baseUrl: String): List<MatchItem> {
        val results = mutableListOf<MatchItem>()
        val cardSelectors = listOf(
            ".grid-matches__item",
            ".match-item",
            ".card-match",
            ".soccer-item",
            "div[class*=match-card]",
            "div[class*=grid-match] > div"
        )

        var elements = doc.select(cardSelectors.joinToString(", "))
        if (elements.isEmpty()) {
            elements = doc.select("a[href*=/truc-tiep/], a[href*=xem-bong-da]")
                .mapNotNull { it.parent()?.parent() }
                .distinct()
                .let { org.jsoup.select.Elements(it) }
        }

        val (todayStr, tomorrowStr) = getTodayTomorrowStrings()

        elements.forEachIndexed { index, card ->
            val linkEl = if (card.`is`("a")) card else card.selectFirst("a[href]")
            val rawHref = linkEl?.attr("abs:href")?.ifBlank { linkEl.attr("href") }.orEmpty()
            val matchUrl = when {
                rawHref.startsWith("http") -> rawHref
                rawHref.startsWith("/") -> "$baseUrl$rawHref"
                else -> baseUrl
            }

            val league = card.selectFirst("[class*=league], [class*=tournament], .header-left, .title-league")
                ?.text()?.trim().orEmpty()

            val timeDate = card.selectFirst("[class*=time], [class*=date], .header-right")
                ?.text()?.trim()
                ?: timeRegex.find(card.text())?.value.orEmpty()

            val fullTextUpper = card.text().uppercase(Locale.getDefault())
            val isLive = fullTextUpper.contains("ĐANG TRỰC TIẾP") ||
                fullTextUpper.contains("TRỰC TIẾP") ||
                fullTextUpper.contains("LIVE") ||
                card.selectFirst("[class*=live], .badge-live") != null

            val teamNames = card.select("[class*=team-name], [class*=club-name], .name, .team span")
                .map { it.text().trim() }
                .filter { it.length >= 2 && !it.equals("XEM NGAY", true) }

            val logos = card.select("img")
                .map { it.attr("abs:src").ifBlank { it.attr("data-src") }.ifBlank { it.attr("src") } }
                .filter { it.isNotBlank() && !it.contains("icon", true) }

            if (teamNames.size >= 2) {
                val homeName = teamNames.first()
                val awayName = teamNames.last()
                val score = card.selectFirst("[class*=score], .result")?.text()?.trim()
                    ?: scoreRegex.find(card.text())?.value
                    ?: if (isLive) "0 - 0" else "VS"

                val blv = card.selectFirst("[class*=blv], [class*=commentator], .caster")
                    ?.text()?.trim()
                    ?: blvRegex.find(card.text())?.value?.trim()
                    ?: "BLV XOILAC"

                results.add(
                    MatchItem(
                        id = "jsoup_$index",
                        league = league.ifBlank { "Giải bóng đá Quốc tế" },
                        isLive = isLive,
                        statusText = if (isLive) "ĐANG TRỰC TIẾP" else "SẮP DIỄN RA",
                        timeDate = timeDate.ifBlank { todayStr },
                        homeName = homeName,
                        homeLogo = normalizeUrl(logos.getOrNull(0).orEmpty(), baseUrl),
                        awayName = awayName,
                        awayLogo = normalizeUrl(logos.getOrNull(1).orEmpty(), baseUrl),
                        scoreText = score,
                        commentators = blv,
                        matchUrl = matchUrl,
                        categories = buildCategories(isLive, timeDate, todayStr, tomorrowStr)
                    )
                )
            }
        }
        return results
    }

    fun parseWebViewJson(rawEvalResult: String?, baseUrl: String): List<MatchItem> {
        if (rawEvalResult.isNullOrBlank() || rawEvalResult == "null") return emptyList()
        return try {
            val unescaped = JSONTokener(rawEvalResult).nextValue()?.toString().orEmpty()
            val arr = JSONArray(unescaped)
            val (todayStr, tomorrowStr) = getTodayTomorrowStrings()
            val list = mutableListOf<MatchItem>()

            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val isLive = obj.optBoolean("isLive", false)
                val timeDate = obj.optString("timeDate", "")
                list.add(
                    MatchItem(
                        id = "wv_$i",
                        league = obj.optString("league", "Giải bóng đá"),
                        isLive = isLive,
                        statusText = if (isLive) "ĐANG TRỰC TIẾP" else "SẮP DIỄN RA",
                        timeDate = timeDate.ifBlank { todayStr },
                        homeName = obj.optString("homeName", "Đội nhà"),
                        homeLogo = normalizeUrl(obj.optString("homeLogo", ""), baseUrl),
                        awayName = obj.optString("awayName", "Đội khách"),
                        awayLogo = normalizeUrl(obj.optString("awayLogo", ""), baseUrl),
                        scoreText = obj.optString("scoreText", if (isLive) "0 - 0" else "VS"),
                        commentators = obj.optString("commentators", "BLV XOILAC"),
                        matchUrl = obj.optString("matchUrl", baseUrl),
                        categories = buildCategories(isLive, timeDate, todayStr, tomorrowStr)
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getDemoFallbackMatches(baseUrl: String): List<MatchItem> {
        val (todayStr, tomorrowStr) = getTodayTomorrowStrings()
        return listOf(
            MatchItem(
                id = "demo_1",
                league = "Giải bóng đá Ngoại hạng Anh",
                isLive = true,
                statusText = "ĐANG TRỰC TIẾP",
                timeDate = "22:00 - $todayStr",
                homeName = "Aston Villa",
                homeLogo = "",
                awayName = "Crystal Palace",
                awayLogo = "",
                scoreText = "0 - 3",
                commentators = "BLV 7UP",
                matchUrl = baseUrl,
                categories = setOf(MatchFilter.ALL, MatchFilter.LIVE, MatchFilter.TODAY)
            ),
            MatchItem(
                id = "demo_2",
                league = "Giải bóng đá Ngoại hạng Anh",
                isLive = true,
                statusText = "ĐANG TRỰC TIẾP",
                timeDate = "23:35 - $todayStr",
                homeName = "Manchester United",
                homeLogo = "",
                awayName = "CLB Coventry",
                awayLogo = "",
                scoreText = "0 - 0",
                commentators = "BLV REVIVE | BLV C2 | BLV SODA",
                matchUrl = baseUrl,
                categories = setOf(MatchFilter.ALL, MatchFilter.LIVE, MatchFilter.TODAY)
            ),
            MatchItem(
                id = "demo_3",
                league = "Giải bóng đá Ngoại hạng Anh",
                isLive = true,
                statusText = "ĐANG TRỰC TIẾP",
                timeDate = "22:00 - $todayStr",
                homeName = "Bournemouth",
                homeLogo = "",
                awayName = "CLB Hull City",
                awayLogo = "",
                scoreText = "0 - 1",
                commentators = "BLV HỔ VẰN",
                matchUrl = baseUrl,
                categories = setOf(MatchFilter.ALL, MatchFilter.LIVE, MatchFilter.TODAY)
            ),
            MatchItem(
                id = "demo_4",
                league = "Giải hạng Nhất Anh",
                isLive = false,
                statusText = "SẮP DIỄN RA",
                timeDate = "02:00 - $tomorrowStr",
                homeName = "CLB Leeds",
                homeLogo = "",
                awayName = "CLB Ipswich",
                awayLogo = "",
                scoreText = "VS",
                commentators = "BLV SAMURAI",
                matchUrl = baseUrl,
                categories = setOf(MatchFilter.ALL, MatchFilter.TOMORROW)
            )
        )
    }

    private fun buildCategories(
        isLive: Boolean,
        timeDate: String,
        todayStr: String,
        tomorrowStr: String
    ): Set<MatchFilter> {
        val set = mutableSetOf(MatchFilter.ALL)
        if (isLive) set.add(MatchFilter.LIVE)
        if (timeDate.contains(todayStr) || isLive) set.add(MatchFilter.TODAY)
        if (timeDate.contains(tomorrowStr)) set.add(MatchFilter.TOMORROW)
        return set
    }

    private fun getTodayTomorrowStrings(): Pair<String, String> {
        val sdf = SimpleDateFormat("dd/MM", Locale.getDefault())
        val cal = Calendar.getInstance()
        val today = sdf.format(cal.time)
        cal.add(Calendar.DAY_OF_YEAR, 1)
        val tomorrow = sdf.format(cal.time)
        return today to tomorrow
    }

    private fun normalizeUrl(url: String, baseUrl: String): String {
        return when {
            url.isBlank() -> ""
            url.startsWith("http") -> url
            url.startsWith("//") -> "https:$url"
            url.startsWith("/") -> "${baseUrl.trimEnd('/')}$url"
            else -> "${baseUrl.trimEnd('/')}/$url"
        }
    }
}
