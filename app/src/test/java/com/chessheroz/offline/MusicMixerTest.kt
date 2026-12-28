package com.chessheroz.offline

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class MusicMixerTest {
    private class Fake(val theme: Theme, val startAt: Int) : MusicVoice {
        override var ready = true; override var failed = false
        var started = 0; var released = 0; var level = 0f; var position = startAt
        override fun start() { started++ }
        override fun setVolume(level: Float) { check(released == 0); this.level = level }
        override fun positionMs() = position
        override fun release() { released++ }
    }

    private val all = ArrayList<Fake>()
    private var loading = false
    private val mixer = MusicMixer { theme, at -> Fake(theme, at).also { it.ready = !loading; all.add(it) } }
    private var now = 0L
    private val live get() = all.filter { it.released == 0 }

    /** Runs the 40 ms timer and returns the power (sum of squares) and loudest sum at each step. */
    private fun run(ms: Int, each: () -> Unit = {}): List<Pair<Float, Float>> = (0 until ms / 40).map {
        now += 40
        live.filter { it.started > 0 }.forEach { it.position += 40 }
        each(); mixer.tick(now)
        assertTrue(mixer.voices <= MusicMixer.MAX_VOICES)
        live.map { it.level * it.level }.sum() to live.map { it.level }.sum()
    }

    @Test fun firstThemeFadesInFromSilence() {
        mixer.play(Theme.MENU, .42f); mixer.tick(now)
        assertEquals(0f, all[0].level); run(400); assertTrue(all[0].level in .05f.. .41f); run(1000)
        assertEquals(.42f, all[0].level, .001f); assertFalse(mixer.tick(now))
    }

    @Test fun crossfadeKeepsThePowerAndFreesTheOldPlayer() {
        mixer.play(Theme.GAME, .5f); run(2000); mixer.play(Theme.OPENING, .5f)
        var before = .5f
        val power = run(2000) { assertTrue("no jump", kotlin.math.abs(all[0].level - before) < .03f); before = all[0].level }
        for ((p, _) in power) assertEquals(.25f, p, .012f)
        assertEquals(1, all[0].released); assertEquals(1, mixer.voices); assertEquals(Theme.OPENING, mixer.playing)
    }

    @Test fun repeatingTheRequestNeverRestartsAnything() {
        repeat(500) { mixer.play(Theme.GAME, .43f); run(40) }
        assertEquals(1, all.size); assertEquals(1, all[0].started)
    }

    @Test fun oldThemeGoesOnUntilTheNextOneIsLoaded() {
        mixer.play(Theme.GAME, .43f); run(2000); loading = true; mixer.play(Theme.TENSION, .43f); run(3000)
        assertEquals(.43f, all[0].level, .001f); assertEquals(0, all[1].started)
        all[1].ready = true; run(2000); assertEquals(1, all[0].released); assertEquals(.43f, all[1].level, .001f)
    }

    @Test fun turningBackInTheMiddleReusesTheSamePlayer() {
        mixer.play(Theme.GAME, .43f); run(2000); mixer.play(Theme.TENSION, .62f); run(600); mixer.play(Theme.GAME, .43f); run(3000)
        assertEquals(2, all.size); assertEquals(1, all[0].started); assertEquals(0, all[0].released); assertEquals(1, all[1].released)
    }

    @Test fun gameThemeGoesOnWhereItWasLeftAndTensionStartsAnew() {
        mixer.play(Theme.GAME, .43f); run(5000); mixer.play(Theme.TENSION, .62f); run(5000); val left = all[0].position
        mixer.play(Theme.GAME, .43f); run(5000); assertEquals(left, all[2].startAt)
        mixer.play(Theme.TENSION, .62f); assertEquals(0, all[3].startAt)
    }

    @Test fun wildChangesStayWithinThreePlayersAndNeverClip() {
        // The loudest sample in the files is 0.65 of full scale; see the measurement in the pull request.
        val themes = Theme.entries
        for (i in 0..200) { mixer.play(themes[i * 5 % themes.size], MatchMusicDirector.gain(themes[i * 5 % themes.size])); for ((_, sum) in run(40 + i * 37 % 900)) assertTrue("sum $sum", sum * .65f < .9f) }
        run(3000); assertEquals(1, mixer.voices); assertEquals(all.size - 1, all.sumOf { it.released })
    }

    @Test fun silenceFadesOutAndStopsTheTimer() {
        mixer.play(Theme.TENSION, .62f); run(2000); mixer.play(null, 0f); run(400); assertTrue(all[0].level in .05f.. .6f)
        run(1000); assertEquals(0, mixer.voices); assertFalse(mixer.tick(now))
    }

    @Test fun importantSoundsPushTheMusicBackForAWhile() {
        mixer.play(Theme.GAME, .5f); run(2000); mixer.duck(now, 1000); run(400); assertEquals(.5f * MusicMixer.DUCKED, all[0].level, .005f)
        run(2500); assertEquals(.5f, all[0].level, .002f); assertFalse(mixer.tick(now))
        mixer.duckForOthers(true); run(80); assertEquals(.5f * MusicMixer.DUCKED, all[0].level, .005f)
    }

    @Test fun aBrokenFileLeavesThePresentMusicOnAndIsNotTriedForever() {
        mixer.play(Theme.GAME, .43f); run(2000); loading = true; mixer.play(Theme.BOSS, .68f); all[1].failed = true
        run(3000) { mixer.play(Theme.BOSS, .68f) }
        assertEquals(2, all.size); assertEquals(1, all[1].released); assertEquals(0, all[0].released); assertEquals(.43f, all[0].level, .001f)
        loading = false; mixer.play(Theme.TENSION, .62f); run(2500); assertEquals(Theme.TENSION, mixer.playing)
    }

    @Test fun stopFreesEverythingAtOnceAndRemembersThePlace() {
        mixer.play(Theme.GAME, .43f); run(3000); mixer.play(Theme.BOSS, .68f); run(400); mixer.stop()
        assertEquals(0, mixer.voices); assertTrue(all.all { it.released == 1 })
        mixer.play(Theme.GAME, .43f); assertEquals(all[0].position, all[2].startAt)
    }

    @Test fun aStalledScreenDoesNotTurnAFadeIntoAJump() {
        mixer.play(Theme.GAME, .5f); run(2000); mixer.play(Theme.BOSS, .5f); mixer.tick(now); now += 60_000; mixer.tick(now)
        assertTrue(all[0].level > .45f)
    }

    /** Separate themes have to be separate recordings, not one file at different volumes. */
    @Test fun everyThemeIsADifferentFile() {
        val folder = listOf("src/main/res/raw", "app/src/main/res/raw", System.getProperty("raw.folder").orEmpty()).map { File(it) }.first { File(it, "music_match.ogg").exists() }
        val files = listOf("music_home", "music_opening", "music_match", "music_tension", "music_boss", "music_victory", "music_defeat").map { File(folder, "$it.ogg") }
        assertEquals(Theme.entries.size, files.map { it.readBytes().contentHashCode() }.toSet().size)
        assertEquals(Theme.entries.size, Theme.entries.map { themeFile(it) }.toSet().size)
        for (file in files) { val head = file.readBytes(); assertEquals("OggS", String(head, 0, 4)); assertTrue("${file.name} is too large", head.size < 700_000) }
    }
}
