package com.chessheroz.offline

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Short effects through SoundPool and the adaptive soundtrack through [MusicMixer]. Failures only mean silence.
 * All calls come from the main thread.
 */
internal class Sounds(private val context: Context) {
    private companion object {
        const val FRAME = 40L
        /** How often to look again whether the user's own music has ended. */
        const val RETRY = 5_000L
        /** Effects that are long or important enough for the music to step back, with their length. */
        val STEP_BACK = mapOf("victory" to 6_000L, "defeat" to 6_000L, "draw" to 5_000L, "promotion" to 2_200L, "unlock" to 1_800L, "check" to 1_200L)
    }

    private val pool = SoundPool.Builder().setMaxStreams(5).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val effects = mapOf(
        "move" to R.raw.move, "capture" to R.raw.capture, "recapture" to R.raw.recapture, "check" to R.raw.check,
        "castle" to R.raw.castle, "promotion" to R.raw.promotion, "banner" to R.raw.banner, "click" to R.raw.click,
        "victory" to R.raw.victory, "defeat" to R.raw.defeat, "draw" to R.raw.draw, "unlock" to R.raw.unlock,
        "tick" to R.raw.tick
    ).mapValues { (_, id) -> try { pool.load(context, id, 1) } catch (_: Exception) { 0 } }

    private val variation = SoundVariation()
    private val countdown = ClockCountdown()

    private val mixer = MusicMixer { theme, startAt -> PlayerVoice(context, theme, startAt) }
    private val selector = MusicSelector()
    private val handler = Handler(Looper.getMainLooper())
    private val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var phase = MatchMusicDirector.Phase.MENU
    private var asked = false
    private var visible = true
    private var released = false
    private var ticking = false
    private var focused = false
    /** Another app took the sound for a moment (a call) or for good (a music player). */
    private var interrupted = false
    private var retryAt = 0L
    var effectsOn = true
    var musicOn = true
        set(value) { field = value; if (asked) update() }

    private val tick = Runnable { ticking = false; update() }
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> { interrupted = false; mixer.duckForOthers(false) }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> mixer.duckForOthers(true)
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> interrupted = true
            // Gone for good: silent until the player leaves the game and comes back.
            AudioManager.AUDIOFOCUS_LOSS -> { interrupted = true; focused = false }
        }
        if (!released) update()
    }

    fun play(name: String, volume: Float = 1f) {
        val now = SystemClock.uptimeMillis()
        // The fanfare is the first sign of how the game ended, even when effects are switched off.
        when (name) { "victory" -> Outcome.WON; "defeat" -> Outcome.LOST; "draw" -> Outcome.DRAWN; else -> null }?.let { selector.finished(it, now) }
        val id = effects[name] ?: 0
        if (effectsOn && visible && id != 0) {
            pool.play(id, volume, volume, 1, 0, variation.rate(name))
            STEP_BACK[name]?.let { mixer.duck(now, it) }
        }
        if (asked) update()
    }

    /** Ticks once for each of the last ten seconds. Call it on every frame with the player's running clock, or null. */
    fun clock(leftMs: Long?) { if (countdown.ticks(leftMs)) play("tick", .7f) }

    /** Follows the state of the match. Safe to call on every frame. */
    fun music(phase: MatchMusicDirector.Phase) {
        if (asked && phase == this.phase) return
        this.phase = phase
        asked = true
        update()
    }

    /** Older form without a phase: 0 is a finished game, otherwise the gain tells which phase is meant. */
    fun music(id: Int, gain: Float = .45f) = music(when {
        id == 0 -> MatchMusicDirector.Phase.RESULT
        id == R.raw.music_home -> MatchMusicDirector.Phase.MENU
        else -> MatchMusicDirector.phaseOf(gain) ?: MatchMusicDirector.Phase.CALM
    })

    private fun update() {
        if (released) return
        val now = SystemClock.uptimeMillis()
        val theme = selector.choose(phase, now)
        val on = musicOn && visible && !interrupted
        if (!visible || interrupted) mixer.stop()
        else if (!on || theme == null) mixer.play(null, 0f)
        else if (mayPlay(now)) mixer.play(theme, MatchMusicDirector.gain(theme))
        val moving = mixer.tick(now)
        if (!musicOn && focused && mixer.voices == 0) leaveFocus()
        val blocked = on && theme != null && !focused
        // Keep a timer only while something changes: a steady theme costs no work at all.
        val wait = if (moving) FRAME else if (selector.pending) 250L else if (blocked) RETRY else 0L
        if (wait > 0L && visible) {
            if (ticking) handler.removeCallbacks(tick)
            ticking = true
            handler.postDelayed(tick, wait)
        }
    }

    /** Does not talk over the user's own music, and tells other apps when the game's music begins. */
    @Suppress("DEPRECATION") // The newer request object needs Android 8; the game supports Android 6.
    private fun mayPlay(now: Long): Boolean {
        if (focused) return true
        if (now < retryAt) return false
        val granted = manager == null || !manager.isMusicActive &&
            manager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (granted) focused = true else retryAt = now + RETRY
        return granted
    }

    @Suppress("DEPRECATION")
    private fun leaveFocus() {
        if (focused) manager?.abandonAudioFocus(focusListener)
        focused = false
        interrupted = false
        retryAt = 0L
        mixer.duckForOthers(false)
    }

    private fun stopTicking() { handler.removeCallbacks(tick); ticking = false }

    fun pause() {
        visible = false
        stopTicking()
        mixer.stop()
        leaveFocus()
        pool.autoPause()
    }

    fun resume() {
        if (released) return
        visible = true
        pool.autoResume()
        if (asked) update()
    }

    fun release() {
        released = true
        stopTicking()
        mixer.stop()
        leaveFocus()
        pool.release()
    }
}
