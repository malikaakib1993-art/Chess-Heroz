package com.chessheroz.offline

/** Keys used for chess position identity and search caching. */
internal object ChessPositionKeys {
    /** FIDE repetition identity excludes half/full move counters. */
    fun repetition(board: String, whiteToMove: Boolean, castlingRights: Int, enPassantSquare: Int): String =
        "$board|$whiteToMove|$castlingRights|$enPassantSquare"

    /** Search cache also distinguishes the half-move clock for draw-rule accuracy. */
    fun search(board: String, whiteToMove: Boolean, castlingRights: Int, enPassantSquare: Int, halfMoveClock: Int): String =
        repetition(board, whiteToMove, castlingRights, enPassantSquare) + "|$halfMoveClock"
}
