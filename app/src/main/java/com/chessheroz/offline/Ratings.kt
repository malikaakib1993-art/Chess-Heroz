package com.chessheroz.offline

import kotlin.math.pow
import kotlin.math.roundToInt

/** Rating, winning streak and results of one player or engine on this phone. */
internal data class Record(val rating: Int = START, val streak: Int = 0, val wins: Int = 0, val draws: Int = 0, val losses: Int = 0) {
    companion object {
        const val START = 1500
        /** LYRA and ORION have fixed ratings, so they are the yardstick for everybody else. */
        fun ruler(level: Int) = intArrayOf(900, 1300, 1700)[level.coerceIn(0, 2)]

        fun load(text: String): Record {
            val n = text.split(",").map { it.toIntOrNull() ?: return Record() }
            return if (n.size == 5 && n[0] in 100..4000 && n.drop(1).all { it >= 0 }) Record(n[0], n[1], n[2], n[3], n[4]) else Record()
        }
    }

    fun save() = "$rating,$streak,$wins,$draws,$losses"

    /** Elo with K = 32; [score] is 1 for a win, 0.5 for a draw and 0 for a loss. */
    fun after(score: Double, other: Int): Record {
        val expected = 1.0 / (1.0 + 10.0.pow((other - rating) / 400.0))
        val change = (32 * (score - expected)).roundToInt()
        return Record((rating + change).coerceIn(100, 4000), if (score == 1.0) streak + 1 else 0,
            wins + if (score == 1.0) 1 else 0, draws + if (score == .5) 1 else 0, losses + if (score == 0.0) 1 else 0)
    }
}
