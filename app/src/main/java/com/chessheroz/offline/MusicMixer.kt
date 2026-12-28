package com.chessheroz.offline

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** One looping theme that is being loaded or played. */
internal interface MusicVoice {
    /** Loaded and able to start. */
    val ready: Boolean
    val failed: Boolean
    fun start()
    fun setVolume(level: Float)
    fun positionMs(): Int
    fun release()
}

/**
 * Crossfades between themes with equal power, so the music neither dips nor jumps in the middle of a fade.
 * A theme keeps playing until the next one is loaded, and long themes go on where they were left.
 * Not thread-safe: every call comes from the main thread.
 */
internal class MusicMixer(private val open: (Theme, Int) -> MusicVoice) {
    companion object {
        const val FADE = 1_800f
        /** Fade to and from silence. */
        const val FADE_OUT = 900f
        const val MAX_VOICES = 3
        const val DUCKED = .38f
        private const val DUCK_DOWN = 140f
        private const val DUCK_UP = 900f
        /** Time for the full range of the phase gain. */
        private const val GAIN_TIME = 2_400f
        /** Longest step in one go, so that a stalled screen cannot turn a fade into a jump. */
        private const val MAX_STEP = 100L
        private val RESUMED = setOf(Theme.MENU, Theme.GAME)
    }

    private class Track(val theme: Theme, val voice: MusicVoice, var gain: Float) { var gainWanted = gain; var fade = 0f; var started = false; var sent = -1f }

    private val tracks = ArrayList<Track>()
    private val places = HashMap<Theme, Int>()
    private val broken = HashSet<Theme>()
    private var wanted: Theme? = null
    private var duck = 1f
    private var duckUntil = 0L
    private var focusDuck = 1f
    private var last = -1L

    val voices get() = tracks.size
    val playing: Theme? get() = tracks.filter { it.started }.maxByOrNull { it.fade }?.theme

    /** Sets the theme to reach; null is silence. Repeating the same request changes nothing. */
    fun play(theme: Theme?, gain: Float) {
        val next = theme?.takeIf { it !in broken }
        // A missing file must not leave the match in silence, so the present music goes on.
        if (theme != null && next == null) return
        val level = gain.coerceIn(0f, .8f)
        val known = tracks.firstOrNull { it.theme == next }
        known?.gainWanted = level
        if (next == wanted) return
        wanted = next
        if (next == null || known != null) return
        while (tracks.size >= MAX_VOICES) drop(tracks.minBy { it.fade })
        tracks.add(Track(next, open(next, if (next in RESUMED) places[next] ?: 0 else 0), level))
    }

    /** Lowers the music while an important sound plays. */
    fun duck(now: Long, millis: Long) { duckUntil = maxOf(duckUntil, now + millis) }

    /** Lowered for as long as another app speaks, for example a navigation voice. */
    fun duckForOthers(on: Boolean) { focusDuck = if (on) DUCKED else 1f }

    private fun drop(track: Track) {
        if (track.started) places[track.theme] = track.voice.positionMs()
        track.voice.release()
        tracks.remove(track)
    }

    private fun step(value: Float, target: Float, amount: Float) = if (abs(target - value) <= amount) target else if (target > value) value + amount else value - amount

    /** Advances all fades; false when nothing moves any more and the next call can wait for a change. */
    fun tick(now: Long): Boolean {
        val dt = if (last < 0) 0L else (now - last).coerceIn(0L, MAX_STEP)
        last = now
        for (track in tracks.toList()) if (track.voice.failed) {
            broken.add(track.theme)
            track.voice.release()
            tracks.remove(track)
            // Fall back to the music that was playing before.
            if (wanted == track.theme) wanted = tracks.maxByOrNull { it.fade }?.theme
        }
        val target = tracks.firstOrNull { it.theme == wanted }
        val loaded = target?.voice?.ready == true
        if (target != null && loaded && !target.started) {
            target.voice.setVolume(0f)
            target.sent = 0f
            target.voice.start()
            target.started = true
        }
        val hasOthers = tracks.any { it !== target }
        val time = if (wanted == null || !hasOthers) FADE_OUT else FADE
        val duckTarget = if (now < duckUntil) DUCKED else 1f
        duck = step(duck, duckTarget, dt * (1f - DUCKED) / if (duckTarget < duck) DUCK_DOWN else DUCK_UP)
        var moving = duck != 1f || now < duckUntil
        for (track in tracks.toList()) {
            if (track === target) {
                if (!loaded) { moving = true; continue }
                track.fade = step(track.fade, 1f, dt / time)
            } else if (wanted == null || loaded) track.fade = step(track.fade, 0f, dt / time)
            if (track !== target && track.fade <= 0f) { drop(track); continue }
            track.gain = step(track.gain, track.gainWanted, dt / GAIN_TIME)
            if (track.fade < 1f || track.gain != track.gainWanted) moving = true
            val level = sin(track.fade * PI / 2).toFloat() * track.gain * duck * focusDuck
            if (track.started && abs(level - track.sent) > .0015f || level == 0f && track.sent != 0f) { track.voice.setVolume(level); track.sent = level }
        }
        return moving
    }

    /** Stops at once and frees all players; every theme remembers its place. */
    fun stop() {
        tracks.toList().forEach { drop(it) }
        wanted = null
        last = -1L
        duck = 1f; duckUntil = 0L
    }
}
