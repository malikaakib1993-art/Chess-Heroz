package com.chessheroz.offline

/**
 * Pure move-rule helpers used by the Android chess controller and unit tests.
 * Board indexing: a8 = 0, h1 = 63.
 */
internal object ChessMoveRules {
    /** Number of history entries to remove to return to the previous human (white) turn. */
    fun undoRemovalCount(whiteToMoveHistory: List<Boolean>): Int {
        if (whiteToMoveHistory.size <= 1) return 0
        var remaining = whiteToMoveHistory.size
        var removed = 0
        do {
            remaining--
            removed++
        } while (remaining > 1 && !whiteToMoveHistory[remaining - 1])
        return removed
    }

    fun promotionChoices(toSquare: Int): CharArray =
        if (toSquare in 0..63 && (toSquare / 8 == 0 || toSquare / 8 == 7)) {
            charArrayOf('Q', 'R', 'B', 'N')
        } else charArrayOf()

    fun enPassantCaptureSquare(toSquare: Int, whiteToMove: Boolean, enPassantTarget: Int): Int? {
        if (toSquare != enPassantTarget || toSquare !in 0..63) return null
        val captured = toSquare + if (whiteToMove) 8 else -8
        return captured.takeIf { it in 0..63 }
    }

    fun updateCastlingRights(
        current: Int,
        movingPiece: Char,
        from: Int,
        to: Int
    ): Int {
        var rights = current
        if (movingPiece == 'K') rights = rights and 3.inv()
        if (movingPiece == 'k') rights = rights and 12.inv()
        if (from == 63 || to == 63) rights = rights and 1.inv() // White h1 rook
        if (from == 56 || to == 56) rights = rights and 2.inv() // White a1 rook
        if (from == 7 || to == 7) rights = rights and 4.inv()  // Black h8 rook
        if (from == 0 || to == 0) rights = rights and 8.inv()  // Black a8 rook
        return rights
    }

    fun canCastle(
        board: CharArray,
        white: Boolean,
        kingSide: Boolean,
        rights: Int,
        isSquareAttacked: (Int) -> Boolean
    ): Boolean {
        if (board.size != 64) return false
        val king = if (white) 'K' else 'k'
        val rook = if (white) 'R' else 'r'
        val start = if (white) 60 else 4
        val rightBit = when {
            white && kingSide -> 1
            white -> 2
            kingSide -> 4
            else -> 8
        }
        if ((rights and rightBit) == 0 || board[start] != king) return false
        val rookSquare = start + if (kingSide) 3 else -4
        if (board[rookSquare] != rook) return false
        val emptySquares = if (kingSide) listOf(start + 1, start + 2)
                           else listOf(start - 1, start - 2, start - 3)
        if (emptySquares.any { board[it] != ' ' }) return false
        val kingPath = if (kingSide) listOf(start, start + 1, start + 2)
                       else listOf(start, start - 1, start - 2)
        return kingPath.none(isSquareAttacked)
    }
}
