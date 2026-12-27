package com.chessheroz.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChessTacticsTest {
    /** Rows are listed from rank 8 to rank 1, with '.' for an empty square. */
    private fun play(rows: String, uci: String): String? {
        val position = Position(rows.replace("/", "").replace('.', ' ').toCharArray(), true, 0, -1, 0, 1)
        val move = ChessRules.legal(position).first { ChessRules.uci(it) == uci }
        return ChessTactics.name(move, ChessRules.apply(position, move))
    }

    @Test fun knightForkOfKingAndRook() =
        assertEquals("FORK", play("r...k.../......../......../...N..../......../......../......../....K...", "d5c7"))
    @Test fun forkIsNotAnnouncedWhenThePieceCanBeTaken() =
        assertNull(play("r..qk.../......../......../...N..../......../......../......../....K...", "d5c7"))
    @Test fun discoveredCheck() =
        assertEquals("DISCOVERED CHECK", play("....k.../......../......../......../....N.../......../......../....R.K.", "e4c3"))
    @Test fun doubleCheck() =
        assertEquals("DOUBLE CHECK", play("....k.../......../......../......../....N.../......../......../....R.K.", "e4f6"))
    @Test fun pinAgainstKing() =
        assertEquals("PIN", play("....k.../......../..n...../......../......../......../......../.....BK.", "f1b5"))
    @Test fun attackGeometryHandlesKnightsPawnsAndKings() {
        val board = CharArray(64) { ' ' }
        board[27] = 'N'
        assertEquals(true, ChessTactics.attacksFrom(board, 27, 10))
        assertEquals(true, ChessTactics.attacksFrom(board, 27, 12))
        assertEquals(false, ChessTactics.attacksFrom(board, 27, 11))
        board[27] = 'P'
        assertEquals(true, ChessTactics.attacksFrom(board, 27, 18))
        assertEquals(false, ChessTactics.attacksFrom(board, 27, 34))
        board[27] = 'k'
        assertEquals(true, ChessTactics.attacksFrom(board, 27, 18))
        assertEquals(false, ChessTactics.attacksFrom(board, 27, 9))
    }

    @Test fun slidingAttacksStopAtBlockingPieces() {
        val board = CharArray(64) { ' ' }
        board[56] = 'R'
        assertEquals(true, ChessTactics.attacksFrom(board, 56, 0))
        board[24] = 'P'
        assertEquals(false, ChessTactics.attacksFrom(board, 56, 0))
        assertEquals(false, ChessTactics.attacksFrom(board, 56, 16))
        assertEquals(true, ChessTactics.attacksFrom(board, 56, 32))
        assertEquals(false, ChessTactics.attacksFrom(board, 56, 49))
    }

    @Test fun attackGeometryRejectsInvalidIndicesAndMalformedBoards() {
        assertEquals(false, ChessTactics.attacksFrom(CharArray(63), 0, 1))
        assertEquals(false, ChessTactics.attacksFrom(CharArray(64), -1, 1))
        assertEquals(false, ChessTactics.attacksFrom(CharArray(64), 0, 64))
    }

    @Test fun capturedPiecePointsMatchDisplayedMaterialValue() {
        assertEquals(1, ChessTactics.points('P'))
        assertEquals(3, ChessTactics.points('n'))
        assertEquals(3, ChessTactics.points('B'))
        assertEquals(5, ChessTactics.points('r'))
        assertEquals(9, ChessTactics.points('Q'))
        assertEquals(0, ChessTactics.points('k'))
        assertEquals(0, ChessTactics.points(' '))
    }

    @Test fun positionWithoutEnemyKingDoesNotCrashTacticalAnnotation() {
        val after = Position(CharArray(64) { ' ' }.also { it[28] = 'N' }, true, 0, -1, 0, 1)
        assertNull(ChessTactics.name(Move(27, 28), after))
    }

    @Test fun quietMoveHasNoName() =
        assertNull(play("....k.../......../......../......../......../......../....P.../....K...", "e2e4"))
}
