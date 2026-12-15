package com.vardheon.gridglow.game

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.random.Random

enum class GameMode(val id: String, val title: String, val subtitle: String) {
    CLASSIC("classic", "Classic", "Endless. Clear lines, chain combos."),
    BLITZ("blitz", "Blitz", "120 seconds. Clears add time."),
    DAILY("daily", "Daily Challenge", "Same pieces for everyone today."),
    ADVENTURE("adventure", "Adventure", "Beat each level's target score.");

    companion object {
        fun from(id: String) = entries.firstOrNull { it.id == id } ?: CLASSIC
        fun todayKey(): String = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
        fun weekKey(): String {
            val d = LocalDate.now()
            val wf = java.time.temporal.WeekFields.ISO
            return "%dW%02d".format(d.get(wf.weekBasedYear()), d.get(wf.weekOfWeekBasedYear()))
        }
    }
}

enum class PowerUp { BOMB, ROTATE, SHUFFLE }

/** Result of a successful placement, used by the renderer for effects. */
data class PlaceResult(
    val placed: List<Cell>,
    val clearedRows: List<Int>,
    val clearedCols: List<Int>,
    /** Absolute cleared cells with the colour they had (for particles). */
    val clearedCells: List<Pair<Cell, Int>>,
    val points: Int,
    val combo: Int,
    val allClear: Boolean,
    val trayRefilled: Boolean,
) {
    val lines get() = clearedRows.size + clearedCols.size
}

/**
 * Pure game rules, no Android dependencies so it is unit-testable.
 * Board is [SIZE]x[SIZE]; each cell holds 0 (empty) or colour+1.
 */
class GameEngine(
    val mode: GameMode,
    seed: Long = Random.nextLong(),
    /** Adventure level number (1-based); 0 for other modes. */
    val level: Int = 0,
) {
    companion object {
        const val SIZE = 8
        const val TRAY = 3
        const val BLITZ_SECONDS = 120f
        const val COMBO_GRACE = 3 // placements allowed without a clear before combo resets

        fun dailySeed(): Long = GameMode.todayKey().toLong() * 7919L + 17L

        fun restore(json: String): GameEngine {
            val o = JSONObject(json)
            val e = GameEngine(GameMode.from(o.getString("mode")), o.getLong("seed"), o.optInt("level", 0))
            val b = o.getJSONArray("board")
            for (i in 0 until SIZE * SIZE) e.board[i] = b.getInt(i)
            val t = o.getJSONArray("tray")
            for (i in 0 until TRAY) e.tray[i] = t.optString(i, "").takeIf { it.isNotEmpty() }?.let(Piece::decode)
            e.score = o.getInt("score")
            e.combo = o.getInt("combo")
            e.movesSinceClear = o.getInt("msc")
            e.lines = o.getInt("lines")
            e.moves = o.getInt("moves")
            e.maxCombo = o.optInt("maxCombo", e.combo)
            e.timeLeft = o.optDouble("time", BLITZ_SECONDS.toDouble()).toFloat()
            e.revived = o.optBoolean("revived")
            e.moveLimit = o.optInt("moveLimit", e.moveLimit)
            e.powers[PowerUp.BOMB] = o.optInt("pBomb", 1)
            e.powers[PowerUp.ROTATE] = o.optInt("pRot", 1)
            e.powers[PowerUp.SHUFFLE] = o.optInt("pShuf", 1)
            return e
        }
    }

    private var seedValue = seed
    private var rng = Random(seed)

    val board = IntArray(SIZE * SIZE)
    val tray = arrayOfNulls<Piece>(TRAY)

    var score = 0; private set
    var combo = 0; private set
    var maxCombo = 0; private set
    var movesSinceClear = 0; private set
    var lines = 0; private set
    var moves = 0; private set
    var timeLeft = BLITZ_SECONDS
    var revived = false; private set
    val powers = mutableMapOf(PowerUp.BOMB to 1, PowerUp.ROTATE to 1, PowerUp.SHUFFLE to 1)

    /** Adventure goal; 0 when not in adventure. */
    val targetScore: Int = if (level > 0) Levels.target(level) else 0
    var moveLimit: Int = if (level > 0) Levels.moves(level) else 0
        private set

    init {
        if (level > 0) Levels.prefill(level, board)
        refillTray()
    }

    fun movesLeft() = if (moveLimit > 0) (moveLimit - moves).coerceAtLeast(0) else Int.MAX_VALUE
    fun isLevelWon() = level > 0 && score >= targetScore
    fun isOutOfMoves() = level > 0 && moves >= moveLimit && score < targetScore
    fun stars(): Int = if (!isLevelWon()) 0 else when {
        moves <= moveLimit * 0.55f -> 3
        moves <= moveLimit * 0.8f -> 2
        else -> 1
    }

    fun cell(r: Int, c: Int) = board[r * SIZE + c]
    fun filledCount() = board.count { it != 0 }

    fun canPlace(p: Piece, r: Int, c: Int): Boolean {
        for (cell in p.cells) {
            val rr = r + cell.r; val cc = c + cell.c
            if (rr !in 0 until SIZE || cc !in 0 until SIZE) return false
            if (board[rr * SIZE + cc] != 0) return false
        }
        return true
    }

    fun fitsAnywhere(p: Piece): Boolean {
        for (r in 0..SIZE - p.rows) for (c in 0..SIZE - p.cols) if (canPlace(p, r, c)) return true
        return false
    }

    fun hasAnyMove(): Boolean = tray.any { it != null && fitsAnywhere(it) }

    /** Rows/cols that would be completed if [p] were placed at r,c (for glow preview). */
    fun previewClears(p: Piece, r: Int, c: Int): Pair<List<Int>, List<Int>> {
        val tmp = board.copyOf()
        p.cells.forEach { tmp[(r + it.r) * SIZE + (c + it.c)] = 1 }
        val rows = (0 until SIZE).filter { row -> (0 until SIZE).all { tmp[row * SIZE + it] != 0 } }
        val cols = (0 until SIZE).filter { col -> (0 until SIZE).all { tmp[it * SIZE + col] != 0 } }
        return rows to cols
    }

    fun place(trayIndex: Int, r: Int, c: Int): PlaceResult? {
        val p = tray[trayIndex] ?: return null
        if (!canPlace(p, r, c)) return null
        val placed = p.cells.map { Cell(r + it.r, c + it.c) }
        placed.forEach { board[it.r * SIZE + it.c] = p.color + 1 }
        tray[trayIndex] = null
        moves++

        val rows = (0 until SIZE).filter { row -> (0 until SIZE).all { board[row * SIZE + it] != 0 } }
        val cols = (0 until SIZE).filter { col -> (0 until SIZE).all { board[it * SIZE + col] != 0 } }
        val clearedSet = LinkedHashMap<Int, Int>()
        rows.forEach { row -> for (cc in 0 until SIZE) clearedSet[row * SIZE + cc] = board[row * SIZE + cc] - 1 }
        cols.forEach { col -> for (rr in 0 until SIZE) clearedSet[rr * SIZE + col] = board[rr * SIZE + col] - 1 }
        clearedSet.keys.forEach { board[it] = 0 }

        val nLines = rows.size + cols.size
        var points = p.size
        if (nLines > 0) {
            combo++
            movesSinceClear = 0
            // Multi-line bonus grows quadratically; combo multiplies.
            val base = 10 * clearedSet.size + 20 * nLines * (nLines - 1)
            points += base * (1 + combo / 2) + (combo - 1) * 10
            lines += nLines
            if (mode == GameMode.BLITZ) timeLeft = (timeLeft + 2f * nLines + combo).coerceAtMost(180f)
            // Reward big plays with power-ups.
            if (nLines >= 3) powers.merge(PowerUp.BOMB, 1, Int::plus)
            if (combo > 0 && combo % 5 == 0) powers.merge(PowerUp.ROTATE, 1, Int::plus)
        } else {
            movesSinceClear++
            if (movesSinceClear >= COMBO_GRACE) combo = 0
        }
        maxCombo = maxOf(maxCombo, combo)
        val allClear = nLines > 0 && board.all { it == 0 }
        if (allClear) { points += 300; powers.merge(PowerUp.SHUFFLE, 1, Int::plus) }
        score += points

        var refilled = false
        if (tray.all { it == null }) { refillTray(); refilled = true }

        return PlaceResult(
            placed, rows, cols,
            clearedSet.map { (idx, col) -> Cell(idx / SIZE, idx % SIZE) to col },
            points, combo, allClear, refilled,
        )
    }

    /** Clears a 3x3 area around r,c. Returns cleared cells with colours. */
    fun useBomb(r: Int, c: Int): List<Pair<Cell, Int>>? {
        if ((powers[PowerUp.BOMB] ?: 0) <= 0) return null
        val out = mutableListOf<Pair<Cell, Int>>()
        for (rr in r - 1..r + 1) for (cc in c - 1..c + 1) {
            if (rr in 0 until SIZE && cc in 0 until SIZE && board[rr * SIZE + cc] != 0) {
                out += Cell(rr, cc) to board[rr * SIZE + cc] - 1
                board[rr * SIZE + cc] = 0
            }
        }
        powers.merge(PowerUp.BOMB, -1, Int::plus)
        score += out.size * 2
        return out
    }

    fun rotate(trayIndex: Int): Boolean {
        val p = tray[trayIndex] ?: return false
        if ((powers[PowerUp.ROTATE] ?: 0) <= 0) return false
        tray[trayIndex] = p.rotated()
        powers.merge(PowerUp.ROTATE, -1, Int::plus)
        return true
    }

    fun shuffle(): Boolean {
        if ((powers[PowerUp.SHUFFLE] ?: 0) <= 0) return false
        powers.merge(PowerUp.SHUFFLE, -1, Int::plus)
        refillTray(mercy = true)
        return true
    }

    fun grant(p: PowerUp, n: Int = 1) { powers.merge(p, n, Int::plus) }

    /** Second chance: clears the most crowded 4x4 region and deals easy pieces. */
    fun revive() {
        revived = true
        var best = 0; var br = 0; var bc = 0
        for (r in 0..SIZE - 4) for (c in 0..SIZE - 4) {
            var n = 0
            for (rr in r until r + 4) for (cc in c until c + 4) if (board[rr * SIZE + cc] != 0) n++
            if (n > best) { best = n; br = r; bc = c }
        }
        for (rr in br until br + 4) for (cc in bc until bc + 4) board[rr * SIZE + cc] = 0
        if (mode == GameMode.BLITZ) timeLeft = maxOf(timeLeft, 30f)
        if (level > 0) moveLimit = maxOf(moveLimit, moves) + 6
        refillTray(mercy = true)
    }

    fun isTimeUp() = mode == GameMode.BLITZ && timeLeft <= 0f

    /**
     * Deals three pieces. Difficulty rises with score, but the generator
     * guarantees at least one piece fits when any candidate could fit.
     */
    fun refillTray(mercy: Boolean = false) {
        val density = filledCount() / (SIZE * SIZE).toFloat()
        val maxTier = when {
            mercy -> 1
            score < 300 -> 1
            score < 1500 -> 2
            else -> 3
        }
        val pool = Shapes.defs.filter { it.tier <= maxTier }
        val usedColors = mutableSetOf<Int>()
        for (i in 0 until TRAY) {
            var attempt = 0
            var piece: Piece
            do {
                val def = weightedPick(pool, density, mercy)
                var color = rng.nextInt(7)
                if (color in usedColors && attempt < 4) color = (color + 1 + rng.nextInt(6)) % 7
                piece = Shapes.build(def.id, color, rng.nextInt(4))
                attempt++
                // First slot must fit if at all possible; others try a few times.
                val mustFit = i == 0 || mercy || density > 0.55f
            } while (mustFit && !fitsAnywhere(piece) && attempt < 30)
            usedColors += piece.color
            tray[i] = piece
        }
    }

    private fun weightedPick(pool: List<Shapes.Def>, density: Float, mercy: Boolean): Shapes.Def {
        // Crowded boards favour small pieces; empty boards favour big ones.
        val weights = pool.map { d ->
            val small = d.tier == 0
            var w = d.weight.toFloat()
            if (mercy || density > 0.5f) w *= if (small) 2.5f else 0.6f
            if (density < 0.2f && d.tier >= 2) w *= 1.4f
            w
        }
        var x = rng.nextFloat() * weights.sum()
        for (i in pool.indices) { x -= weights[i]; if (x <= 0f) return pool[i] }
        return pool.last()
    }

    fun save(): String {
        seedValue = rng.nextLong()
        rng = Random(seedValue)
        return JSONObject().apply {
            put("mode", mode.id); put("seed", seedValue); put("level", level)
            put("board", JSONArray(board.toList()))
            put("tray", JSONArray(tray.map { it?.encode() ?: "" }))
            put("score", score); put("combo", combo); put("msc", movesSinceClear)
            put("lines", lines); put("moves", moves); put("maxCombo", maxCombo)
            put("time", timeLeft.toDouble()); put("revived", revived); put("moveLimit", moveLimit)
            put("pBomb", powers[PowerUp.BOMB]); put("pRot", powers[PowerUp.ROTATE]); put("pShuf", powers[PowerUp.SHUFFLE])
        }.toString()
    }
}

/** Procedural adventure levels: rising targets, tighter move budgets, pre-filled obstacles. */
object Levels {
    const val COUNT = 100

    fun target(n: Int): Int = 250 + n * 120 + (n / 10) * 400
    fun moves(n: Int): Int = (28 + n / 4).coerceAtMost(55)

    fun prefill(n: Int, board: IntArray) {
        val size = GameEngine.SIZE
        val rnd = Random(n * 104729L + 7L)
        val cells = ((n / 3) + 4).coerceAtMost(22)
        val symmetric = n % 2 == 0
        var placed = 0
        var guard = 0
        while (placed < cells && guard++ < 500) {
            val r = rnd.nextInt(size); val c = rnd.nextInt(size)
            val color = rnd.nextInt(7) + 1
            val targets = if (symmetric) listOf(r to c, r to size - 1 - c) else listOf(r to c)
            for ((rr, cc) in targets) {
                if (board[rr * size + cc] != 0) continue
                board[rr * size + cc] = color
                // Never start with a full line.
                val rowFull = (0 until size).all { board[rr * size + it] != 0 }
                val colFull = (0 until size).all { board[it * size + cc] != 0 }
                if (rowFull || colFull) board[rr * size + cc] = 0 else placed++
            }
        }
    }
}
