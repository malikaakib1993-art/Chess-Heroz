package com.chessheroz.offline

/**
 * Pure Kotlin draw-rule helpers shared by gameplay and local unit tests.
 * Board indexing is row-major: a8 = 0 and h1 = 63.
 */
internal object ChessDrawRules {
    fun insufficientMaterial(board: CharArray): Boolean {
        require(board.size == 64) { "A chess board must contain exactly 64 squares" }
        val occupied = board.indices.filter {
            board[it] != ' ' && board[it].lowercaseChar() != 'k'
        }
        if (occupied.isEmpty()) return true

        val pieces = occupied.map { board[it] }
        if (pieces.any { it.lowercaseChar() in listOf('p', 'q', 'r') }) return false

        // King versus a lone bishop or knight cannot produce checkmate.
        if (pieces.size == 1 && pieces[0].lowercaseChar() in listOf('b', 'n')) return true

        // Two knights belonging to one side cannot checkmate a lone king.
        if (pieces.size == 2 && pieces.all { it.lowercaseChar() == 'n' }) {
            val knightSides = occupied.map { if (board[it].isUpperCase()) 1 else -1 }.toSet()
            if (knightSides.size == 1) return true
        }

        // Bishop-only endings are dead when every bishop is confined to
        // the same square colour.
        val bishops = occupied.filter { board[it].lowercaseChar() == 'b' }
        if (bishops.size == pieces.size && bishops.isNotEmpty()) {
            val squareColors = bishops.map { (it / 8 + it % 8) % 2 }.toSet()
            return squareColors.size == 1
        }
        return false
    }

    /** A player may claim a draw after 50 moves by each side without a pawn move or capture. */
    fun isFiftyMoveClaimable(halfMoveClock: Int): Boolean = halfMoveClock >= 100

    /** Three occurrences of the same position allow a draw claim. */
    fun isThreefoldClaimable(positionOccurrences: Int): Boolean = positionOccurrences >= 3

    fun isAutomaticDraw(halfMoveClock: Int, insufficientMaterial: Boolean): Boolean =
        halfMoveClock >= 150 || insufficientMaterial

    fun isSeventyFiveMoveDraw(halfMoveClock: Int): Boolean = halfMoveClock >= 150

    fun isFivefoldRepetition(positionOccurrences: Int): Boolean = positionOccurrences >= 5
}
