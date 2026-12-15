package com.vardheon.gridglow.game

/** A cell offset inside a piece: row, column. */
data class Cell(val r: Int, val c: Int)

/**
 * A placeable piece. Cells are normalised so the minimum row/column is 0.
 * [color] is an index into the active theme's block palette (0..6).
 */
data class Piece(val shapeId: Int, val cells: List<Cell>, val color: Int, val gem: Cell? = null) {
    val rows: Int = cells.maxOf { it.r } + 1
    val cols: Int = cells.maxOf { it.c } + 1
    val size: Int get() = cells.size

    /** Rotated 90 degrees clockwise, re-normalised. */
    fun rotated(): Piece {
        val rc = cells.map { Cell(it.c, rows - 1 - it.r) }
        val mr = rc.minOf { it.r }; val mc = rc.minOf { it.c }
        val g = gem?.let { Cell(it.c - mr, rows - 1 - it.r - mc) }
        return copy(cells = normalise(rc), gem = g)
    }

    fun withGem(index: Int): Piece = copy(gem = cells[index.mod(cells.size)])

    fun encode(): String = "$shapeId:$color:" + cells.joinToString(";") { "${it.r},${it.c}" } + (gem?.let { ":${it.r},${it.c}" } ?: "")

    companion object {
        fun decode(s: String): Piece {
            val parts = s.split(":")
            val cells = parts[2].split(";").map { p ->
                val (r, c) = p.split(",").map(String::toInt); Cell(r, c)
            }
            val gem = parts.getOrNull(3)?.split(",")?.map(String::toInt)?.let { Cell(it[0], it[1]) }
            return Piece(parts[0].toInt(), cells, parts[1].toInt(), gem)
        }
    }
}

internal fun normalise(cells: List<Cell>): List<Cell> {
    val mr = cells.minOf { it.r }
    val mc = cells.minOf { it.c }
    return cells.map { Cell(it.r - mr, it.c - mc) }.sortedWith(compareBy({ it.r }, { it.c }))
}

/** Shape catalogue with spawn weights and difficulty tier (0 easy .. 3 hard). */
object Shapes {
    data class Def(val id: Int, val pattern: List<String>, val weight: Int, val tier: Int, val rotatable: Boolean = true)

    private fun cellsOf(p: List<String>): List<Cell> =
        p.flatMapIndexed { r, line -> line.mapIndexedNotNull { c, ch -> if (ch == '#') Cell(r, c) else null } }

    val defs: List<Def> = listOf(
        Def(0, listOf("#"), 6, 0, false),
        Def(1, listOf("##"), 8, 0),
        Def(2, listOf("###"), 8, 0),
        Def(3, listOf("####"), 6, 1),
        Def(4, listOf("#####"), 4, 2),
        Def(5, listOf("##", "##"), 8, 1, false),
        Def(6, listOf("###", "###", "###"), 3, 3, false),
        Def(7, listOf("##", "#."), 8, 0),          // small corner
        Def(8, listOf("#..", "#..", "###"), 4, 2),  // big L
        Def(9, listOf("#.", "#.", "##"), 6, 1),     // L
        Def(10, listOf(".#", ".#", "##"), 6, 1),    // J
        Def(11, listOf("###", ".#."), 6, 1),        // T
        Def(12, listOf(".##", "##."), 5, 2),        // S
        Def(13, listOf("##.", ".##"), 5, 2),        // Z
        Def(14, listOf("###", "###"), 4, 2),        // 2x3 slab
        Def(15, listOf("#.", ".#"), 3, 1),          // diagonal pair
        Def(16, listOf("#..", ".#.", "..#"), 2, 3), // diagonal triple
        Def(17, listOf("#.#", "###"), 3, 2),        // U
        Def(18, listOf(".#.", "###", ".#."), 2, 3), // plus
    )

    private val byId = defs.associateBy { it.id }

    fun build(id: Int, color: Int, rotations: Int): Piece {
        var p = Piece(id, normalise(cellsOf(byId.getValue(id).pattern)), color)
        if (byId.getValue(id).rotatable) repeat(rotations % 4) { p = p.rotated() }
        return p
    }
}
