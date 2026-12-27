package com.chessheroz.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessEvaluationTest {
    private fun board(vararg pieces: Pair<Int, Char>): CharArray =
        CharArray(64) { ' ' }.also { squares -> pieces.forEach { (square, piece) -> squares[square] = piece } }

    @Test fun mirroredPositionHasOppositeEvaluation() {
        val position = board(
            60 to 'K', 4 to 'k',
            28 to 'P', 36 to 'p', 56 to 'R', 7 to 'r',
            42 to 'B', 18 to 'n', 45 to 'P'
        )
        val mirrored = CharArray(64) { ' ' }
        for (square in position.indices) {
            val piece = position[square]
            if (piece != ' ') mirrored[63 - square] = if (piece.isUpperCase()) piece.lowercaseChar() else piece.uppercaseChar()
        }
        assertEquals(-ChessEvaluation.whiteScore(position), ChessEvaluation.whiteScore(mirrored))
    }

    @Test fun passedPawnReceivesMoreSupportThanSamePawnBlockedByEnemyPawn() {
        val passed = board(60 to 'K', 4 to 'k', 28 to 'P', 40 to 'p')
        val blocked = board(60 to 'K', 4 to 'k', 28 to 'P', 20 to 'p')
        assertTrue(ChessEvaluation.whiteScore(passed) > ChessEvaluation.whiteScore(blocked))
    }
}
