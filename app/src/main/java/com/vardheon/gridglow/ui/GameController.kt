package com.vardheon.gridglow.ui

import com.vardheon.gridglow.GridGlowApp
import com.vardheon.gridglow.audio.Sfx
import com.vardheon.gridglow.data.Achievements
import com.vardheon.gridglow.data.Economy
import com.vardheon.gridglow.data.MissionType
import com.vardheon.gridglow.data.Missions
import com.vardheon.gridglow.data.PlayerLevel
import com.vardheon.gridglow.game.GameEngine
import com.vardheon.gridglow.game.GameMode
import com.vardheon.gridglow.game.PlaceResult
import com.vardheon.gridglow.game.PowerUp
import com.vardheon.gridglow.online.Analytics
import com.vardheon.gridglow.online.PlayGamesBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

data class GameResult(
    val mode: GameMode,
    val level: Int,
    val score: Int,
    val best: Int,
    val newBest: Boolean,
    val coins: Int,
    val stars: Int,
    val won: Boolean,
    val timeUp: Boolean,
    val xp: Long = 0,
    val levelsGained: List<Int> = emptyList(),
    val gems: Int = 0,
    /** Points short of the best score when the player lost narrowly (0 if not close). */
    val nearMiss: Int = 0,
    val winStreak: Int = 0,
)

/**
 * Game-session rules that sit around the pure engine: power-up inventory,
 * achievements, stats, coins, leaderboards and saved games.
 */
class GameController(private val scope: CoroutineScope, val onAchievement: (String) -> Unit) {
    private val app = GridGlowApp.instance
    private val prefs = app.prefs
    var streakBonus = false
        private set
    private var gemsThisGame = 0

    private fun collectGems(n: Int) {
        if (n <= 0) return
        gemsThisGame += n
        prefs.gemsTotal += n; prefs.gemChest += n
        Missions.report(prefs, MissionType.GEMS, n)
        app.sound.play(Sfx.GEM)
    }

    fun newEngine(mode: GameMode, level: Int, resume: Boolean): GameEngine {
        val saved = prefs.savedGame()
        val engine = if (resume && saved != null) runCatching { GameEngine.restore(saved) }.getOrNull()
            ?: GameEngine(mode) else when (mode) {
            GameMode.DAILY -> GameEngine(mode, GameEngine.dailySeed())
            GameMode.ADVENTURE -> GameEngine(mode, level = level.coerceAtLeast(1), ease = (prefs.levelFails(level) / 2).coerceAtMost(3))
            else -> GameEngine(mode)
        }
        // Power-up inventory is persistent across games.
        engine.powers[PowerUp.BOMB] = prefs.stockBomb
        engine.powers[PowerUp.ROTATE] = prefs.stockRotate
        engine.powers[PowerUp.SHUFFLE] = prefs.stockShuffle
        engine.powers[PowerUp.UNDO] = prefs.stockUndo
        // Win-streak perk: 3+ adventure wins in a row start with a bonus bomb.
        if (engine.mode == GameMode.ADVENTURE && prefs.winStreak >= 3 && !resume) { streakBonus = true; engine.grant(PowerUp.BOMB) }
        Analytics.log("game_start", "mode" to engine.mode.id, "level" to engine.level)
        return engine
    }

    fun syncPowers(e: GameEngine) {
        prefs.stockBomb = e.powers[PowerUp.BOMB] ?: 0
        prefs.stockRotate = e.powers[PowerUp.ROTATE] ?: 0
        prefs.stockShuffle = e.powers[PowerUp.SHUFFLE] ?: 0
        prefs.stockUndo = e.powers[PowerUp.UNDO] ?: 0
    }

    fun powerUsed() = Missions.report(prefs, MissionType.POWERS, 1)

    fun buyPower(e: GameEngine, p: PowerUp): Boolean {
        val price = priceOf(p)
        if (prefs.coins < price) return false
        prefs.coins -= price
        e.grant(p)
        syncPowers(e)
        app.sound.play(Sfx.COIN)
        Analytics.log("spend_coins", "item" to p.name, "amount" to price)
        return true
    }

    fun priceOf(p: PowerUp) = when (p) {
        PowerUp.BOMB -> Economy.bombPrice; PowerUp.ROTATE -> Economy.rotatePrice
        PowerUp.SHUFFLE -> Economy.shufflePrice; PowerUp.UNDO -> Economy.undoPrice
    }

    fun onPlaced(e: GameEngine, r: PlaceResult, pan: Float = 0f) {
        val s = app.sound; val h = app.haptics
        Missions.report(prefs, MissionType.PIECES, 1)
        collectGems(r.gems.size)
        if (r.feverStarted) { s.play(Sfx.FEVER); app.haptics.heavy(); s.setFever(true) }
        if (!e.inFever) s.setFever(false)
        if (r.lines > 0) {
            Missions.report(prefs, MissionType.CLEAR_LINES, r.lines)
            Missions.report(prefs, MissionType.COMBO, r.combo, max = true)
            if (r.lines >= 3) Missions.report(prefs, MissionType.MULTI, 1)
            s.playClear(r.combo, r.lines, pan)
            h.clear(r.lines)
            prefs.totalLines += r.lines
            unlockIf(true, "first_clear")
            unlockIf(r.combo >= 3, "combo3"); unlockIf(r.combo >= 6, "combo6"); unlockIf(r.combo >= 10, "combo10")
            unlockIf(r.lines >= 3, "multi3"); unlockIf(r.lines >= 4, "multi4")
            if (r.allClear) { prefs.allClears += 1; unlockIf(true, "allclear") }
            if (r.combo > prefs.bestCombo) prefs.bestCombo = r.combo
        } else {
            s.play(Sfx.PLACE, 0.9f, 0.92f + (r.placed.size % 4) * 0.04f, pan)
            h.place()
        }
        unlockIf(e.score >= 1000, "score1k"); unlockIf(e.score >= 5000, "score5k")
        unlockIf(e.score >= 15000, "score15k"); unlockIf(e.score >= 40000, "score40k")
        unlockIf(e.mode == GameMode.BLITZ && e.score >= 3000, "blitz3k")
        unlockIf(prefs.totalLines >= 500, "lines500")
        syncPowers(e)
        saveProgress(e)
    }

    fun onBomb(e: GameEngine) {
        prefs.bombsUsed += 1
        collectGems(e.lastBombGems.size)
        powerUsed()
        unlockIf(prefs.bombsUsed >= 10, "bomber")
        app.sound.play(Sfx.BOMB); app.haptics.heavy()
        syncPowers(e)
        saveProgress(e)
    }

    private fun unlockIf(cond: Boolean, id: String) {
        if (!cond || prefs.isUnlocked(id)) return
        prefs.unlock(id)
        prefs.coins += Economy.achievementCoins()
        PlayGamesBridge.unlock(id)
        Analytics.log("unlock_achievement", "achievement_id" to id)
        app.sound.play(Sfx.ACHIEVE)
        onAchievement(Achievements.byId(id).title)
    }

    /** Classic and Blitz games survive app restarts. */
    fun saveProgress(e: GameEngine) {
        if (e.mode == GameMode.CLASSIC || e.mode == GameMode.BLITZ) prefs.saveGame(e.save())
    }

    fun finish(e: GameEngine, timeUp: Boolean): GameResult {
        prefs.saveGame(null)
        syncPowers(e)
        val won = e.mode != GameMode.ADVENTURE || e.isLevelWon()
        val stars = if (e.mode == GameMode.ADVENTURE) e.stars() else 0
        var best: Int
        var newBest = false
        when (e.mode) {
            GameMode.ADVENTURE -> {
                prefs.setLevelStars(e.level, stars)
                best = e.score
                if (won) { prefs.setLevelFails(e.level, 0); prefs.winStreak += 1 }
                else { prefs.setLevelFails(e.level, prefs.levelFails(e.level) + 1); prefs.winStreak = 0 }
            }
            GameMode.DAILY -> {
                val key = GameMode.todayKey()
                if (prefs.dailyKey != key) {
                    // Daily streak: consecutive days played.
                    val yesterday = java.time.LocalDate.now().minusDays(1).format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
                    prefs.dailyStreak = if (prefs.dailyKey == yesterday) prefs.dailyStreak + 1 else 1
                    prefs.dailyKey = key; prefs.dailyBest = 0
                }
                newBest = e.score > prefs.dailyBest
                if (newBest) prefs.dailyBest = e.score
                best = prefs.dailyBest
                unlockIf(true, "daily"); unlockIf(prefs.dailyStreak >= 7, "streak7")
            }
            else -> {
                best = prefs.best(e.mode)
                newBest = e.score > best && e.score > 0
                if (newBest) { prefs.setBest(e.mode, e.score); best = e.score }
            }
        }
        if (e.mode == GameMode.BLITZ) {
            val wk = GameMode.weekKey()
            if (prefs.weeklyKey != wk) { prefs.weeklyKey = wk; prefs.weeklyBest = 0 }
            if (e.score > prefs.weeklyBest) prefs.weeklyBest = e.score
        }
        prefs.gamesPlayed += 1
        prefs.totalScore += e.score
        unlockIf(prefs.gamesPlayed >= 25, "games25")

        val coins = if (won) Economy.coinsForGame(e.mode, e.score, newBest, stars) else Economy.coinsForGame(e.mode, e.score / 2, false)
        prefs.coins += coins
        if (newBest || (won && e.mode == GameMode.ADVENTURE)) app.sound.play(Sfx.NEW_BEST) else app.sound.play(Sfx.GAME_OVER)

        Missions.report(prefs, MissionType.GAMES, 1)
        Missions.report(prefs, MissionType.SCORE, e.score, max = true)
        if (e.mode == GameMode.BLITZ) Missions.report(prefs, MissionType.BLITZ, e.score, max = true)
        val xp = (e.score / 10L + e.lines * 2L + (if (won) 20 else 5)).coerceAtLeast(5)
        val gained = PlayerLevel.addXp(prefs, xp)
        if (gained.isNotEmpty()) app.sound.play(Sfx.LEVEL_UP)
        Analytics.log("game_end", "mode" to e.mode.id, "score" to e.score, "lines" to e.lines, "level" to e.level, "won" to won.toString())
        // Leaderboards
        scope.launch {
            val online = app.online
            when (e.mode) {
                GameMode.CLASSIC -> { online.submitScore("classic", prefs.best(GameMode.CLASSIC)); PlayGamesBridge.submit("classic", e.score.toLong()) }
                GameMode.BLITZ -> {
                    online.submitScore("blitz", prefs.best(GameMode.BLITZ)); online.submitScore(online.weeklyBoard(), prefs.weeklyBest)
                    PlayGamesBridge.submit("blitz", e.score.toLong())
                }
                GameMode.DAILY -> online.submitScore(online.dailyBoard(), prefs.dailyBest)
                GameMode.ADVENTURE -> { online.submitScore("stars", prefs.totalStars()); PlayGamesBridge.submit("adventure_stars", prefs.totalStars().toLong()) }
            }
            online.syncCloud()
        }
        app.sound.setFever(false)
        val near = if (!newBest && e.mode != GameMode.ADVENTURE && best > 0 && e.score >= best * 0.8f) best - e.score else 0
        return GameResult(e.mode, e.level, e.score, best, newBest, coins, stars, won, timeUp, xp, gained, gemsThisGame, near, prefs.winStreak)
    }
}
