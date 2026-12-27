package com.chessheroz.offline

/** Keys used for chess position identity and search caching. */
internal object ChessPositionKeys {
    /** FIDE repetition identity excludes half/full move counters. */
    fun repetition(board: String, whiteToMove: Boolean, castlingRights: Int, enPassantSquare: Int): String =
        "$board|$whiteToMove|$castlingRights|$enPassantSquare"

    /** An en-passant target affects identity only when a legal capture is available. */
    fun effectiveEnPassantSquare(targetSquare: Int, hasLegalCapture: Boolean): Int =
        if (targetSquare >= 0 && hasLegalCapture) targetSquare else -1

    /** Search cache also distinguishes the half-move clock for draw-rule accuracy. */
    fun search(board: String, whiteToMove: Boolean, castlingRights: Int, enPassantSquare: Int, halfMoveClock: Int): String =
        repetition(board, whiteToMove, castlingRights, enPassantSquare) + "|$halfMoveClock"
}
