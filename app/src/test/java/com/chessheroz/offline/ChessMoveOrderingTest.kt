package com.chessheroz.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessMoveOrderingTest {
    @Test fun safeHighValueCaptureOutranksLowValueCapture() {
        val queen = ChessMoveOrdering.capturePriority('q', 'r', false)
        val pawn = ChessMoveOrdering.capturePriority('p', 'r', false)
        assertTrue(queen > pawn)
    }

    @Test fun defendedCaptureIsDiscountedByAttackerRisk() {
        val safe = ChessMoveOrdering.capturePriority('q', 'p', false)
        val defended = ChessMoveOrdering.capturePriority('q', 'p', true)
        assertTrue(safe > defended)
    }

    @Test fun defendedQueenCaptureFallsBelowSafeRookCapture() {
        val risky = ChessMoveOrdering.capturePriority('p', 'q', true)
        val safe = ChessMoveOrdering.capturePriority('r', 'n', false)
        assertTrue(safe > risky)
    }

    @Test fun quietAndInvalidCapturesHaveNoCapturePriority() {
        assertEquals(0, ChessMoveOrdering.capturePriority(' ', 'q', true))
        assertEquals(0, ChessMoveOrdering.capturePriority('q', ' ', false))
    }
}
