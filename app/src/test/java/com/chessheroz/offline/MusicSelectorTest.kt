package com.chessheroz.offline

import com.chessheroz.offline.MatchMusicDirector.Phase
import org.junit.Assert.*
import org.junit.Test

class MusicSelectorTest {
    private val s = MusicSelector()

    @Test fun everyPhaseHasItsOwnTheme() {
        assertEquals(Theme.MENU, s.choose(Phase.MENU, 0)); assertEquals(Theme.OPENING, s.choose(Phase.OPENING, 1))
        assertEquals(Theme.BOSS, s.choose(Phase.BOSS, 2)); assertEquals(Theme.TENSION, s.choose(Phase.TENSION, 3))
        assertEquals(Theme.MENU, s.choose(Phase.MENU, 4)); assertEquals(Theme.GAME, s.choose(Phase.CALM, 5))
    }

    @Test fun dangerIsFollowedAtOnceButCalmHasToLast() {
        s.choose(Phase.CALM, 0)
        assertEquals(Theme.TENSION, s.choose(Phase.TENSION, 100)); assertFalse(s.pending)
        assertEquals(Theme.TENSION, s.choose(Phase.CALM, 200)); assertTrue(s.pending)
        assertEquals(Theme.TENSION, s.choose(Phase.CALM, 199 + MusicSelector.TENSION_HOLD))
        assertEquals(Theme.GAME, s.choose(Phase.CALM, 200 + MusicSelector.TENSION_HOLD)); assertFalse(s.pending)
    }

    @Test fun checksOneAfterAnotherDoNotMakeTheMusicJump() {
        s.choose(Phase.CALM, 0)
        val heard = (1..60).map { s.choose(if (it % 5 == 0) Phase.TENSION else Phase.CALM, it * 1000L) }
        assertEquals(2, heard.zipWithNext().count { (a, b) -> a != b } + 1)
    }

    @Test fun openingGivesWayAfterAMoment() {
        s.choose(Phase.OPENING, 0)
        assertEquals(Theme.OPENING, s.choose(Phase.CALM, 1000)); assertEquals(Theme.OPENING, s.choose(Phase.OPENING, 2000))
        assertEquals("the wait starts again", Theme.OPENING, s.choose(Phase.CALM, 3000)); assertEquals(Theme.OPENING, s.choose(Phase.CALM, 6900))
        assertEquals(Theme.GAME, s.choose(Phase.CALM, 7000))
    }

    @Test fun resultIsSilentUntilTheFanfareHasTold() {
        for ((outcome, theme) in listOf(Outcome.WON to Theme.VICTORY, Outcome.LOST to Theme.DEFEAT, Outcome.DRAWN to Theme.MENU)) {
            val s = MusicSelector(); s.choose(Phase.TENSION, 0)
            assertNull(s.choose(Phase.RESULT, 10)); assertFalse(s.pending)
            s.finished(outcome, 1600)
            assertNull(s.choose(Phase.RESULT, 1700)); assertTrue(s.pending)
            assertEquals(theme, s.choose(Phase.RESULT, 1600 + MusicSelector.RESULT_WAIT))
            assertEquals("a rematch starts afresh", Theme.OPENING, s.choose(Phase.OPENING, 9000))
            assertNull("the old result is forgotten", s.choose(Phase.RESULT, 9100))
        }
    }

    @Test fun leavingAMatchIsImmediate() { s.choose(Phase.TENSION, 0); assertEquals(Theme.MENU, s.choose(Phase.MENU, 1)) }
}
