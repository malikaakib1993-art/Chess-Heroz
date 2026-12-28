package com.chessheroz.offline

/**
 * Reads live match state and selects the soundtrack phase; [MusicSelector] turns phases into themes.
 * Everything here is pure logic, so it can be tested without Android.
 */
internal object MatchMusicDirector {
    enum class Phase { MENU, OPENING, CALM, TENSION, BOSS, RESULT }

    /** The first moves of every match belong to the opening theme, whether or not they have a name yet. */
    private const val FIRST_MOVES = 4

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
        ply < FIRST_MOVES || ply <= 16 && hasRecognizedOpening -> Phase.OPENING
        else -> Phase.CALM
    }

    /** Playback level of a phase. The values are all different, see [phaseOf]. */
    fun gain(phase: Phase): Float = when (phase) {
        Phase.MENU -> .42f
        Phase.OPENING -> .52f
        Phase.CALM -> .43f
        Phase.TENSION -> .62f
        Phase.BOSS -> .68f
        Phase.RESULT -> 0f
    }

    /** Playback level of a theme, which can outlast its phase by a few seconds. */
    fun gain(theme: Theme): Float = gain(when (theme) {
        Theme.MENU, Theme.VICTORY, Theme.DEFEAT -> Phase.MENU
        Theme.OPENING -> Phase.OPENING
        Theme.GAME -> Phase.CALM
        Theme.TENSION -> Phase.TENSION
        Theme.BOSS -> Phase.BOSS
    })

    /**
     * The phase that has this gain. MainActivity hands only a track and a gain to [Sounds.music]; this
     * finds the phase behind them. Callers that know the phase should use Sounds.music(phase) directly.
     */
    fun phaseOf(gain: Float): Phase? = Phase.entries.firstOrNull { gain(it) == gain }
}

/** A piece of music of its own, not a volume level. */
internal enum class Theme { MENU, OPENING, GAME, TENSION, BOSS, VICTORY, DEFEAT }

internal enum class Outcome { WON, LOST, DRAWN }

/**
 * Decides which theme should sound. Rising drama is followed at once; calmer music has to be wanted for
 * a while first, so that one check after another does not make the soundtrack jump back and forth.
 */
internal class MusicSelector {
    companion object {
        /** The fanfare sounds alone first, then the result theme comes in underneath its end. */
        const val RESULT_WAIT = 4_000L
        const val TENSION_HOLD = 7_000L
        const val OTHER_HOLD = 4_000L
    }

    private var current: Theme? = null
    private var calmer: Theme? = null
    private var calmerSince = 0L
    private var outcome: Outcome? = null
    private var outcomeAt = 0L

    /** True while a change is waiting, so the caller has to ask again without new input. */
    var pending = false
        private set

    fun finished(result: Outcome, now: Long) { outcome = result; outcomeAt = now }

    private fun drama(theme: Theme?) = when (theme) { Theme.TENSION -> 3; Theme.BOSS -> 2; Theme.OPENING -> 1; else -> 0 }
    private fun inMatch(theme: Theme?) = theme == Theme.OPENING || theme == Theme.GAME || theme == Theme.TENSION || theme == Theme.BOSS

    fun choose(phase: MatchMusicDirector.Phase, now: Long): Theme? {
        pending = false
        if (phase != MatchMusicDirector.Phase.RESULT) outcome = null
        val wanted = when (phase) {
            MatchMusicDirector.Phase.MENU -> Theme.MENU
            MatchMusicDirector.Phase.OPENING -> Theme.OPENING
            MatchMusicDirector.Phase.CALM -> Theme.GAME
            MatchMusicDirector.Phase.TENSION -> Theme.TENSION
            MatchMusicDirector.Phase.BOSS -> Theme.BOSS
            MatchMusicDirector.Phase.RESULT -> when {
                // Silence until the fanfare tells how the game ended, and a little longer.
                outcome == null -> null
                now - outcomeAt < RESULT_WAIT -> { pending = true; null }
                else -> when (outcome) { Outcome.WON -> Theme.VICTORY; Outcome.LOST -> Theme.DEFEAT; else -> Theme.MENU }
            }
        }
        if (wanted == current || !inMatch(wanted) || !inMatch(current) || drama(wanted) > drama(current)) {
            current = wanted
            calmer = null
            return current
        }
        if (calmer != wanted) { calmer = wanted; calmerSince = now }
        val hold = if (current == Theme.TENSION) TENSION_HOLD else OTHER_HOLD
        if (now - calmerSince >= hold) { current = wanted; calmer = null } else pending = true
        return current
    }
}
