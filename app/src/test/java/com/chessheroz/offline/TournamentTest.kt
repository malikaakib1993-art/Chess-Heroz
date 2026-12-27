package com.chessheroz.offline

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class TournamentTest {
    private val names = ('A'..'M').map { it.toString() }

    private fun play(t: Tournament, random: Random) {
        var guard = 0
        while (!t.finished) { t.record(t.next!!, listOf("1-0", "0-1", "1/2").random(random), random); check(guard++ < 500) }
    }

    @Test fun leaguePairsEverybodyOnceAndNobodyTwicePerRound() {
        for (count in 2..13) {
            val t = Tournament.create(false, names.take(count), Random(count))
            assertEquals(count * (count - 1) / 2, t.matches.size)
            assertEquals(t.matches.size, t.matches.map { setOf(it.white, it.black) }.toSet().size)
            t.matches.groupBy { it.round }.values.forEach { round -> val all = round.flatMap { listOf(it.white, it.black) }; assertEquals(all.size, all.toSet().size) }
            play(t, Random(count))
            assertEquals(t.matches.size.toFloat(), t.standings().map { it.points }.sum(), .01f)
            assertEquals(t.standings().first().name, t.champion)
        }
    }

    @Test fun cupEndsWithOneChampionForEverySize() {
        for (count in 2..13) for (seed in 0..20) {
            val t = Tournament.create(true, names.take(count), Random(seed))
            play(t, Random(seed))
            assertEquals(count - 1, t.matches.count { it.result != "BYE" })
            assertEquals(t.rounds, t.round)
            assertEquals("FINAL", t.roundTitle(t.round))
            assertTrue(t.champion in names)
        }
    }

    @Test fun cupSaveLoadAcceptsByePairings() {
        val cup = Tournament.create(true, names.take(6), Random(3))
        assertTrue(cup.matches.any { it.result == "BYE" })
        assertEquals(cup.save(), Tournament.load(cup.save())?.save())
    }

    @Test fun drawnCupGameSendsBlackThrough() {
        val t = Tournament.create(true, listOf("A", "B"), Random(1))
        val final = t.next!!
        t.record(final, "1/2")
        assertEquals(final.black, t.champion)
    }

    @Test fun coloursAreDrawnByLot() {
        val white = (0 until 400).count { Tournament.create(true, listOf("YOU", "B"), Random(it)).next!!.white == "YOU" }
        assertTrue("White $white of 400", white in 160..240)
    }

    @Test fun saveAndLoadKeepEverything() {
        for (cup in listOf(true, false)) {
            val t = Tournament.create(cup, names.take(6), Random(3))
            repeat(3) { t.record(t.next!!, "1-0", Random(it)) }
            val copy = Tournament.load(t.save())!!
            assertEquals(t.save(), copy.save())
            assertEquals(t.next!!.white, copy.next!!.white)
        }
        for (bad in listOf("", "CUP", "CUP|A,B|", "CUP|A,B|1,A,C,", "X|A,B|1,A,B,", "CUP|A,B|x,A,B,")) assertNull(bad, Tournament.load(bad))
    }

    @Test fun loadRejectsCorruptPlayerAndMatchData() {
        val invalid = listOf(
            "CUP|A|1,A,A,",
            "CUP|A,A|1,A,A,",
            "CUP|A,B|0,A,B,",
            "CUP|A,B|2,A,B,",
            "CUP|A,B|1,A,C,",
            "CUP|A,B|1,A,B,BYE",
            "CUP|A,B|1,A,A,",
            "CUP|A,B|1,A,B,INVALID",
            "CUP|A,B|1,A,B,;2,A,B,",
            "LEAGUE|A,B|1,A,A,",
            "LEAGUE|A,B|1,A,A,BYE",
            "LEAGUE|A,B,C|1,A,B,;1,A,B,;1,B,C,",
            "LEAGUE|A,B,C|1,A,B,;1,A,C,",
            "CUP|A,B,C,D|1,A,B,;1,A,C,",
            "CUP|A,B,C,D|1,A,B,;1,C,D,;2,A,C,",
            "CUP|A,B,C,D|1,A,B,1-0;1,C,D,0-1;2,A,C,"
        )
        invalid.forEachIndexed { index, value ->
            assertNull("Should reject invalid save #$index: $value", Tournament.load(value))
        }
    }

    @Test fun savedGameSeatsRejectMalformedTimesAndFlags() {
        assertEquals(
            SavedGameSeats("YOU", "QUEEN", 120_000L, 90_000L, true),
            SavedGameSeats.parse("YOU,QUEEN,120000,90000,true")
        )
        listOf(
            "YOU,QUEEN,abc,90000,true",
            "YOU,QUEEN,-1,90000,true",
            "YOU,QUEEN,120000,-1,false",
            "YOU,QUEEN,120000,90000,yes",
            "YOU,QUEEN,120000,90000",
            "YOU,YOU,120000,90000,false",
            ",QUEEN,120000,90000,false"
        ).forEach { assertNull("Should reject: $it", SavedGameSeats.parse(it)) }
    }

    @Test(expected = IllegalArgumentException::class) fun createRejectsPlayerNamesWithSaveDelimiters() {
        Tournament.create(true, listOf("A,ONE", "B"))
    }

    @Test(expected = IllegalArgumentException::class) fun aMatchCannotBeRecordedTwice() {
        val t = Tournament.create(false, names.take(3), Random(1))
        val first = t.next!!
        t.record(first, "1-0"); t.record(first, "1-0")
    }
}
