package com.chessheroz.offline

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessDrawRulesTest {
    private fun board(vararg pieces: Pair<Int, Char>): CharArray =
        CharArray(64) { ' ' }.also { squares ->
            squares[4] = 'k'
            squares[60] = 'K'
            pieces.forEach { (square, piece) -> squares[square] = piece }
        }

    @Test fun kingsOnlyIsInsufficientMaterial() {
        assertTrue(ChessDrawRules.insufficientMaterial(board()))
    }

    @Test fun loneBishopOrKnightIsInsufficientMaterial() {
        assertTrue(ChessDrawRules.insufficientMaterial(board(18 to 'B')))
        assertTrue(ChessDrawRules.insufficientMaterial(board(18 to 'n')))
    }

    @Test fun twoKnightsOfOneSideAreInsufficientAgainstLoneKing() {
        assertTrue(ChessDrawRules.insufficientMaterial(board(1 to 'N', 18 to 'N')))
    }

    @Test fun bishopsOnSameSquareColourAreInsufficient() {
        assertTrue(ChessDrawRules.insufficientMaterial(board(2 to 'B', 18 to 'b')))
    }

    @Test fun oppositeColourBishopsAreNotClassifiedAsDead() {
        assertFalse(ChessDrawRules.insufficientMaterial(board(2 to 'B', 58 to 'b')))
    }

    @Test fun pawnRookOrQueenMeansMaterialIsNotInsufficient() {
        assertFalse(ChessDrawRules.insufficientMaterial(board(12 to 'p')))
        assertFalse(ChessDrawRules.insufficientMaterial(board(12 to 'R')))
        assertFalse(ChessDrawRules.insufficientMaterial(board(12 to 'q')))
    }

    @Test fun seventyFiveMoveRuleStartsAt150HalfMoves() {
        assertFalse(ChessDrawRules.isSeventyFiveMoveDraw(149))
        assertTrue(ChessDrawRules.isSeventyFiveMoveDraw(150))
        assertTrue(ChessDrawRules.isSeventyFiveMoveDraw(151))
    }

    @Test fun fivefoldRepetitionStartsAtFiveOccurrences() {
        assertFalse(ChessDrawRules.isFivefoldRepetition(4))
        assertTrue(ChessDrawRules.isFivefoldRepetition(5))
        assertTrue(ChessDrawRules.isFivefoldRepetition(6))
    }
}
