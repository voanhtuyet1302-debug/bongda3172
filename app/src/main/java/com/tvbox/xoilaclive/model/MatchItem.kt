package com.tvbox.xoilaclive.model

enum class MatchFilter {
    ALL, LIVE, TODAY, TOMORROW
}

data class MatchItem(
    val id: String,
    val league: String,
    val isLive: Boolean,
    val statusText: String,
    val timeDate: String,
    val homeName: String,
    val homeLogo: String,
    val awayName: String,
    val awayLogo: String,
    val scoreText: String,
    val commentators: String,
    val matchUrl: String,
    val categories: Set<MatchFilter>
)
