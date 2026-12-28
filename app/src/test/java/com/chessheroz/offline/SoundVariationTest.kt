package com.chessheroz.offline

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class SoundVariationTest {
    @Test fun movesVaryWithinASmallRangeAndNeverRepeat() {
        val variation = SoundVariation(Random(1))
        val rates = (1..500).map { variation.rate("move") }
        assertTrue(rates.all { it in .91f..1.09f }); assertTrue(rates.zipWithNext().all { (a, b) -> abs(a - b) > .03f })
        assertEquals(1f, rates.average().toFloat(), .01f)
    }

    @Test fun tunedSoundsKeepTheirPitch() { for (name in listOf("victory", "defeat", "check", "tick", "unknown")) assertEquals(1f, SoundVariation().rate(name)) }

    @Test fun clockTicksOnceASecondForTheLastTen() {
        val clock = ClockCountdown()
        assertEquals(10, (12_000L downTo 1L step 16).count { clock.ticks(it) })
        assertFalse(clock.ticks(0L)); assertFalse(clock.ticks(null))
        assertTrue("the next game counts again", clock.ticks(9_500L)); assertFalse(clock.ticks(9_400L)); assertTrue(clock.ticks(8_999L))
    }

    @Test fun nothingTicksWhileTheClockStands() { val clock = ClockCountdown(); clock.ticks(5_000L); repeat(100) { assertFalse(clock.ticks(5_000L)) } }
}
