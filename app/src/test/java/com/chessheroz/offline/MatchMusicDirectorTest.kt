package com.chessheroz.offline

import org.junit.Assert.assertEquals
import org.junit.Test

class MatchMusicDirectorTest {
    @Test fun recognizedOpeningGetsAnEnergeticPhase() {
        assertEquals(MatchMusicDirector.Phase.OPENING,
            MatchMusicDirector.phase(8, true, false, 30, false, false))
    }

    @Test fun ordinaryMiddleGameUsesCalmPhase() {
        assertEquals(MatchMusicDirector.Phase.CALM,
            MatchMusicDirector.phase(24, false, false, 24, false, false))
    }

    @Test fun checkAndClockPressureOverrideOtherPhases() {
        assertEquals(MatchMusicDirector.Phase.TENSION,
            MatchMusicDirector.phase(30, false, true, 6, false, false))
        assertEquals(MatchMusicDirector.Phase.TENSION,
            MatchMusicDirector.phase(30, false, false, 6, true, false))
    }

    @Test fun lowMaterialEndgameGetsBossPhase() {
        assertEquals(MatchMusicDirector.Phase.BOSS,
            MatchMusicDirector.phase(40, false, false, 6, false, false))
    }

    @Test fun resultStopsTheMatchMusic() {
        assertEquals(MatchMusicDirector.Phase.RESULT,
            MatchMusicDirector.phase(40, false, true, 2, true, true))
        assertEquals(0f, MatchMusicDirector.gain(MatchMusicDirector.Phase.RESULT))
    }

    @Test fun tensionAndBossBuildMoreIntensityThanCalmPlay() {
        assert(MatchMusicDirector.gain(MatchMusicDirector.Phase.TENSION) >
            MatchMusicDirector.gain(MatchMusicDirector.Phase.CALM))
        assert(MatchMusicDirector.gain(MatchMusicDirector.Phase.BOSS) >
            MatchMusicDirector.gain(MatchMusicDirector.Phase.TENSION))
    }

    @Test fun matchBeginsWithTheOpeningThemeAndLeavesItWithoutANamedOpening() {
        for (ply in 0..3) assertEquals(MatchMusicDirector.Phase.OPENING, MatchMusicDirector.phase(ply, false, false, 30, false, false))
        assertEquals(MatchMusicDirector.Phase.CALM, MatchMusicDirector.phase(4, false, false, 30, false, false))
        assertEquals(MatchMusicDirector.Phase.CALM, MatchMusicDirector.phase(17, true, false, 30, false, false))
    }

    @Test fun everyPhaseCanBeFoundByItsGain() {
        for (phase in MatchMusicDirector.Phase.entries) assertEquals(phase, MatchMusicDirector.phaseOf(MatchMusicDirector.gain(phase)))
        assertEquals(null, MatchMusicDirector.phaseOf(.45f))
    }
}
