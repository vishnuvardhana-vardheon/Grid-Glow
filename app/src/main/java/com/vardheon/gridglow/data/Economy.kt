package com.vardheon.gridglow.data

import com.vardheon.gridglow.game.GameMode
import com.vardheon.gridglow.online.RemoteSettings
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Coin economy. All tunable numbers come from Remote Config (with safe defaults)
 * so prices and rewards can change without an app update.
 */
object Economy {
    fun themePrice(id: String): Int = when (id) {
        "neon" -> 0
        else -> RemoteSettings.long("price_theme_$id", defaultThemePrice(id).toLong()).toInt()
    }
    private fun defaultThemePrice(id: String) = when (id) {
        "aurora" -> 600; "sunset" -> 900; "candy" -> 1200; "emerald" -> 1500; "frost" -> 2000; else -> 1000
    }

    val styles = listOf("gloss", "jelly", "neon", "crystal")
    fun stylePrice(id: String): Int = when (id) {
        "gloss" -> 0
        else -> RemoteSettings.long("price_style_$id", when (id) { "jelly" -> 800L; "neon" -> 1200L; else -> 1800L }).toInt()
    }

    val bombPrice get() = RemoteSettings.long("price_bomb", 120).toInt()
    val rotatePrice get() = RemoteSettings.long("price_rotate", 80).toInt()
    val shufflePrice get() = RemoteSettings.long("price_shuffle", 100).toInt()
    val undoPrice get() = RemoteSettings.long("price_undo", 90).toInt()
    val hintPrice get() = RemoteSettings.long("price_hint", 40).toInt()
    val revivePrice get() = RemoteSettings.long("price_revive", 250).toInt()
    val rewardedCoins get() = RemoteSettings.long("reward_ad_coins", 60).toInt()

    /** 7-day login calendar; day 7 is the jackpot. */
    val loginRewards get() = listOf(30, 40, 50, 70, 90, 120, 250).mapIndexed { i, d ->
        RemoteSettings.long("login_day_${i + 1}", d.toLong()).toInt()
    }

    /** Coins earned at the end of a game. */
    fun coinsForGame(mode: GameMode, score: Int, newBest: Boolean, stars: Int = 0): Int {
        val base = when (mode) {
            GameMode.ADVENTURE -> stars * 15
            GameMode.DAILY -> 20 + score / 120
            else -> score / 150
        }
        val bonus = if (newBest) 25 else 0
        return (base + bonus).coerceIn(0, RemoteSettings.long("max_game_coins", 400).toInt())
    }

    fun achievementCoins() = RemoteSettings.long("achievement_coins", 50).toInt()

    fun today(): String = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
    private fun yesterday(): String = LocalDate.now().minusDays(1).format(DateTimeFormatter.BASIC_ISO_DATE)

    /** Returns (dayIndex 0..6, coins) if a login reward is due today, else null. */
    fun pendingLoginReward(p: Prefs): Pair<Int, Int>? {
        if (p.lastLoginDay == today()) return null
        val streak = if (p.lastLoginDay == yesterday()) p.loginStreak + 1 else 1
        val day = (streak - 1) % 7
        return day to loginRewards[day]
    }

    fun claimLoginReward(p: Prefs, doubled: Boolean): Int {
        val (day, coins) = pendingLoginReward(p) ?: return 0
        val streak = if (p.lastLoginDay == yesterday()) p.loginStreak + 1 else 1
        p.loginStreak = streak
        p.lastLoginDay = today()
        val amount = if (doubled) coins * 2 else coins
        p.coins += amount
        if (day == 6) p.stockBomb += 1
        return amount
    }
}
