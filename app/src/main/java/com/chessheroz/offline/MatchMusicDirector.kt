package com.chessheroz.offline

/**
 * Reads live match state and selects soundtrack intensity.
 * Dedicated theme assets can be plugged into these phases independently of chess rules.
 */
internal object MatchMusicDirector {
    enum class Phase { MENU, OPENING, CALM, TENSION, BOSS, RESULT }

    fun phase(
        ply: Int,
        hasRecognizedOpening: Boolean,
        inCheck: Boolean,
        nonKingPieces: Int,
        lowClock: Boolean,
        finished: Boolean
    ): Phase = when {
        finished -> Phase.RESULT
        inCheck || lowClock -> Phase.TENSION
        ply >= 16 && nonKingPieces <= 8 -> Phase.BOSS
        ply <= 16 && hasRecognizedOpening -> Phase.OPENING
        else -> Phase.CALM
    }

    fun gain(phase: Phase): Float = when (phase) {
        Phase.MENU -> .42f
        Phase.OPENING -> .52f
        Phase.CALM -> .43f
        Phase.TENSION -> .62f
        Phase.BOSS -> .68f
        Phase.RESULT -> 0f
    }
}
