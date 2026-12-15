package com.vardheon.gridglow.render

/** Visual themes. Colours are ARGB ints so the renderer needs no Compose types. */
data class GameTheme(
    val id: String,
    val name: String,
    /** Kept for reference; actual coin price comes from Economy.themePrice. */
    val unlockScore: Int,
    val bgTop: Int,
    val bgBottom: Int,
    val board: Int,
    val slot: Int,
    val accent: Int,
    val accent2: Int,
    val blocks: IntArray,
)

object Themes {
    val NEON = GameTheme(
        "neon", "Neon Night", 0,
        0xFF120A3A.toInt(), 0xFF05030F.toInt(), 0xFF1A1245.toInt(), 0xFF241A5C.toInt(),
        0xFF2BD9FE.toInt(), 0xFFFF4FD8.toInt(),
        intArrayOf(0xFF2BD9FE.toInt(), 0xFFFF4FD8.toInt(), 0xFFFFC93C.toInt(), 0xFF7CFF6B.toInt(),
            0xFFFF6B3D.toInt(), 0xFF9B6BFF.toInt(), 0xFF3DFFC5.toInt()),
    )
    val AURORA = GameTheme(
        "aurora", "Aurora", 2000,
        0xFF04263A.toInt(), 0xFF020B14.toInt(), 0xFF0A3048.toInt(), 0xFF0F3E5C.toInt(),
        0xFF5CFFB0.toInt(), 0xFF7AA8FF.toInt(),
        intArrayOf(0xFF5CFFB0.toInt(), 0xFF7AA8FF.toInt(), 0xFFB98CFF.toInt(), 0xFF46E0E8.toInt(),
            0xFFFFE07A.toInt(), 0xFFFF8FB1.toInt(), 0xFF9CFF5C.toInt()),
    )
    val SUNSET = GameTheme(
        "sunset", "Solar Flare", 5000,
        0xFF3A0B24.toInt(), 0xFF120310.toInt(), 0xFF4A1230.toInt(), 0xFF5E1A3E.toInt(),
        0xFFFF9F43.toInt(), 0xFFFF4D6D.toInt(),
        intArrayOf(0xFFFF9F43.toInt(), 0xFFFF4D6D.toInt(), 0xFFFFD86B.toInt(), 0xFFFF6FD8.toInt(),
            0xFFC86BFF.toInt(), 0xFF6BE3FF.toInt(), 0xFFFFF1A8.toInt()),
    )
    val FROST = GameTheme(
        "frost", "Glacier", 10000,
        0xFF1C2A44.toInt(), 0xFF0A101C.toInt(), 0xFF22345A.toInt(), 0xFF2B406B.toInt(),
        0xFFBFE8FF.toInt(), 0xFF8FB8FF.toInt(),
        intArrayOf(0xFFBFE8FF.toInt(), 0xFF8FB8FF.toInt(), 0xFFD9C8FF.toInt(), 0xFF8FFFF0.toInt(),
            0xFFFFFFFF.toInt(), 0xFFA8D0FF.toInt(), 0xFFC8FFE0.toInt()),
    )

    val CANDY = GameTheme(
        "candy", "Candy Pop", 1200,
        0xFF3B1450.toInt(), 0xFF1A0626.toInt(), 0xFF4A1C63.toInt(), 0xFF5C2678.toInt(),
        0xFFFF8AD8.toInt(), 0xFF8AF0FF.toInt(),
        intArrayOf(0xFFFF8AD8.toInt(), 0xFF8AF0FF.toInt(), 0xFFFFE38A.toInt(), 0xFFB18AFF.toInt(),
            0xFF8AFFB8.toInt(), 0xFFFFA58A.toInt(), 0xFFFFFFFF.toInt()),
    )
    val EMERALD = GameTheme(
        "emerald", "Emerald Vault", 1500,
        0xFF062A1E.toInt(), 0xFF02110B.toInt(), 0xFF0B3A2A.toInt(), 0xFF114A36.toInt(),
        0xFF3DFFA0.toInt(), 0xFFFFD45C.toInt(),
        intArrayOf(0xFF3DFFA0.toInt(), 0xFFFFD45C.toInt(), 0xFF5CE1FF.toInt(), 0xFFA6FF5C.toInt(),
            0xFFFF8F5C.toInt(), 0xFFD15CFF.toInt(), 0xFF5CFFE7.toInt()),
    )

    val all = listOf(NEON, AURORA, SUNSET, CANDY, EMERALD, FROST)
    fun byId(id: String) = all.firstOrNull { it.id == id } ?: NEON
}
