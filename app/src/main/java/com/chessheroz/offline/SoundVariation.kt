package com.chessheroz.offline

import kotlin.math.abs
import kotlin.random.Random

/** Plays wood on wood a little higher or lower each time, because the same sample forty times sounds mechanical. */
internal class SoundVariation(private val random: Random = Random.Default) {
    private companion object {
        val SPREAD = mapOf("move" to .09f, "castle" to .05f, "capture" to .06f, "recapture" to .06f)
        /** Two neighbours differ at least this much, as a share of the spread. */
        const val APART = .35f
    }
    private val last = HashMap<String, Float>()

    /** Playback rate; fanfares and other tuned sounds always keep their pitch. */
    fun rate(name: String): Float {
        val spread = SPREAD[name] ?: return 1f
        var value: Float
        do value = 1f + (random.nextFloat() * 2f - 1f) * spread while (abs(value - (last[name] ?: 0f)) < spread * APART)
        last[name] = value
        return value
    }
}

/** Decides when the clock of the last ten seconds ticks: once a second, however often it is asked. */
internal class ClockCountdown {
    private companion object { const val FROM = 10_000L }
    private var second = -1L

    fun ticks(leftMs: Long?): Boolean {
        if (leftMs == null || leftMs > FROM || leftMs <= 0L) { second = -1L; return false }
        val now = (leftMs + 999L) / 1000L
        if (now == second) return false
        second = now
        return true
    }
}
