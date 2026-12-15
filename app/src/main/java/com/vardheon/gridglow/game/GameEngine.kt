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

enum class PowerUp { BOMB, ROTATE, SHUFFLE, UNDO }

/** A suggested move from the hint solver. */
data class Hint(val trayIndex: Int, val r: Int, val c: Int)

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
    /** Gems collected by this placement (board cells they sat on). */
    val gems: List<Cell> = emptyList(),
    val feverStarted: Boolean = false,
    val fever: Boolean = false,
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
    /** Adaptive difficulty: 0..3, raised after repeated failures on a level. */
    val ease: Int = 0,
) {
    companion object {
        const val SIZE = 8
        const val TRAY = 3
        const val BLITZ_SECONDS = 120f
        const val COMBO_GRACE = 3
        const val FEVER_COMBO = 5
        const val FEVER_MOVES = 5
        private val DIRS = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1) // placements allowed without a clear before combo resets

        fun dailySeed(): Long = GameMode.todayKey().toLong() * 7919L + 17L

        fun restore(json: String): GameEngine {
            val o = JSONObject(json)
            val e = GameEngine(GameMode.from(o.getString("mode")), o.getLong("seed"), o.optInt("level", 0), o.optInt("ease", 0))
            val b = o.getJSONArray("board")
            for (i in 0 until SIZE * SIZE) e.board[i] = b.getInt(i)
            val g = o.optJSONArray("gems")
            for (i in 0 until SIZE * SIZE) e.gems[i] = g != null && g.optBoolean(i)
            e.gemsCollected = o.optInt("gemsCollected")
            e.feverMoves = o.optInt("fever")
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
            e.powers[PowerUp.UNDO] = o.optInt("pUndo", 1)
            return e
        }
    }

    private var seedValue = seed
    private var rng = Random(seed)

    val board = IntArray(SIZE * SIZE)
    /** Gem layer: a gem sits on top of a filled cell and is collected when that cell clears. */
    val gems = BooleanArray(SIZE * SIZE)
    val tray = arrayOfNulls<Piece>(TRAY)
    var gemsCollected = 0; private set
    /** Fever: after a ×5 combo, the next placements score double. */
    var feverMoves = 0; private set
    val inFever get() = feverMoves > 0

    var score = 0; private set
    var combo = 0; private set
    var maxCombo = 0; private set
    var movesSinceClear = 0; private set
    var lines = 0; private set
    var moves = 0; private set
    var timeLeft = BLITZ_SECONDS
    var revived = false; private set
    val powers = mutableMapOf(PowerUp.BOMB to 1, PowerUp.ROTATE to 1, PowerUp.SHUFFLE to 1, PowerUp.UNDO to 1)

    // One-step undo snapshot, taken before every placement.
    private class Snapshot(val board: IntArray, val tray: Array<Piece?>, val score: Int, val combo: Int, val msc: Int,
                           val lines: Int, val moves: Int, val maxCombo: Int, val timeLeft: Float, val powers: Map<PowerUp, Int>,
                           val gems: BooleanArray, val gemsCollected: Int, val fever: Int)
    private var snapshot: Snapshot? = null
    val canUndo get() = snapshot != null && (powers[PowerUp.UNDO] ?: 0) > 0

    fun undo(): Boolean {
        val s = snapshot ?: return false
        if ((powers[PowerUp.UNDO] ?: 0) <= 0) return false
        s.board.copyInto(board)
        s.gems.copyInto(gems)
        gemsCollected = s.gemsCollected; feverMoves = s.fever
        for (i in 0 until TRAY) tray[i] = s.tray[i]
        score = s.score; combo = s.combo; movesSinceClear = s.msc; lines = s.lines; moves = s.moves; maxCombo = s.maxCombo
        val undoLeft = (powers[PowerUp.UNDO] ?: 1) - 1
        powers.putAll(s.powers); powers[PowerUp.UNDO] = undoLeft
        snapshot = null
        return true
    }

    /**
     * Greedy solver used for hints: prefers moves that clear lines, hug edges and
     * existing blocks, and avoid leaving isolated single holes.
     */
    fun bestMove(): Hint? {
        var best: Hint? = null
        var bestScore = Float.NEGATIVE_INFINITY
        for (i in 0 until TRAY) {
            val p = tray[i] ?: continue
            for (r in 0..SIZE - p.rows) for (c in 0..SIZE - p.cols) {
                if (!canPlace(p, r, c)) continue
                val tmp = board.copyOf()
                p.cells.forEach { tmp[(r + it.r) * SIZE + (c + it.c)] = 9 }
                var lines = 0
                val full = BooleanArray(SIZE * SIZE)
                for (row in 0 until SIZE) if ((0 until SIZE).all { tmp[row * SIZE + it] != 0 }) { lines++; for (x in 0 until SIZE) full[row * SIZE + x] = true }
                for (col in 0 until SIZE) if ((0 until SIZE).all { tmp[it * SIZE + col] != 0 }) { lines++; for (y in 0 until SIZE) full[y * SIZE + col] = true }
                for (k in tmp.indices) if (full[k]) tmp[k] = 0
                var contact = 0
                p.cells.forEach { cl ->
                    val rr = r + cl.r; val cc = c + cl.c
                    for ((dr, dc) in DIRS) {
                        val nr = rr + dr; val nc = cc + dc
                        if (nr !in 0 until SIZE || nc !in 0 until SIZE || board[nr * SIZE + nc] != 0) contact++
                    }
                }
                var holes = 0
                for (k in tmp.indices) if (tmp[k] == 0) {
                    val rr = k / SIZE; val cc = k % SIZE
                    if (DIRS.all { (dr, dc) -> val nr = rr + dr; val nc = cc + dc; nr !in 0 until SIZE || nc !in 0 until SIZE || tmp[nr * SIZE + nc] != 0 }) holes++
                }
                val score = lines * 120f + lines * lines * 40f + contact * 3f - holes * 25f + p.size * 2f
                if (score > bestScore) { bestScore = score; best = Hint(i, r, c) }
            }
        }
        return best
    }

    /** Adventure goal; 0 when not in adventure. */
    val goal: LevelGoal = if (level > 0) Levels.goal(level) else LevelGoal.SCORE
    val targetScore: Int = if (level > 0) (Levels.target(level) * (1f - 0.12f * ease)).toInt() else 0
    val gemTarget: Int = if (level > 0 && goal == LevelGoal.GEMS) (Levels.gemTarget(level) - ease).coerceAtLeast(2) else 0
    var moveLimit: Int = if (level > 0) Levels.moves(level) + ease * 3 else 0
        private set

    init {
        if (level > 0) Levels.prefill(level, board, gems, if (goal == LevelGoal.GEMS) gemTarget + 2 else 0)
        refillTray()
    }

    fun goalProgress(): Float = when {
        level == 0 -> 0f
        goal == LevelGoal.GEMS -> gemsCollected / gemTarget.toFloat()
        else -> score / targetScore.toFloat()
    }.coerceIn(0f, 1f)

    fun movesLeft() = if (moveLimit > 0) (moveLimit - moves).coerceAtLeast(0) else Int.MAX_VALUE
    fun isLevelWon() = level > 0 && (if (goal == LevelGoal.GEMS) gemsCollected >= gemTarget else score >= targetScore)
    fun isOutOfMoves() = level > 0 && moves >= moveLimit && !isLevelWon()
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
        snapshot = Snapshot(board.copyOf(), tray.copyOf(), score, combo, movesSinceClear, lines, moves, maxCombo, timeLeft, powers.toMap(),
            gems.copyOf(), gemsCollected, feverMoves)
        val placed = p.cells.map { Cell(r + it.r, c + it.c) }
        placed.forEach { board[it.r * SIZE + it.c] = p.color + 1 }
        p.gem?.let { gems[(r + it.r) * SIZE + (c + it.c)] = true }
        tray[trayIndex] = null
        val feverActive = feverMoves > 0
        moves++

        val rows = (0 until SIZE).filter { row -> (0 until SIZE).all { board[row * SIZE + it] != 0 } }
        val cols = (0 until SIZE).filter { col -> (0 until SIZE).all { board[it * SIZE + col] != 0 } }
        val clearedSet = LinkedHashMap<Int, Int>()
        rows.forEach { row -> for (cc in 0 until SIZE) clearedSet[row * SIZE + cc] = board[row * SIZE + cc] - 1 }
        cols.forEach { col -> for (rr in 0 until SIZE) clearedSet[rr * SIZE + col] = board[rr * SIZE + col] - 1 }
        val gemHits = clearedSet.keys.filter { gems[it] }.map { Cell(it / SIZE, it % SIZE) }
        clearedSet.keys.forEach { board[it] = 0; gems[it] = false }
        gemsCollected += gemHits.size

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
        points += gemHits.size * 25
        if (feverActive) { points *= 2; feverMoves-- }
        var feverStarted = false
        if (!feverActive && combo >= FEVER_COMBO && nLines > 0) { feverMoves = FEVER_MOVES; feverStarted = true }
        score += points

        var refilled = false
        if (tray.all { it == null }) { refillTray(); refilled = true }

        return PlaceResult(
            placed, rows, cols,
            clearedSet.map { (idx, col) -> Cell(idx / SIZE, idx % SIZE) to col },
            points, combo, allClear, refilled, gemHits, feverStarted, feverActive,
        )
    }

    /** Clears a 3x3 area around r,c. Returns cleared cells with colours. */
    /** Gems collected by the most recent bomb. */
    val lastBombGems = mutableListOf<Cell>()

    fun useBomb(r: Int, c: Int): List<Pair<Cell, Int>>? {
        snapshot = null
        lastBombGems.clear()
        if ((powers[PowerUp.BOMB] ?: 0) <= 0) return null
        val out = mutableListOf<Pair<Cell, Int>>()
        for (rr in r - 1..r + 1) for (cc in c - 1..c + 1) {
            if (rr in 0 until SIZE && cc in 0 until SIZE && board[rr * SIZE + cc] != 0) {
                out += Cell(rr, cc) to board[rr * SIZE + cc] - 1
                if (gems[rr * SIZE + cc]) { gemsCollected++; lastBombGems += Cell(rr, cc) }
                board[rr * SIZE + cc] = 0
                gems[rr * SIZE + cc] = false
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
        snapshot = null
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
            val gemChance = when {
                mode == GameMode.ADVENTURE && goal == LevelGoal.GEMS -> 0.22f
                mode == GameMode.ADVENTURE -> 0.06f
                else -> 0.08f
            }
            if (rng.nextFloat() < gemChance) piece = piece.withGem(rng.nextInt(piece.size))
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
            put("mode", mode.id); put("seed", seedValue); put("level", level); put("ease", ease)
            put("gems", JSONArray(gems.toList())); put("gemsCollected", gemsCollected); put("fever", feverMoves)
            put("board", JSONArray(board.toList()))
            put("tray", JSONArray(tray.map { it?.encode() ?: "" }))
            put("score", score); put("combo", combo); put("msc", movesSinceClear)
            put("lines", lines); put("moves", moves); put("maxCombo", maxCombo)
            put("time", timeLeft.toDouble()); put("revived", revived); put("moveLimit", moveLimit)
            put("pBomb", powers[PowerUp.BOMB]); put("pRot", powers[PowerUp.ROTATE]); put("pShuf", powers[PowerUp.SHUFFLE]); put("pUndo", powers[PowerUp.UNDO])
        }.toString()
    }
}

/** Procedural adventure levels: rising targets, tighter move budgets, pre-filled obstacles. */
enum class LevelGoal { SCORE, GEMS }

object Levels {
    const val COUNT = 100

    /** Every third level asks for gems instead of points. */
    fun goal(n: Int) = if (n % 3 == 2) LevelGoal.GEMS else LevelGoal.SCORE
    fun gemTarget(n: Int) = 3 + n / 12

    /** "Roller coaster": every 5th level is a spike, the one after is a breather. */
    fun isHard(n: Int) = n % 5 == 0
    fun target(n: Int): Int {
        val base = 250 + n * 120 + (n / 10) * 400
        return when { n % 5 == 0 -> (base * 1.25f).toInt(); n % 5 == 1 && n > 1 -> (base * 0.85f).toInt(); else -> base }
    }
    fun moves(n: Int): Int = (28 + n / 4).coerceAtMost(55) + if (goal(n) == LevelGoal.GEMS) 4 else 0

    fun prefill(n: Int, board: IntArray, gems: BooleanArray = BooleanArray(board.size), gemCount: Int = 0) {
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
        // Gem-goal levels: put gems on some obstacles (plus fresh ones from the tray).
        val filled = board.indices.filter { board[it] != 0 }.shuffled(rnd)
        filled.take(minOf(gemCount, filled.size)).forEach { gems[it] = true }
    }
}
