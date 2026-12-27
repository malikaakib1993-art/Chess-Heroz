package com.chessheroz.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ChessPositionKeysTest {
    private val board = " ".repeat(64)

    @Test fun repetitionKeyIgnoresMoveCounters() {
        val first = ChessPositionKeys.repetition(board, true, 15, -1)
        val sameBoardLater = ChessPositionKeys.repetition(board, true, 15, -1)
        assertEquals(first, sameBoardLater)
    }

    @Test fun repetitionKeyIncludesSideRightsAndEnPassant() {
        val base = ChessPositionKeys.repetition(board, true, 15, -1)
        assertNotEquals(base, ChessPositionKeys.repetition(board, false, 15, -1))
        assertNotEquals(base, ChessPositionKeys.repetition(board, true, 7, -1))
        assertNotEquals(base, ChessPositionKeys.repetition(board, true, 15, 20))
    }

    @Test fun enPassantTargetOnlyChangesIdentityWhenLegalCaptureExists() {
        assertEquals(-1, ChessPositionKeys.effectiveEnPassantSquare(20, false))
        assertEquals(20, ChessPositionKeys.effectiveEnPassantSquare(20, true))
        assertEquals(-1, ChessPositionKeys.effectiveEnPassantSquare(-1, true))
    }

    @Test fun searchKeyIncludesHalfMoveClock() {
        val beforeDrawClaim = ChessPositionKeys.search(board, true, 15, -1, 99)
        val claimable = ChessPositionKeys.search(board, true, 15, -1, 100)
        assertNotEquals(beforeDrawClaim, claimable)
        assertEquals(
            ChessPositionKeys.repetition(board, true, 15, -1),
            ChessPositionKeys.repetition(board, true, 15, -1)
        )
    }
}
