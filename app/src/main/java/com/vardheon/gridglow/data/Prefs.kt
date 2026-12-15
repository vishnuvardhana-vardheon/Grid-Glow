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

    fun highestBest(): Int = GameMode.entries.maxOf { best(it) }
}
