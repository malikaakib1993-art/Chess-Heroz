package com.chessheroz.offline

import java.io.DataInputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class OnlineTest {
    /** Passes messages between phones in one thread; [lose] drops some of them. */
    private class Bus(val lose: (Int) -> Boolean = { false }) {
        val phones = ArrayList<Phone>(); var count = 0
        val queue = ArrayDeque<Triple<Phone, String, ByteArray>>()
        fun flush(now: Long) { while (queue.isNotEmpty()) { val (from, topic, data) = queue.removeFirst(); if (!lose(count++)) for (p in phones.toList()) if (topic in p.topics) p.events += p.session.receive(topic, data, now) } }
        inner class Phone(name: String, code: String?, quick: Boolean, seed: Int) : Wire {
            val topics = HashSet<String>(); override var connected = true; override val server = 0
            val events = ArrayList<OnlineMatch.Event>()
            override fun subscribe(topic: String) { topics.add(topic) }
            override fun send(topic: String, data: ByteArray) { queue.addLast(Triple(this, topic, data)) }
            override fun close() { connected = false; phones.remove(this) }
            val session = OnlineSession(Profile(name, false, 1500), this, code, quick, Random(seed))
            init { phones.add(this) }
            val match get() = session.match!!
        }
    }
    private fun Bus.run(seconds: Int, from: Long = 0) { for (s in 0 until seconds) { phones.toList().forEach { it.session.tick(from + s * 1000L) }; flush(from + s * 1000L) } }

    private fun room(bus: Bus): Pair<Bus.Phone, Bus.Phone> {
        val a = bus.Phone("ANNA", null, false, 1); bus.run(1)
        val b = bus.Phone("BEN", a.session.code, false, 2); bus.run(12)
        assertEquals(1, a.match.game); assertEquals(1, b.match.game)
        assertEquals("BEN", a.match.peer!!.name); assertEquals("ANNA", b.match.peer!!.name)
        assertNotEquals(a.match.iAmWhite, b.match.iAmWhite)
        return a to b
    }

    private fun playAll(bus: Bus, a: Bus.Phone, b: Bus.Phone, moves: List<String>) {
        for (name in moves) {
            val mover = if (a.match.myTurn) a else b; val other = if (mover === a) b else a
            assertFalse(other.match.play(name)); assertTrue(mover.match.play(name)); mover.session.sync()
            var tries = 0
            while (other.match.moves.size < mover.match.moves.size) { bus.run(1); assertTrue(tries++ < 40) }
            assertEquals(mover.match.moves, other.match.moves)
        }
    }

    @Test fun roomCodesValidateServerAndRejectInvalidCreation() {
        assertEquals(0, RoomCode.server("A23456"))
        assertEquals(1, RoomCode.server("B23456"))
        assertEquals(2, RoomCode.server("C23456"))
        for (server in -1..3) if (server !in 0..2) {
            try { RoomCode.create(server, Random(1)); fail("server $server") } catch (_: IllegalArgumentException) { }
        }
        try { RoomCode.server("bad"); fail("invalid room code") } catch (_: IllegalArgumentException) { }
    }

    @Test fun roomGameEvenWhenHalfTheMessagesAreLost() {
        for (seed in 0..5) {
            val r = Random(seed); val bus = Bus { it > 6 && r.nextBoolean() }
            val (a, b) = room(bus)
            playAll(bus, a, b, "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1".split(" "))
            assertEquals(9, (a.events + b.events).count { it.kind == OnlineMatch.Kind.MOVE })
        }
    }

    @Test fun quickMatchLobbySeeksAreThrottledAndRetried() {
        val bus = Bus()
        val phone = bus.Phone("ANNA", null, true, 7)
        phone.session.tick(0L)
        phone.session.tick(1_000L)
        phone.session.tick(2_999L)
        assertEquals(1, bus.queue.count { it.second == OnlineSession.LOBBY })
        phone.session.tick(3_000L)
        assertEquals(2, bus.queue.count { it.second == OnlineSession.LOBBY })
    }

    @Test fun quickMatchPairsTwoAndLeavesTheThirdSearching() {
        for (seed in 0..20) {
            val bus = Bus(); val phones = (0..2).map { bus.Phone("P$it", null, true, seed * 10 + it) }
            bus.run(5)
            val playing = phones.filter { it.session.match?.game == 1 }
            assertEquals("seed $seed", 2, playing.size)
            assertEquals(playing[0].session.code, playing[1].session.code)
        }
    }

    @Test fun aThirdPersonCannotEnterARoom() {
        val bus = Bus(); val (a, b) = room(bus)
        val c = bus.Phone("CARL", a.session.code, false, 9); bus.run(3)
        assertTrue(c.session.full); assertEquals("BEN", a.match.peer!!.name); assertEquals("ANNA", b.match.peer!!.name)
        playAll(bus, a, b, listOf("d2d4", "d7d5"))
    }

    @Test fun endsDrawsAndRematch() {
        val bus = Bus(); val (a, b) = room(bus)
        val white = a.match.iAmWhite
        playAll(bus, a, b, listOf("e2e4"))
        assertFalse(a.match.draw()); a.session.sync(); bus.run(1)
        assertTrue(b.match.rivalOfferedDraw); assertTrue(b.match.draw()); b.session.sync(); bus.run(2)
        assertEquals(1, a.events.count { it.kind == OnlineMatch.Kind.DRAWN })
        a.match.rematch(); a.session.sync(); bus.run(1); assertTrue(b.match.peerWantsRematch); assertEquals(1, b.match.game)
        b.match.rematch(); bus.run(2)
        assertEquals(2, a.match.game); assertEquals(2, b.match.game); assertEquals(!white, a.match.iAmWhite); assertTrue(a.match.moves.isEmpty())
        b.match.resign(); bus.run(3); assertEquals(1, a.events.count { it.kind == OnlineMatch.Kind.RESIGNED })
    }

    @Test fun foreignAndDamagedLinesAreIgnored() {
        val m = OnlineMatch(true, Profile("A", false, 1500), Random(1))
        for (bad in listOf("", "1|2", "1|abcdefgh||G|0|1|X|P|1|e2e4|1||-1|1", "1|0123abcd||G|x|1|X|P|1||1||-1|1")) assertTrue(m.receive(bad).isEmpty())
        val g = "1|0123abcd||G|%d|1|evil|name|P|1||1||-1|1"; assertTrue(m.receive(g.format(0)).isEmpty())
        assertTrue(m.receive("1|0123abcd||G|0|1|<b>x|P|99999||1||-1|1").any { it.kind == OnlineMatch.Kind.STARTED })
        assertEquals("BX", m.peer!!.name); assertEquals(4000, m.peer!!.rating)
        assertTrue(m.receive("1|0123abcd||G|1|1|X|P|1|e2e5|1||-1|1").none { it.kind == OnlineMatch.Kind.MOVE })
        assertTrue("A draw nobody offered", m.receive("1|0123abcd||G|1|1|X|P|1||1|DRAW|-1|1").isEmpty())
        val seal = RoomSeal("A23456"); assertEquals("hi", seal.open(seal.close("hi"))); assertNull(RoomSeal("A23457").open(seal.close("hi"))); assertNull(seal.open(ByteArray(3)))
        assertEquals("A2BCDE", RoomCode.clean(" a2b-cde ")); assertNull(RoomCode.clean("Z2BCDE")); assertNull(RoomCode.clean("A2BCD0"))
    }

    /** Smallest possible MQTT server, to test the real client over a real socket. */
    private class Server : Thread() {
        val socket = ServerSocket(0); val clients = CopyOnWriteArrayList<Pair<Socket, MutableSet<String>>>()
        override fun run() { try { while (true) { val s = socket.accept(); Thread { try { serve(s) } catch (_: Exception) { } }.start() } } catch (_: Exception) { } }
        fun serve(s: Socket) {
            val input = DataInputStream(s.getInputStream()); val me = s to CopyOnWriteArrayList<String>().let { java.util.concurrent.ConcurrentHashMap.newKeySet<String>() as MutableSet<String> }
            while (true) {
                val type = input.readUnsignedByte(); var size = 0; var shift = 0
                do { val b = input.readUnsignedByte(); size = size or (b and 127 shl shift); shift += 7 } while (b and 128 != 0)
                val body = ByteArray(size).also { input.readFully(it) }
                fun text(at: Int) = String(body, at + 2, (body[at].toInt() and 255 shl 8) or (body[at + 1].toInt() and 255))
                when (type and 0xF0) {
                    0x10 -> { assertEquals("MQTT", text(0)); clients.add(me); reply(s, byteArrayOf(0x20, 2, 0, 0)) }
                    0x80 -> { me.second.add(text(2)); reply(s, byteArrayOf(0x90.toByte(), 3, 0, 1, 0)) }
                    0x30 -> { val head = ArrayList<Byte>(); head.add(0x30); var n = size; do { val p = n and 127; n = n shr 7; head.add((if (n > 0) p or 128 else p).toByte()) } while (n > 0)
                        for ((other, topics) in clients) if (text(0) in topics) try { reply(other, head.toByteArray() + body) } catch (_: Exception) { } }
                    0xE0 -> { s.close(); return }
                }
            }
        }
        fun reply(s: Socket, data: ByteArray) = synchronized(s) { s.getOutputStream().write(data); s.getOutputStream().flush() }
    }

    @Test fun onlineMatchRejectsInvalidWireMetadataAndMoveHistory() {
        fun receive(line: String) = OnlineMatch(true, Profile("HOST", false, 1500), Random(1)).receive(line)
        val valid = "1|0123abcd||G|0|1|TEST|P|1500||1000||-1|1"
        assertTrue(receive(valid).any { it.kind == OnlineMatch.Kind.JOINED })
        assertTrue(receive(valid.replace("|G|", "|X|" )).isEmpty())
        assertTrue(receive(valid.replace("|0|1|TEST|", "|0|2|TEST|" )).isEmpty())
        assertTrue(receive(valid.replace("|TEST|P|", "|TEST|X|" )).isEmpty())
        assertTrue(receive(valid.replace("||1000||", "||-1||" )).isEmpty())
        assertTrue(receive(valid.replace("||1000||", "|e2e5|1000||" )).isEmpty())
    }

    @Test fun encryptedRoomPayloadsAreSizeBounded() {
        val seal = RoomSeal("A23456")
        assertNull(seal.open(ByteArray(27)))
        assertNull(seal.open(ByteArray(20_029)))
        val text = "x".repeat(20_000)
        assertEquals(text, seal.open(seal.close(text)))
    }

    @Test fun realClientConnectsTalksAndReconnects() {
        val server = Server().apply { isDaemon = true; start() }
        val got = CopyOnWriteArrayList<String>()
        fun link(on: (String, ByteArray) -> Unit) = OnlineLink(null, on, {}, listOf("dead" to 1, "localhost" to server.socket.localPort)) { host, port -> if (host == "dead") throw java.io.IOException("down") else Socket(host, port) }
        fun wait(what: String, ok: () -> Boolean) { val end = System.nanoTime() + 15_000_000_000; while (!ok()) { assertTrue(what, System.nanoTime() < end); Thread.sleep(10) } }
        val a = link { _, d -> got.add(String(d)) }; val b = link { _, _ -> }
        a.subscribe("t"); wait("connected") { a.connected && b.connected }
        assertEquals("skips the dead server", 1, a.server)
        wait("message") { b.send("t", "hello".toByteArray()); Thread.sleep(50); "hello" in got }
        val long = "x".repeat(5000); b.send("t", long.toByteArray()); wait("long message") { long in got }
        server.clients.toList().forEach { it.first.close() }; server.clients.clear()
        wait("reconnected") { server.clients.size == 2 && a.connected && b.connected }
        wait("message after reconnect") { b.send("t", "again".toByteArray()); Thread.sleep(50); "again" in got }
        a.close(); b.close(); server.socket.close()
    }

    @Test fun rivalIsToldWhenTheOracleHelps() {
        val bus = Bus(); val (a, b) = room(bus)
        b.events.clear()
        a.match.helped = true; a.session.sync(); bus.run(3)
        assertEquals("told once, although the state is repeated", 1, b.events.count { it.kind == OnlineMatch.Kind.HELPED })
        assertTrue(b.match.peerHelped); assertFalse(a.match.peerHelped)
        a.match.helped = false; a.session.sync(); bus.run(1)
        assertFalse(b.match.peerHelped)
    }

    @Test fun matchStartsAlthoughTheFirstMessageAboutItIsLost() {
        // The host starts and moves at once; the guest hears of both in one message.
        for (seed in 1..40) {
            val host = OnlineMatch(true, Profile("ANNA", false, 1500), Random(seed)); val guest = OnlineMatch(false, Profile("BEN", false, 1500), Random(seed + 100))
            guest.receive(host.line(ChessClock.START)); host.receive(guest.line(ChessClock.START))
            assertEquals(1, host.game)
            if (!host.iAmWhite) continue
            assertTrue(host.play("e2e4"))
            val events = guest.receive(host.line(ChessClock.START)).map { it.kind }
            assertEquals(listOf(OnlineMatch.Kind.STARTED, OnlineMatch.Kind.MOVE), events); assertEquals(listOf("e2e4"), guest.moves)
            return
        }
        fail("no game with the host as White")
    }

    @Test fun theAvatarTravelsToTheRival() {
        val host = OnlineMatch(true, Profile("ANNA", false, 1500, 11), Random(1)); val guest = OnlineMatch(false, Profile("BEN", false, 1500), Random(2))
        guest.receive(host.line(1_000L)); host.receive(guest.line(1_000L))
        assertEquals(11, guest.peer?.avatar); assertEquals(0, host.peer?.avatar)
        val old = OnlineMatch(true, Profile("OLD", false, 1500), Random(3))
        val late = OnlineMatch(false, Profile("NEW", false, 1500, 5), Random(4)); val line = late.line(1_000L)
        old.receive(line.substringBeforeLast('|')); assertEquals("a line without an avatar is fine", "NEW", old.peer?.name); assertEquals(0, old.peer?.avatar)
        val odd = OnlineMatch(true, Profile("ODD", false, 1500), Random(5)); odd.receive(line.substringBeforeLast('|') + "|99"); assertEquals(0, odd.peer?.avatar)
    }
}
