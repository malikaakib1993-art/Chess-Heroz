package com.chessheroz.offline

import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Plays an online match against the app in the emulator, over the real servers. Only runs in the "Arena"
 * workflow: ARENA_ROOM names the file for the room code.
 */
class OnlinePartnerTest {
    @Test fun hostsARoomAndPlaysTheApp() {
        val file = System.getenv("ARENA_ROOM")
        assumeTrue(file != null)
        val heard = LinkedBlockingQueue<Pair<String, ByteArray>>()
        val link = OnlineLink(null, { topic, data -> heard.add(topic to data) }, {})
        val session = OnlineSession(Profile("PARTNER", true, 1600), link, null, false)
        val engine = ChessEngine()
        fun now() = System.nanoTime() / 1_000_000
        val began = now(); var ticked = 0L; var written = false; var ended = false
        val wanted = 24
        while (!ended && now() - began < 420_000L) {
            if (now() - ticked >= 1_000L) { ticked = now(); session.tick(now()) }
            val match = session.match
            if (match != null && !written) { written = true; File(file!!).writeText(session.code); println("Room ${session.code} on server ${link.server}") }
            val (topic, data) = heard.poll(100, TimeUnit.MILLISECONDS) ?: Pair("", ByteArray(0))
            val events = if (topic.isEmpty()) emptyList() else session.receive(topic, data, now())
            events.forEach { println("${it.kind} ${it.move}") }
            if (events.any { it.kind == OnlineMatch.Kind.RESIGNED || it.kind == OnlineMatch.Kind.FLAGGED }) ended = true
            if (match != null && match.myTurn && !ended) {
                if (match.moves.size >= wanted) { match.resign(); repeat(4) { session.sync(); Thread.sleep(500) }; ended = true } else {
                    val position = match.moves.fold(ChessRules.initial()) { p, name -> ChessRules.apply(p, ChessRules.legal(p).first { ChessRules.uci(it) == name }) }
                    val move = engine.chooseMove(position, 0)
                    if (move == null) ended = true else { assertTrue(match.play(ChessRules.uci(move))); session.sync() }
                }
            }
        }
        val match = session.match
        println("Partner played ${match?.moves?.size} half-moves with ${match?.peer?.name}")
        session.close()
        assertTrue("connected to a server", written)
        assertNotNull("the app joined", match?.peer)
        assertTrue("a real game was played", match!!.moves.size >= 4)
    }
}
