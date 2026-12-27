package com.chessheroz.offline

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessMoveRulesTest {
    private fun board(vararg pieces: Pair<Int, Char>): CharArray =
        CharArray(64) { ' ' }.also { squares -> pieces.forEach { (square, piece) -> squares[square] = piece } }

    @Test fun whiteAndBlackPromotionSquaresOfferFourChoices() {
        val expected = charArrayOf('Q', 'R', 'B', 'N')
        for (square in (0..7) + (56..63)) {
            assertArrayEquals(expected, ChessMoveRules.promotionChoices(square))
        }
        assertEquals(0, ChessMoveRules.promotionChoices(8).size)
        assertEquals(0, ChessMoveRules.promotionChoices(55).size)
        assertEquals(0, ChessMoveRules.promotionChoices(64).size)
    }

    @Test fun enPassantReturnsCapturedPawnSquareForBothSides() {
        assertEquals(27, ChessMoveRules.enPassantCaptureSquare(19, true, 19))
        assertEquals(36, ChessMoveRules.enPassantCaptureSquare(44, false, 44))
        assertNull(ChessMoveRules.enPassantCaptureSquare(20, true, 19))
        assertNull(ChessMoveRules.enPassantCaptureSquare(-1, true, -1))
    }

    @Test fun movingKingRevokesBothCastlingRightsForThatSide() {
        assertEquals(12, ChessMoveRules.updateCastlingRights(15, 'K', 60, 52))
        assertEquals(3, ChessMoveRules.updateCastlingRights(15, 'k', 4, 12))
    }

    @Test fun movingOrCapturingCornerRookRevokesOnlyItsRight() {
        assertEquals(14, ChessMoveRules.updateCastlingRights(15, 'R', 63, 55))
        assertEquals(13, ChessMoveRules.updateCastlingRights(15, 'r', 7, 15))
        assertEquals(7, ChessMoveRules.updateCastlingRights(15, 'q', 10, 0))
        assertEquals(11, ChessMoveRules.updateCastlingRights(15, 'q', 56, 48))
    }

    @Test fun whiteKingSideCastlingRequiresRightRookAndEmptyPath() {
        val valid = board(60 to 'K', 63 to 'R')
        assertTrue(ChessMoveRules.canCastle(valid, true, true, 1) { false })

        val blocked = valid.copyOf().also { it[61] = 'B' }
        assertFalse(ChessMoveRules.canCastle(blocked, true, true, 1) { false })
        assertFalse(ChessMoveRules.canCastle(board(60 to 'K'), true, true, 1) { false })
        assertFalse(ChessMoveRules.canCastle(valid, true, true, 0) { false })
    }

    @Test fun castlingIsBlockedWhenKingStartsOrCrossesAttackedSquare() {
        val valid = board(60 to 'K', 63 to 'R')
        assertFalse(ChessMoveRules.canCastle(valid, true, true, 1) { it == 60 })
        assertFalse(ChessMoveRules.canCastle(valid, true, true, 1) { it == 61 })
        assertFalse(ChessMoveRules.canCastle(valid, true, true, 1) { it == 62 })
        assertTrue(ChessMoveRules.canCastle(valid, true, true, 1) { false })
    }

    @Test fun blackQueenSideCastlingUsesBlackRookAndPath() {
        val valid = board(4 to 'k', 0 to 'r')
        assertTrue(ChessMoveRules.canCastle(valid, false, false, 8) { false })
        assertFalse(ChessMoveRules.canCastle(valid, false, false, 8) { it == 3 })
        assertFalse(ChessMoveRules.canCastle(valid, true, false, 8) { false })
    }

    @Test fun castlingRightsAreSideSpecific() {
        val board = board(60 to 'K', 56 to 'R', 63 to 'R', 4 to 'k', 0 to 'r', 7 to 'r')
        assertTrue(ChessMoveRules.canCastle(board, true, true, 1) { false })
        assertTrue(ChessMoveRules.canCastle(board, true, false, 2) { false })
        assertTrue(ChessMoveRules.canCastle(board, false, true, 4) { false })
        assertTrue(ChessMoveRules.canCastle(board, false, false, 8) { false })
    }
    @Test fun undoAfterPlayerMoveRemovesOnePly() {
        assertEquals(1, ChessMoveRules.undoRemovalCount(listOf(true, false)))
    }

    @Test fun undoAfterAiReplyRemovesBothAiAndPlayerPlies() {
        assertEquals(2, ChessMoveRules.undoRemovalCount(listOf(true, false, true)))
    }

    @Test fun undoNeverRemovesInitialPosition() {
        assertEquals(0, ChessMoveRules.undoRemovalCount(listOf(true)))
        assertEquals(0, ChessMoveRules.undoRemovalCount(emptyList()))
    }

    @Test fun undoAfterSeveralTurnsReturnsToPreviousWhiteTurn() {
        assertEquals(2, ChessMoveRules.undoRemovalCount(listOf(true, false, true, false, true)))
        assertEquals(1, ChessMoveRules.undoRemovalCount(listOf(true, false, true, false)))
    }

}
