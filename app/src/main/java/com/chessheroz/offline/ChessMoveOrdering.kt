package com.chessheroz.offline

/** Capture ordering: prefer valuable victims, but avoid sending a more valuable attacker into a defended square. */
internal object ChessMoveOrdering {
    private fun value(piece: Char): Int = when (piece.lowercaseChar()) {
        'p' -> 100
        'n' -> 320
        'b' -> 335
        'r' -> 500
        'q' -> 900
        'k' -> 20_000
        else -> 0
    }

    fun capturePriority(victim: Char, attacker: Char, defended: Boolean): Int {
        if (victim == ' ' || attacker == ' ') return 0
        val base = 10_000 + value(victim) * 10 - value(attacker)
        return base - if (defended) value(attacker) * 8 else 0
    }
}
