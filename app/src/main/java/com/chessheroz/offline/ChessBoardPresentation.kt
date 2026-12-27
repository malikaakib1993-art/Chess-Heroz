package com.chessheroz.offline

import kotlin.math.PI
import kotlin.math.sin

/** Small, deterministic timing helpers for board selection and move feedback. */
internal object ChessBoardPresentation {
    private const val SELECTION_PULSE_MS = 900L
    private const val LAST_MOVE_FADE_MS = 8_000L

    fun selectionAnimating(now: Long, since: Long): Boolean =
        now >= since && now - since < SELECTION_PULSE_MS

    fun markerScale(now: Long, since: Long): Float {
        if (!selectionAnimating(now, since)) return 1f
        val phase = (now - since).toFloat() / SELECTION_PULSE_MS
        return 0.94f + 0.06f * (0.5f + 0.5f * sin(phase * 2f * PI).toFloat())
    }

    fun isEnPassantCaptureTarget(board: CharArray, enPassantTarget: Int, move: Move, target: Int): Boolean =
        board.size == 64 && move.from in 0..63 && move.to == target &&
            target == enPassantTarget && board[move.from].uppercaseChar() == 'P' &&
            move.from % 8 != move.to % 8

    fun lastMoveArrowAlpha(ageMillis: Long): Float {
        if (ageMillis < 0L || ageMillis > LAST_MOVE_FADE_MS) return 0f
        return 0.34f * (1f - ageMillis.toFloat() / LAST_MOVE_FADE_MS).coerceIn(0f, 1f)
    }
}
