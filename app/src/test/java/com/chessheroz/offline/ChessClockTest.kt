package com.chessheroz.offline

import org.junit.Assert.*
import org.junit.Test

class ChessClockTest {
    @Test fun onlyTheRunningSideLosesTime() {
        val clock = ChessClock()
        clock.run(true, 1_000)
        assertEquals(595_000L, clock.left(true, 6_000)); assertEquals(600_000L, clock.left(false, 6_000))
        clock.run(false, 6_000)
        clock.stop(8_000)
        assertEquals(595_000L, clock.left(true, 99_000)); assertEquals(598_000L, clock.left(false, 99_000))
    }

    @Test fun speedChangesKeepTheTimeAlreadyUsed() {
        val clock = ChessClock()
        clock.run(true, 0); clock.setSpeed(10, 1_000)
        assertEquals(599_000L, clock.left(true, 1_000)); assertEquals(589_000L, clock.left(true, 2_000))
        clock.setSpeed(1, 2_000)
        assertEquals(588_000L, clock.left(true, 3_000))
    }

    @Test fun settleReplacesTheRunningTime() {
        val clock = ChessClock()
        clock.run(true, 0); clock.settle(true, 590_000)
        assertFalse(clock.running); assertEquals(590_000L, clock.left(true, 50_000))
        clock.settle(false, -3); assertEquals(0L, clock.left(false, 0))
    }

    @Test fun flagFallsExactlyAtZero() {
        val clock = ChessClock()
        clock.reset(100, 500); clock.run(true, 0)
        assertNull(clock.fallen(99)); assertEquals(true, clock.fallen(100))
        clock.stop(100); assertNull(clock.fallen(100))
    }

    @Test fun resetAndSpeedRejectNegativeValues() {
        val clock = ChessClock()
        clock.reset(-10, 250)
        assertEquals(0L, clock.left(true, 0))
        assertEquals(250L, clock.left(false, 0))
        clock.run(false, 0)
        clock.setSpeed(0, 0)
        assertEquals(250L, clock.left(false, 0))
        assertEquals(249L, clock.left(false, 1))
        clock.setSpeed(-5, 1)
        assertEquals(248L, clock.left(false, 2))
    }

    @Test fun largeClockValuesDoNotOverflow() {
        assertTrue(ChessClock.text(Long.MAX_VALUE).startsWith("153722867280912:"))
        val clock = ChessClock()
        clock.reset(Long.MAX_VALUE, 50L)
        clock.setSpeed(Int.MAX_VALUE, 0)
        clock.run(true, 1L)
        assertEquals(0L, clock.left(true, Long.MAX_VALUE))
        assertEquals(Long.MAX_VALUE, clock.left(true, 0L))
    }

    @Test fun textIsReadable() {
        assertEquals("10:00", ChessClock.text(600_000)); assertEquals("9:59", ChessClock.text(598_500))
        assertEquals("1:00", ChessClock.text(59_500)); assertEquals("0:09.9", ChessClock.text(9_999)); assertEquals("0:00.0", ChessClock.text(-5))
    }
}
