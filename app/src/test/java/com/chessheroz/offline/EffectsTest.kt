package com.chessheroz.offline

import org.junit.Assert.*
import org.junit.Test

class EffectsTest {
    private val gold = intArrayOf(0xffffd36a.toInt(), 0xfff4e2b8.toInt())

    @Test fun alphaIsClampedAndRgbIsPreserved() {
        val color = 0x44abcdef
        assertEquals(0x00abcdef, withAlpha(color, -1f))
        assertEquals(0xffabcdef.toInt(), withAlpha(color, 2f))
        assertEquals(0x7fabcdef.toInt(), withAlpha(color, .5f))
    }

    @Test fun easingHasStableEndpoints() {
        assertEquals(0f, easeOut(0f), 0f)
        assertEquals(1f, easeOut(1f), 0f)
        assertEquals(1f, easeOut(2f), 0f)
        assertEquals(0f, easeOut(-1f), 0f)
    }

    @Test fun burstIgnoresEmptyPaletteAndInvalidGeometry() {
        val fx = Effects()
        fx.burst(10f, 10f, 20f, intArrayOf(), 50, Effects.Kind.GLOW)
        fx.burst(Float.NaN, 10f, 20f, gold, 50, Effects.Kind.GLOW)
        fx.burst(10f, 10f, -1f, gold, 50, Effects.Kind.GLOW)
        assertEquals(0, fx.particleCount)
    }

    @Test fun particleBudgetIsExplicitAndStable() {
        assertEquals(260, Effects().capacity)
    }

    @Test fun burstNeverExceedsParticleBudget() {
        val fx = Effects()
        fx.burst(10f, 10f, 20f, gold, 10_000, Effects.Kind.SHARD)
        assertEquals(260, fx.particleCount)
        fx.burst(10f, 10f, 20f, gold, 10, Effects.Kind.GLOW)
        assertEquals(260, fx.particleCount)
    }

    @Test fun curtainRejectsReversedBoundsAndEmptyColors() {
        val fx = Effects()
        fx.curtain(20f, 10f, 0f, 8f, -2f, gold, 20, Effects.Kind.STAR, 1f)
        fx.curtain(0f, 10f, 0f, 8f, -2f, intArrayOf(), 20, Effects.Kind.STAR, 1f)
        assertEquals(0, fx.particleCount)
    }

    @Test fun curtainRespectsCapacity() {
        val fx = Effects()
        fx.curtain(0f, 100f, 0f, 8f, -2f, gold, 80, Effects.Kind.STAR, 1f)
        assertEquals(80, fx.particleCount)
    }

    @Test fun trailPlacesEvenlyCountedParticles() {
        val fx = Effects(seed = 21)
        fx.trail(0f, 0f, 400f, 0f, 40f, gold, 17)
        assertEquals(17, fx.particleCount)
    }

    @Test fun trailHandlesZeroLengthAndRejectsBadInputs() {
        val fx = Effects()
        fx.trail(10f, 10f, 10f, 10f, 20f, gold, 8)
        assertEquals(8, fx.particleCount)
        fx.clear()
        fx.trail(0f, 0f, Float.POSITIVE_INFINITY, 0f, 20f, gold, 8)
        fx.trail(0f, 0f, 10f, 10f, 20f, gold, 8, spread = -1f)
        assertEquals(0, fx.particleCount)
    }

    @Test fun ringDistributesRequestedParticlesAndHonoursBudget() {
        val fx = Effects(seed = 8)
        fx.ring(100f, 100f, 20f, 16f, gold, 32)
        assertEquals(32, fx.particleCount)
        fx.ring(100f, 100f, 20f, 16f, gold, 400)
        assertEquals(260, fx.particleCount)
    }

    @Test fun ringRejectsInvalidRadiusAndLife() {
        val fx = Effects()
        fx.ring(0f, 0f, -1f, 10f, gold, 10)
        fx.ring(0f, 0f, 10f, 10f, gold, 10, life = 0f)
        assertEquals(0, fx.particleCount)
    }

    @Test fun clearResetsParticlesAndFrameState() {
        val fx = Effects()
        fx.burst(10f, 10f, 20f, gold, 10, Effects.Kind.GLOW)
        assertTrue(fx.active)
        fx.clear()
        assertFalse(fx.active)
        assertEquals(0, fx.particleCount)
    }

    @Test fun negativeCountsAreNoOps() {
        val fx = Effects()
        fx.burst(10f, 10f, 20f, gold, -4, Effects.Kind.GLOW)
        fx.curtain(0f, 20f, 0f, 10f, -1f, gold, -2, Effects.Kind.STAR, 1f)
        fx.trail(0f, 0f, 20f, 20f, 10f, gold, -3)
        fx.ring(0f, 0f, 0f, 10f, gold, -5)
        assertEquals(0, fx.particleCount)
    }

    @Test fun trailRespectsRemainingCapacity() {
        val fx = Effects()
        fx.burst(0f, 0f, 10f, gold, 250, Effects.Kind.GLOW)
        fx.trail(0f, 0f, 100f, 0f, 10f, gold, 40)
        assertEquals(260, fx.particleCount)
    }
}
