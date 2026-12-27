package com.chessheroz.offline

import org.junit.Assert.assertTrue
import org.junit.Test

class ChessEvaluationAdvancedTest {
    private fun board(vararg pieces: Pair<Int, Char>) =
        CharArray(64) { ' ' }.also { b -> pieces.forEach { (sq, p) -> b[sq] = p } }

    @Test fun doubledPawnsArePenalized() {
        val healthy = board(60 to 'K', 4 to 'k', 28 to 'P', 27 to 'P')
        val doubled = board(60 to 'K', 4 to 'k', 28 to 'P', 20 to 'P')
        assertTrue(ChessEvaluation.whiteScore(healthy) > ChessEvaluation.whiteScore(doubled))
    }

    @Test fun isolatedPawnIsPenalized() {
        val supported = board(60 to 'K', 4 to 'k', 28 to 'P', 26 to 'P')
        val isolated = board(60 to 'K', 4 to 'k', 28 to 'P', 10 to 'P')
        assertTrue(ChessEvaluation.whiteScore(supported) > ChessEvaluation.whiteScore(isolated))
    }

    @Test fun bishopPairGetsBonus() {
        val pair = board(60 to 'K', 4 to 'k', 42 to 'B', 21 to 'B')
        val single = board(60 to 'K', 4 to 'k', 42 to 'B', 21 to 'N')
        assertTrue(ChessEvaluation.whiteScore(pair) > ChessEvaluation.whiteScore(single))
    }

    @Test fun rookOnOpenFileGetsMoreThanRookOnPawnBlockedFile() {
        val open = board(60 to 'K', 4 to 'k', 28 to 'R')
        val blocked = board(60 to 'K', 4 to 'k', 28 to 'R', 12 to 'P')
        assertTrue(ChessEvaluation.whiteScore(open) > ChessEvaluation.whiteScore(blocked))
    }

    @Test fun passedPawnBonusGrowsAsPawnAdvances() {
        val early = board(48 to 'P')
        val advanced = board(16 to 'P')
        assertTrue(ChessEvaluation.passedPawnBonus(advanced, 16) > ChessEvaluation.passedPawnBonus(early, 48))
    }
}
