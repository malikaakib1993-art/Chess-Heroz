package com.chessheroz.offline

import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Plays an online match against the app in the emulator, over the real servers. Only runs in the "Arena"
 * workflow: ARENA_ROOM names the file for the room code.
 */
class OnlinePartnerTest {
    private fun dial(host: String, port: Int): Socket {
        val socket = SSLSocketFactory.getDefault().createSocket() as SSLSocket
        socket.connect(InetSocketAddress(host, port), 8_000)
        socket.soTimeout = 8_000
        socket.sslParameters = socket.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS"; serverNames = listOf(SNIHostName(host)) }
        socket.startHandshake()
        return socket
    }

    @Test fun hostsARoomAndPlaysTheApp() {
        val file = System.getenv("ARENA_ROOM")
        assumeTrue(file != null)
        val heard = LinkedBlockingQueue<Pair<String, ByteArray>>()
        // The default name check of a desktop Java refuses everything, so the check is part of the handshake here.
        val link = OnlineLink(null, { topic, data -> heard.add(topic to data) }, {}) { host, port -> dial(host, port) }
        val session = OnlineSession(Profile("PARTNER", true, 1600), link, null, false)
        val engine = ChessEngine()
        fun now() = System.nanoTime() / 1_000_000
        val began = now(); var ticked = 0L; var written = false; var told = ""; var ended = false
        val wanted = 24
        while (!ended && now() - began < 420_000L) {
            if (now() - ticked >= 1_000L) { ticked = now(); session.tick(now()); if (link.trouble != told) { told = link.trouble; println("Trouble: $told") } }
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

    /** Is found by PLAY, answers the moves of a person, accepts a draw and a rematch, and resigns the second game. */
    @Test fun isFoundByQuickMatch() {
        val file = System.getenv("ARENA_QUICK")
        assumeTrue(file != null)
        val heard = LinkedBlockingQueue<Pair<String, ByteArray>>()
        val link = OnlineLink(0, { topic, data -> heard.add(topic to data) }, {}) { host, port -> dial(host, port) }
        val session = OnlineSession(Profile("PARTNER", false, 1600), link, null, true)
        val engine = ChessEngine()
        fun now() = System.nanoTime() / 1_000_000
        val began = now(); var ticked = 0L; var ready = false; var drawn = false; var resignAt = 0L; var done = false
        while (!done && now() - began < 400_000L) {
            if (now() - ticked >= 1_000L) { ticked = now(); session.tick(now()) }
            if (link.connected && !ready) { ready = true; File(file!!).writeText("ready") }
            val (topic, data) = heard.poll(100, TimeUnit.MILLISECONDS) ?: Pair("", ByteArray(0))
            val events = if (topic.isEmpty()) emptyList() else session.receive(topic, data, now())
            events.forEach { println("${it.kind} ${it.move}") }
            val match = session.match ?: continue
            if (events.any { it.kind == OnlineMatch.Kind.DRAW_OFFER }) { drawn = match.draw(); session.sync(); println("draw accepted $drawn") }
            if (drawn && match.game == 1 && match.peerWantsRematch) { match.rematch(); session.sync() }
            if (match.game == 2 && resignAt == 0L) resignAt = now() + 9_000L
            if (resignAt > 0L && now() > resignAt) { match.resign(); repeat(5) { session.sync(); Thread.sleep(500) }; done = true }
            if (match.myTurn && !drawn) {
                val position = match.moves.fold(ChessRules.initial()) { p, name -> ChessRules.apply(p, ChessRules.legal(p).first { ChessRules.uci(it) == name }) }
                engine.chooseMove(position, 0)?.let { match.play(ChessRules.uci(it)); session.sync() }
            }
        }
        session.close()
        assertTrue("draw", drawn); assertTrue("second game", done)
    }
}
