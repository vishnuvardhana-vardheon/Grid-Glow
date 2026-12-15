package com.vardheon.gridglow.online

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.games.PlayGames
import com.google.android.gms.games.PlayGamesSdk
import com.vardheon.gridglow.BuildConfig

/**
 * Google Play Games Services v2: automatic sign-in, achievements and leaderboards.
 *
 * Enabled when PLAY_GAMES_APP_ID is set at build time. Achievement/leaderboard IDs
 * are looked up by resource name, so dropping the "games-ids.xml" exported from
 * Play Console into res/values just works. Expected names:
 *   achievement_<grid glow id>   e.g. achievement_first_clear, achievement_combo3
 *   leaderboard_classic, leaderboard_blitz, leaderboard_adventure_stars
 */
object PlayGamesBridge {
    val enabled get() = BuildConfig.PLAY_GAMES_ENABLED
    private var activity: Activity? = null
    var signedIn = false
        private set

    fun init(context: Context) {
        if (enabled) runCatching { PlayGamesSdk.initialize(context) }.onFailure { Log.w("GridGlow", "PGS init", it) }
    }

    fun attach(a: Activity) {
        activity = a
        if (!enabled) return
        PlayGames.getGamesSignInClient(a).isAuthenticated.addOnCompleteListener { t ->
            signedIn = t.isSuccessful && t.result.isAuthenticated
        }
    }

    fun detach(a: Activity) { if (activity === a) activity = null }

    fun signIn() {
        val a = activity ?: return
        if (!enabled) return
        PlayGames.getGamesSignInClient(a).signIn().addOnCompleteListener { t ->
            signedIn = t.isSuccessful && t.result.isAuthenticated
        }
    }

    private fun res(name: String): String? {
        val a = activity ?: return null
        val id = a.resources.getIdentifier(name, "string", a.packageName)
        return if (id != 0) a.getString(id) else null
    }

    fun unlock(achievementId: String) {
        val a = activity ?: return
        if (!enabled || !signedIn) return
        res("achievement_$achievementId")?.let { PlayGames.getAchievementsClient(a).unlock(it) }
    }

    fun submit(board: String, score: Long) {
        val a = activity ?: return
        if (!enabled || !signedIn) return
        res("leaderboard_$board")?.let { PlayGames.getLeaderboardsClient(a).submitScore(it, score) }
    }

    fun showAchievements() {
        val a = activity ?: return
        if (!enabled) return
        PlayGames.getAchievementsClient(a).achievementsIntent.addOnSuccessListener { a.startActivityForResult(it, 9001) }
    }
}
