package com.chessheroz.offline

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class RankingTest {
    private val day = 86_400_000L
    private fun seat(kind: Seat.Kind, level: Int = 0) = Seat(kind, "X", "X", 1500, 0, level = level)

    @Test fun weeksBeginOnMonday() {
        // Monday, 28 December 2026 is day 20815.
        val monday = 20_815L * day
        assertEquals(20_815, Ranking.week(monday)); assertEquals(20_815, Ranking.week(monday + 7 * day - 1))
        assertEquals(20_808, Ranking.week(monday - 1)); assertEquals(20_822, Ranking.week(monday + 7 * day))
        assertEquals("6 d 23 h", Ranking.remaining(20_815, monday + 1)); assertEquals("1 h 5 min", Ranking.remaining(20_815, monday + 7 * day - 65 * 60_000L))
        assertEquals("0 min", Ranking.remaining(20_815, monday + 9 * day))
    }

    @Test fun pointsGrowWithTheRival() {
        val person = seat(Seat.Kind.REMOTE)
        assertEquals(listOf(5, 2, 0), listOf(1.0, .5, .0).map { Ranking.points(it, person) })
        assertEquals(listOf(1, 2, 3), (0..2).map { Ranking.points(1.0, seat(Seat.Kind.RULER, it)) })
        assertEquals(listOf(0, 1, 1), (0..2).map { Ranking.points(.5, seat(Seat.Kind.RULER, it)) })
        // The rules of the server allow five for a win and two for a draw at most.
        assertTrue(Ranking.points(1.0, person) <= 5 && Ranking.points(.5, person) <= 2)
    }

    @Test fun onlyRealMatchesOfPeopleCount() {
        val me = seat(Seat.Kind.PERSON); val lyra = seat(Seat.Kind.RULER); val rival = seat(Seat.Kind.REMOTE); val engine = seat(Seat.Kind.ENGINE)
        assertTrue(Ranking.counts(me, lyra, 30, false)); assertTrue(Ranking.counts(me, rival, 4, true))
        assertFalse("the rival left at once", Ranking.counts(me, rival, 3, false))
        assertFalse("an engine plays", Ranking.counts(engine, rival, 30, true)); assertFalse("own engine as a victim", Ranking.counts(me, engine, 30, true))
        assertFalse(Ranking.counts(lyra, me, 30, true))
    }

    @Test fun samePointsShareAPlace() {
        val rows = listOf(9, 7, 7, 2).map { Ranking.Row("$it", "A", Ranking.Results(1, it)) }
        assertEquals(listOf(1, 2, 2, 4), Ranking.places(rows))
        assertEquals(listOf(0, 500, 300, 200, 100, 100, 0), listOf(0, 1, 2, 3, 4, 10, 11).map { Ranking.prize(it) })
        assertEquals("PLAYER", Ranking.name(" ")); assertEquals("PLAYER", Ranking.name("*?")); assertEquals("AAKIB", Ranking.name("aakib!"))
    }

    @Test fun theServerKeepsAnHonestRanking() {
        val address = System.getenv("FIREBASE_TEST"); assumeTrue(address != null)
        val server = AccountServer(AccountConfig("demo-obsidian", "KEY", "web.id", address!!))
        val number = System.nanoTime()
        fun person(id: String) = server.signIn(Provider.GOOGLE, """{"sub":"$id$number","email":"$id$number@example.com","name":"T","email_verified":true}""")
        fun refused(what: String, action: () -> Unit) = try { action(); fail("$what was accepted") } catch (e: AccountException) { assertEquals(what, "PERMISSION_DENIED", e.code) }
        val week = Ranking.week(System.currentTimeMillis())
        fun results(points: Int, wins: Int, draws: Int = 0, losses: Int = 0, at: Int = week) = Ranking.Results(at, points, wins, draws, losses)
        val a = person("a"); val b = person("b"); val c = person("c")

        server.rank(a, "ANNA", "one", results(7, 1, 1)); server.rank(a, "ANNA", "one", results(7, 1, 1))
        server.rank(b, "BEN", "x", results(10, 2))
        val board = server.board(a, week)
        assertEquals("a batch counts once", results(7, 1, 1), board.mine!!.results)
        assertTrue(board.rows.indexOfFirst { it.uid == b.uid } < board.rows.indexOfFirst { it.uid == a.uid })
        assertTrue("guests may look", server.board(null, week).rows.any { it.uid == a.uid })

        refused("points without wins") { server.rank(c, "CARL", "y", results(50, 1)) }
        refused("last week") { server.rank(c, "CARL", "y", results(5, 1, at = week - 7)) }
        refused("next week") { server.rank(c, "CARL", "y", results(5, 1, at = week + 7)) }
        refused("no real week") { server.rank(c, "CARL", "y", results(5, 1, at = week + 1)) }
        refused("a hundred wins at once") { server.rank(c, "CARL", "y", results(1_000, 200)) }
        refused("many matches in a second") { server.rank(a, "ANNA", "two", results(50, 10)) }
        refused("a strange name") { server.rank(c, "<B>", "y", results(5, 1)) }
        refused("somebody else's line") { server.rank(Session(b.uid, c.refresh, "Google", ""), "BEN", "z", results(5, 1)) }

        server.rename(a, "ANNABEL", week, 12); assertEquals("ANNABEL", server.board(a, week).mine!!.name); assertEquals(12, server.board(null, week).rows.first { it.uid == a.uid }.avatar)
        server.rank(a, "ANNABEL", "one", results(7, 1, 1), 12); assertEquals("a new avatar does not make a batch count again", 7, server.board(a, week).mine!!.results.points)
        val real = person("r"); server.rank(real, "REAL", java.util.UUID.randomUUID().toString(), results(5, 1), 12); server.delete(real, setOf(week))
        server.report(c, board.rows.first { it.uid == b.uid }); server.report(c, board.rows.first { it.uid == b.uid })

        // More players than the list shows: the own place is counted.
        val crowd = (1..Ranking.SHOWN + 1).map { person("p$it").also { p -> server.rank(p, "P$it", "n", results(100, 20)) } }
        val low = server.board(a, week)
        assertEquals(Ranking.SHOWN, low.rows.size); assertTrue(low.rows.none { it.uid == a.uid })
        assertTrue("place ${low.place}", low.place >= crowd.size + 2); assertEquals("ANNABEL", low.mine!!.name)

        server.sync(b, Progress(saved = 1L, weeks = setOf(week)), false); server.delete(b)
        crowd.forEach { server.delete(it, setOf(week)) }
        assertTrue("nothing is left after deleting", server.board(null, week).rows.none { it.uid == b.uid || it.name.startsWith("P") })
        server.delete(a, setOf(week))
    }
}
