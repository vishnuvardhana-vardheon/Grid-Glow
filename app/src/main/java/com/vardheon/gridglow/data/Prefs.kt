package com.vardheon.gridglow.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.vardheon.gridglow.game.GameMode

/** Local persistence: settings, stats, best scores, achievements, saved game. */
class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("gridglow", Context.MODE_PRIVATE)

    var sound: Boolean
        get() = sp.getBoolean("sound", true); set(v) = sp.edit { putBoolean("sound", v) }
    var music: Boolean
        get() = sp.getBoolean("music", true); set(v) = sp.edit { putBoolean("music", v) }
    var haptics: Boolean
        get() = sp.getBoolean("haptics", true); set(v) = sp.edit { putBoolean("haptics", v) }
    var tilt3d: Boolean
        get() = sp.getBoolean("tilt3d", true); set(v) = sp.edit { putBoolean("tilt3d", v) }
    var themeId: String
        get() = sp.getString("theme", "neon")!!; set(v) = sp.edit { putString("theme", v) }
    var tutorialSeen: Boolean
        get() = sp.getBoolean("tutorial", false); set(v) = sp.edit { putBoolean("tutorial", v) }
    var playerName: String
        get() = sp.getString("name", "")!!; set(v) = sp.edit { putString("name", v) }

    fun best(mode: GameMode): Int = sp.getInt("best_${mode.id}", 0)
    fun setBest(mode: GameMode, v: Int) = sp.edit { putInt("best_${mode.id}", v) }

    var dailyKey: String
        get() = sp.getString("daily_key", "")!!; set(v) = sp.edit { putString("daily_key", v) }
    var dailyBest: Int
        get() = sp.getInt("daily_best", 0); set(v) = sp.edit { putInt("daily_best", v) }
    var dailyStreak: Int
        get() = sp.getInt("daily_streak", 0); set(v) = sp.edit { putInt("daily_streak", v) }

    // Stats
    var gamesPlayed: Int
        get() = sp.getInt("games", 0); set(v) = sp.edit { putInt("games", v) }
    var totalLines: Int
        get() = sp.getInt("lines", 0); set(v) = sp.edit { putInt("lines", v) }
    var totalScore: Long
        get() = sp.getLong("total", 0L); set(v) = sp.edit { putLong("total", v) }
    var bestCombo: Int
        get() = sp.getInt("best_combo", 0); set(v) = sp.edit { putInt("best_combo", v) }
    var allClears: Int
        get() = sp.getInt("all_clears", 0); set(v) = sp.edit { putInt("all_clears", v) }
    var bombsUsed: Int
        get() = sp.getInt("bombs", 0); set(v) = sp.edit { putInt("bombs", v) }
    var reviewAsked: Boolean
        get() = sp.getBoolean("review_asked", false); set(v) = sp.edit { putBoolean("review_asked", v) }

    fun isUnlocked(id: String) = sp.getBoolean("ach_$id", false)
    fun unlock(id: String) = sp.edit { putBoolean("ach_$id", true) }

    fun savedGame(): String? = sp.getString("saved_game", null)
    fun saveGame(json: String?) = sp.edit { if (json == null) remove("saved_game") else putString("saved_game", json) }

    // Economy
    var coins: Int
        get() = sp.getInt("coins", 150); set(v) = sp.edit { putInt("coins", v.coerceAtLeast(0)) }
    var adsRemoved: Boolean
        get() = sp.getBoolean("ads_removed", false); set(v) = sp.edit { putBoolean("ads_removed", v) }
    fun ownsTheme(id: String) = id == "neon" || sp.getBoolean("theme_$id", false)
    fun grantTheme(id: String) = sp.edit { putBoolean("theme_$id", true) }
    fun ownedThemes(): Set<String> = sp.all.keys.filter { it.startsWith("theme_") && sp.getBoolean(it, false) }.map { it.removePrefix("theme_") }.toSet() + "neon"
    var stockBomb: Int
        get() = sp.getInt("stock_bomb", 2); set(v) = sp.edit { putInt("stock_bomb", v.coerceAtLeast(0)) }
    var stockRotate: Int
        get() = sp.getInt("stock_rotate", 2); set(v) = sp.edit { putInt("stock_rotate", v.coerceAtLeast(0)) }
    var stockShuffle: Int
        get() = sp.getInt("stock_shuffle", 2); set(v) = sp.edit { putInt("stock_shuffle", v.coerceAtLeast(0)) }

    // Daily login rewards
    var lastLoginDay: String
        get() = sp.getString("login_day", "")!!; set(v) = sp.edit { putString("login_day", v) }
    var loginStreak: Int
        get() = sp.getInt("login_streak", 0); set(v) = sp.edit { putInt("login_streak", v) }
    var lastFreeSpinDay: String
        get() = sp.getString("spin_day", "")!!; set(v) = sp.edit { putString("spin_day", v) }

    // Adventure
    fun levelStars(n: Int) = sp.getInt("lvl_$n", 0)
    fun setLevelStars(n: Int, s: Int) { if (s > levelStars(n)) sp.edit { putInt("lvl_$n", s) } }
    fun unlockedLevel(): Int { var n = 1; while (levelStars(n) > 0) n++; return n }
    fun totalStars(): Int = (1..200).sumOf { levelStars(it) }

    // Weekly event
    var weeklyKey: String
        get() = sp.getString("weekly_key", "")!!; set(v) = sp.edit { putString("weekly_key", v) }
    var weeklyBest: Int
        get() = sp.getInt("weekly_best", 0); set(v) = sp.edit { putInt("weekly_best", v) }

    var gamesSinceInterstitial: Int
        get() = sp.getInt("since_ad", 0); set(v) = sp.edit { putInt("since_ad", v) }
    var lastInterstitialAt: Long
        get() = sp.getLong("last_ad_at", 0L); set(v) = sp.edit { putLong("last_ad_at", v) }
    var notificationsAsked: Boolean
        get() = sp.getBoolean("notif_asked", false); set(v) = sp.edit { putBoolean("notif_asked", v) }
    var reminders: Boolean
        get() = sp.getBoolean("reminders", true); set(v) = sp.edit { putBoolean("reminders", v) }
    var language: String
        get() = sp.getString("lang", "")!!; set(v) = sp.edit { putString("lang", v) }

    var stockUndo: Int
        get() = sp.getInt("stock_undo", 3); set(v) = sp.edit { putInt("stock_undo", v.coerceAtLeast(0)) }
    var guestChosen: Boolean
        get() = sp.getBoolean("guest", false); set(v) = sp.edit { putBoolean("guest", v) }
    var xp: Long
        get() = sp.getLong("xp", 0L); set(v) = sp.edit { putLong("xp", v) }

    // Generic access for small feature modules (missions, wheel).
    fun int(key: String, def: Int = 0) = sp.getInt(key, def)
    fun setInt(key: String, v: Int) = sp.edit { putInt(key, v) }
    fun str(key: String, def: String = "") = sp.getString(key, def) ?: def
    fun setStr(key: String, v: String) = sp.edit { putString(key, v) }

    // v3: gems, chest, styles, adventure streak and adaptive difficulty
    var gemsTotal: Int
        get() = sp.getInt("gems_total", 0); set(v) = sp.edit { putInt("gems_total", v) }
    var gemChest: Int
        get() = sp.getInt("gem_chest", 0); set(v) = sp.edit { putInt("gem_chest", v) }
    var blockStyle: String
        get() = sp.getString("block_style", "gloss")!!; set(v) = sp.edit { putString("block_style", v) }
    fun ownsStyle(id: String) = id == "gloss" || sp.getBoolean("style_$id", false)
    fun grantStyle(id: String) = sp.edit { putBoolean("style_$id", true) }
    fun levelFails(n: Int) = sp.getInt("fails_$n", 0)
    fun setLevelFails(n: Int, v: Int) = sp.edit { putInt("fails_$n", v) }
    var winStreak: Int
        get() = sp.getInt("win_streak", 0); set(v) = sp.edit { putInt("win_streak", v) }

    fun highestBest(): Int = GameMode.entries.maxOf { best(it) }
}
