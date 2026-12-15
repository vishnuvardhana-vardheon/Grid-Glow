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

    @Test fun undoRestoresBoardAndScore() {
        val e = GameEngine(GameMode.CLASSIC, 5L)
        e.tray[0] = line(5); e.tray[1] = line(3)
        e.place(0, 0, 0)
        val before = e.score
        e.place(1, 0, 5) // clears a row
        assertTrue(e.canUndo)
        assertTrue(e.undo())
        assertEquals(before, e.score)
        assertEquals(5, e.filledCount())
        assertNotNull(e.tray[1])
        assertFalse(e.canUndo)
    }

    @Test fun hintPrefersLineClear() {
        val e = GameEngine(GameMode.CLASSIC, 6L)
        for (c in 0 until 7) e.board[3 * 8 + c] = 1
        e.tray[0] = line(1); e.tray[1] = Shapes.build(5, 0, 0); e.tray[2] = Shapes.build(6, 0, 0)
        val h = e.bestMove()!!
        assertEquals(0, h.trayIndex)
        assertEquals(3, h.r); assertEquals(7, h.c)
    }

    @Test fun gemIsCollectedWhenItsLineClears() {
        val e = GameEngine(GameMode.CLASSIC, 7L)
        e.tray[0] = line(5).withGem(2); e.tray[1] = line(3)
        e.place(0, 0, 0)
        assertTrue(e.gems[2])
        val res = e.place(1, 0, 5)!!
        assertEquals(1, res.gems.size)
        assertEquals(1, e.gemsCollected)
        assertFalse(e.gems[2])
    }

    @Test fun gemSurvivesRotation() {
        val p = Shapes.build(8, 0, 0).withGem(0)
        var q = p
        repeat(4) { q = q.rotated(); assertTrue(q.gem in q.cells) }
        assertEquals(p, q)
        assertEquals(p, Piece.decode(p.encode()))
    }

    @Test fun feverStartsAtComboFiveAndDoublesPoints() {
        val e = GameEngine(GameMode.CLASSIC, 8L)
        var started = false
        for (row in 0 until 5) {
            e.tray[0] = line(5); e.tray[1] = line(3); e.tray[2] = line(1)
            e.place(0, row, 0)
            val r = e.place(1, row, 5)!!
            if (r.feverStarted) started = true
        }
        assertTrue(started)
        assertTrue(e.inFever)
    }

    @Test fun gemLevelHasGemsOnBoard() {
        val n = (1..30).first { Levels.goal(it) == LevelGoal.GEMS }
        val e = GameEngine(GameMode.ADVENTURE, level = n)
        assertTrue(e.gems.count { it } >= e.gemTarget)
        assertTrue(e.gemTarget > 0)
    }

    @Test fun easeLowersTargetAndAddsMoves() {
        val hard = GameEngine(GameMode.ADVENTURE, level = 10)
        val easy = GameEngine(GameMode.ADVENTURE, level = 10, ease = 2)
        assertTrue(easy.targetScore < hard.targetScore)
        assertTrue(easy.moveLimit > hard.moveLimit)
    }
}
