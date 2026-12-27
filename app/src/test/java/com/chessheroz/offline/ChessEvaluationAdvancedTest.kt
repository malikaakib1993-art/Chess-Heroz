package com.chessheroz.offline

import org.junit.Assert.assertEquals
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
        val supportedFiles = intArrayOf(0, 0, 0, 0, 1, 1, 0, 0)
        val isolatedFiles = intArrayOf(0, 0, 0, 0, 1, 0, 0, 0)
        assertTrue(ChessEvaluation.isolatedPawnPenalty(supportedFiles, 4) <
            ChessEvaluation.isolatedPawnPenalty(isolatedFiles, 4))
    }

    @Test fun bishopPairGetsBonus() {
        val pair = board(60 to 'K', 4 to 'k', 42 to 'B', 21 to 'B')
        val single = board(60 to 'K', 4 to 'k', 42 to 'B', 21 to 'N')
        assertTrue(ChessEvaluation.whiteScore(pair) > ChessEvaluation.whiteScore(single))
    }

    @Test fun rookOnOpenFileGetsMoreThanRookOnPawnBlockedFile() {
        assertTrue(ChessEvaluation.rookFileBonus(false, false) >
            ChessEvaluation.rookFileBonus(false, true))
        assertEquals(0, ChessEvaluation.rookFileBonus(true, false))
    }

    @Test fun kingPawnShieldIsPreferredToAnExposedKing() {
        val shielded = board(60 to 'K', 4 to 'k', 51 to 'P', 52 to 'P', 53 to 'P')
        val exposed = board(60 to 'K', 4 to 'k')
        assertTrue(ChessEvaluation.kingPawnShieldBonus(shielded, 60) >
            ChessEvaluation.kingPawnShieldBonus(exposed, 60))
    }

    @Test fun passedPawnBonusGrowsAsPawnAdvances() {
        val early = board(48 to 'P')
        val advanced = board(16 to 'P')
        assertTrue(ChessEvaluation.passedPawnBonus(advanced, 16) > ChessEvaluation.passedPawnBonus(early, 48))
    }
}
