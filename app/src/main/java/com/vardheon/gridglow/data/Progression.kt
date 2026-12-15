package com.vardheon.gridglow.data

import androidx.annotation.StringRes
import com.vardheon.gridglow.R
import com.vardheon.gridglow.online.Analytics
import com.vardheon.gridglow.online.RemoteSettings
import kotlin.math.pow
import kotlin.random.Random

/** Player XP and level. XP is earned from score; each level pays coins. */
object PlayerLevel {
    fun xpFor(level: Int): Long = (120.0 * (level - 1).toDouble().pow(1.55)).toLong()

    fun level(xp: Long): Int { var l = 1; while (xpFor(l + 1) <= xp) l++; return l }

    /** 0..1 progress inside the current level. */
    fun progress(xp: Long): Float {
        val l = level(xp); val a = xpFor(l); val b = xpFor(l + 1)
        return ((xp - a).toFloat() / (b - a)).coerceIn(0f, 1f)
    }

    fun reward(level: Int) = 40 + level * 10

    /** Adds XP and returns the levels gained (with coins already granted). */
    fun addXp(p: Prefs, amount: Long): List<Int> {
        val before = level(p.xp)
        p.xp += amount
        val after = level(p.xp)
        val gained = (before + 1..after).toList()
        gained.forEach { lv ->
            p.coins += reward(lv)
            if (lv % 5 == 0) { p.stockBomb += 1; p.stockUndo += 1 }
            Analytics.log("level_up", "level" to lv)
        }
        return gained
    }
}

enum class MissionType(@StringRes val text: Int, val targets: IntArray) {
    CLEAR_LINES(R.string.mission_lines, intArrayOf(15, 30, 60)),
    COMBO(R.string.mission_combo, intArrayOf(3, 5, 8)),
    SCORE(R.string.mission_score, intArrayOf(1500, 4000, 9000)),
    GAMES(R.string.mission_games, intArrayOf(2, 4, 6)),
    PIECES(R.string.mission_pieces, intArrayOf(40, 90, 160)),
    POWERS(R.string.mission_powers, intArrayOf(1, 2, 4)),
    MULTI(R.string.mission_multi, intArrayOf(1, 3, 5)),
    BLITZ(R.string.mission_blitz, intArrayOf(1500, 3000, 5000)),
    GEMS(R.string.mission_gems, intArrayOf(3, 6, 10)),
}

data class Mission(val slot: Int, val type: MissionType, val target: Int, val reward: Int, val progress: Int, val claimed: Boolean) {
    val done get() = progress >= target
}

/** Three fresh missions every day (easy, medium, hard) plus a bonus chest for finishing all. */
object Missions {
    private fun day() = Economy.today()

    private fun ensureToday(p: Prefs) {
        if (p.str("m_day") == day()) return
        p.setStr("m_day", day())
        val rnd = Random(day().toLong() * 31 + 7)
        val types = MissionType.entries.shuffled(rnd).take(3)
        types.forEachIndexed { i, t ->
            p.setStr("m_type_$i", t.name)
            p.setInt("m_prog_$i", 0)
            p.setInt("m_claim_$i", 0)
        }
        p.setInt("m_chest", 0)
    }

    fun today(p: Prefs): List<Mission> {
        ensureToday(p)
        return (0 until 3).map { i ->
            val t = runCatching { MissionType.valueOf(p.str("m_type_$i")) }.getOrDefault(MissionType.CLEAR_LINES)
            val reward = RemoteSettings.long("mission_reward_$i", (40 + i * 40).toLong()).toInt()
            Mission(i, t, t.targets[i], reward, p.int("m_prog_$i"), p.int("m_claim_$i") == 1)
        }
    }

    /** Report progress. For "best in one game" types pass the game value with [max] = true. */
    fun report(p: Prefs, type: MissionType, value: Int, max: Boolean = false) {
        ensureToday(p)
        for (i in 0 until 3) {
            if (p.str("m_type_$i") != type.name) continue
            val cur = p.int("m_prog_$i")
            p.setInt("m_prog_$i", if (max) maxOf(cur, value) else cur + value)
        }
    }

    fun claim(p: Prefs, slot: Int): Int {
        val m = today(p)[slot]
        if (!m.done || m.claimed) return 0
        p.setInt("m_claim_$slot", 1)
        p.coins += m.reward
        Analytics.log("mission_claim", "type" to m.type.name)
        return m.reward
    }

    fun chestReady(p: Prefs) = today(p).all { it.claimed } && p.int("m_chest") == 0
    fun claimChest(p: Prefs): Int {
        if (!chestReady(p)) return 0
        p.setInt("m_chest", 1)
        val coins = RemoteSettings.long("mission_chest", 150).toInt()
        p.coins += coins; p.stockBomb += 1; p.stockUndo += 1
        return coins
    }

    fun unclaimedCount(p: Prefs) = today(p).count { it.done && !it.claimed } + if (chestReady(p)) 1 else 0
}

/** Lucky wheel segments. weight = relative chance. */
enum class WheelPrize(val label: String, val coins: Int, val weight: Int, val color: Long) {
    C30("30", 30, 24, 0xFF2BD9FE),
    BOMB("💣", 0, 10, 0xFFFF6B3D),
    C60("60", 60, 18, 0xFFFF4FD8),
    UNDO("↶", 0, 12, 0xFF7CFF6B),
    C100("100", 100, 12, 0xFFFFC93C),
    ROTATE("🔄", 0, 12, 0xFF9B6BFF),
    C200("200", 200, 6, 0xFF3DFFC5),
    JACKPOT("500", 500, 2, 0xFFFFE680),
}

object LuckyWheel {
    fun freeSpinReady(p: Prefs) = p.str("wheel_day") != Economy.today()
    fun adSpinsLeft(p: Prefs): Int = if (p.str("wheel_ad_day") != Economy.today()) 3 else (3 - p.int("wheel_ad_used")).coerceAtLeast(0)

    fun useFree(p: Prefs) = p.setStr("wheel_day", Economy.today())
    fun useAd(p: Prefs) {
        if (p.str("wheel_ad_day") != Economy.today()) { p.setStr("wheel_ad_day", Economy.today()); p.setInt("wheel_ad_used", 0) }
        p.setInt("wheel_ad_used", p.int("wheel_ad_used") + 1)
    }

    fun roll(): Int {
        val prizes = WheelPrize.entries
        var x = Random.nextInt(prizes.sumOf { it.weight })
        for ((i, pr) in prizes.withIndex()) { x -= pr.weight; if (x < 0) return i }
        return 0
    }

    fun grant(p: Prefs, prize: WheelPrize) {
        p.coins += prize.coins
        when (prize) {
            WheelPrize.BOMB -> p.stockBomb += 1
            WheelPrize.UNDO -> p.stockUndo += 1
            WheelPrize.ROTATE -> p.stockRotate += 1
            else -> {}
        }
        Analytics.log("wheel_prize", "prize" to prize.name)
    }
}

/** Gem chest: every collected gem fills it; when full it opens for a random treasure. */
object GemChest {
    const val SIZE = 15

    data class Treasure(val coins: Int, val bombs: Int, val undos: Int, val rotates: Int)

    fun ready(p: Prefs) = p.gemChest >= SIZE
    fun progress(p: Prefs) = (p.gemChest / SIZE.toFloat()).coerceIn(0f, 1f)

    fun open(p: Prefs): Treasure? {
        if (!ready(p)) return null
        p.gemChest -= SIZE
        val rnd = Random
        // Variable reward: usually good, occasionally great.
        val roll = rnd.nextInt(100)
        val t = when {
            roll < 8 -> Treasure(600, 2, 2, 1)
            roll < 35 -> Treasure(250, 1, 1, 0)
            else -> Treasure(120 + rnd.nextInt(80), if (rnd.nextBoolean()) 1 else 0, if (rnd.nextBoolean()) 1 else 0, 0)
        }
        p.coins += t.coins; p.stockBomb += t.bombs; p.stockUndo += t.undos; p.stockRotate += t.rotates
        Analytics.log("gem_chest", "coins" to t.coins)
        return t
    }
}
