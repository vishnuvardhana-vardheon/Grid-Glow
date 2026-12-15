package com.vardheon.gridglow.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineTest {

    private fun line(n: Int, color: Int = 0) = Piece(99, (0 until n).map { Cell(0, it) }, color)

    @Test fun placingFullRowClearsIt() {
        val e = GameEngine(GameMode.CLASSIC, 1L)
        e.tray[0] = line(5); e.tray[1] = line(3); e.tray[2] = line(1)
        assertNotNull(e.place(0, 0, 0))
        val res = e.place(1, 0, 5)!!
        assertEquals(listOf(0), res.clearedRows)
        assertEquals(8, res.clearedCells.size)
        assertTrue(res.allClear)
        assertEquals(0, e.filledCount())
        assertTrue(e.score > 300)
    }

    @Test fun cannotOverlapOrLeaveBoard() {
        val e = GameEngine(GameMode.CLASSIC, 2L)
        e.tray[0] = line(5)
        assertFalse(e.canPlace(line(5), 0, 4))
        e.place(0, 0, 0)
        assertFalse(e.canPlace(line(2), 0, 3))
        assertTrue(e.canPlace(line(2), 0, 5))
    }

    @Test fun rotationKeepsCellCount() {
        val p = Shapes.build(8, 0, 0)
        val r = p.rotated()
        assertEquals(p.size, r.size)
        assertEquals(p.rows, r.cols)
        assertEquals(p, r.rotated().rotated().rotated())
    }

    @Test fun saveRestoreRoundTrip() {
        val e = GameEngine(GameMode.BLITZ, 3L)
        e.tray[0] = line(4, 2)
        e.place(0, 3, 2)
        val copy = GameEngine.restore(e.save())
        assertEquals(e.score, copy.score)
        assertEquals(e.board.toList(), copy.board.toList())
        assertEquals(e.tray.map { it?.encode() }, copy.tray.map { it?.encode() })
        assertEquals(GameMode.BLITZ, copy.mode)
    }

    @Test fun firstTrayPieceAlwaysFitsOnEmptyishBoard() {
        repeat(50) { seed ->
            val e = GameEngine(GameMode.CLASSIC, seed.toLong())
            assertTrue(e.hasAnyMove())
        }
    }

    @Test fun bombClearsArea() {
        val e = GameEngine(GameMode.CLASSIC, 4L)
        e.tray[0] = Shapes.build(6, 1, 0) // 3x3
        e.place(0, 2, 2)
        val cleared = e.useBomb(3, 3)!!
        assertEquals(9, cleared.size)
        assertEquals(0, e.filledCount())
    }
}
