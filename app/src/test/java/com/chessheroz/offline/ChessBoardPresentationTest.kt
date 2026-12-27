package com.chessheroz.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessBoardPresentationTest {
    @Test fun selectionPulseIsBoundedAndSettlesAfterItsIntro() {
        for (time in 0L..900L step 30L) {
            val scale = ChessBoardPresentation.markerScale(time, 0L)
            assertTrue(scale in 0.94f..1.0001f)
        }
        assertEquals(1f, ChessBoardPresentation.markerScale(901L, 0L), 0f)
    }

    @Test fun selectionAnimationStopsAfterNineHundredMilliseconds() {
        assertTrue(ChessBoardPresentation.selectionAnimating(899L, 0L))
        assertFalse(ChessBoardPresentation.selectionAnimating(900L, 0L))
        assertFalse(ChessBoardPresentation.selectionAnimating(10L, 20L))
    }

    @Test fun enPassantDestinationIsRecognizedAsACaptureTarget() {
        val board = CharArray(64) { ' ' }.also { it[28] = 'P' }
        assertTrue(ChessBoardPresentation.isEnPassantCaptureTarget(board, 19, Move(28, 19), 19))
        assertFalse(ChessBoardPresentation.isEnPassantCaptureTarget(board, 19, Move(28, 20), 20))
        assertFalse(ChessBoardPresentation.isEnPassantCaptureTarget(board, 20, Move(28, 19), 19))
        board[28] = 'N'
        assertFalse(ChessBoardPresentation.isEnPassantCaptureTarget(board, 19, Move(28, 19), 19))
    }

    @Test fun lastMoveArrowFadesWithoutBecomingNegative() {
        assertEquals(0.34f, ChessBoardPresentation.lastMoveArrowAlpha(0L), 0.0001f)
        assertTrue(ChessBoardPresentation.lastMoveArrowAlpha(4_000L) in 0f..0.34f)
        assertEquals(0f, ChessBoardPresentation.lastMoveArrowAlpha(8_001L), 0f)
        assertEquals(0f, ChessBoardPresentation.lastMoveArrowAlpha(-1L), 0f)
    }
}
