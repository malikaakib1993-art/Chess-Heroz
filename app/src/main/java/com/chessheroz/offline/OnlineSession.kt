package com.chessheroz.offline

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/** Messages between phones by topic; [OnlineLink] is the real one. */
internal interface Wire {
    val connected: Boolean
    /** Number of the server in use; both phones must be on the same one. */
    val server: Int
    fun subscribe(topic: String)
    fun send(topic: String, data: ByteArray)
    fun close()
}

/** Room codes: one letter for the server and five random characters without look-alikes. */
internal object RoomCode {
    private const val LETTERS = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    fun create(server: Int, random: Random): String { require(server in 0..2); return "ABC"[server].toString() + (1..5).map { LETTERS[random.nextInt(LETTERS.length)] }.joinToString("") }
    fun clean(text: String): String? = text.uppercase().filter { it.isLetterOrDigit() }
        .takeIf { code -> code.length == 6 && code[0] in "ABC" && code.drop(1).all { it in LETTERS } }
    fun server(code: String): Int { val clean = clean(code) ?: throw IllegalArgumentException("Invalid room code"); return "ABC".indexOf(clean[0]) }
}

/** Keeps strangers on the public server out of a room: only somebody with the code can read or write. */
internal class RoomSeal(code: String) {
    private val key = SecretKeySpec(hash("obsidian-gambit key $code"), "AES")
    val topic = "obsidian-gambit/1/room/" + hash("obsidian-gambit topic $code").take(12).joinToString("") { "%02x".format(it) }
    private fun hash(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())

    fun close(text: String): ByteArray {
        val nonce = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce))
        return nonce + cipher.doFinal(text.toByteArray())
    }

    fun open(data: ByteArray): String? {
        if (data.size !in 28..20_028) return null
        return try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data, 0, 12))
        String(cipher.doFinal(data, 12, data.size - 12))
        } catch (_: Exception) { null }
    }
}

/**
 * Finds a rival, by room code or among players who search at the same moment, and then carries the match.
 * All calls come from one thread; [tick] is expected about once a second.
 */
internal class OnlineSession(private val me: Profile, private val wire: Wire, joinCode: String?, private val quick: Boolean, private val random: Random = Random.Default) {
    companion object {
        const val LOBBY = "obsidian-gambit/1/lobby"
        private const val PAIR_WAIT = 14_000L
        /** Silence after which the rival counts as gone. */
        const val GONE = 60_000L
        const val AWAY = 9_000L
    }

    private val lobbyId = OnlineMatch.token(random)
    private val hosting = joinCode == null
    var code = joinCode.orEmpty()
        private set
    private var seal: RoomSeal? = null
    var match: OnlineMatch? = null
        private set
    var full = false
        private set
    private var pairedAt = 0L
    private var lastSeekAt = Long.MIN_VALUE
    private var lastHeard = 0L
    /** Time left on this phone's clock, sent along with every message. */
    var myClock: () -> Long = { ChessClock.START }

    val searching get() = quick && match?.peer == null
    fun silence(now: Long) = if (match?.peer == null) 0L else now - lastHeard

    private fun enter(room: String, asHost: Boolean) {
        code = room
        seal = RoomSeal(room).also { wire.subscribe(it.topic) }
        match = OnlineMatch(asHost, me, random)
    }

    fun tick(now: Long) {
        if (!wire.connected) return
        if (match == null) {
            if (quick) {
                wire.subscribe(LOBBY)
                if (lastSeekAt == Long.MIN_VALUE || now - lastSeekAt >= 3_000L) {
                    wire.send(LOBBY, "SEEK $lobbyId".toByteArray())
                    lastSeekAt = now
                }
            } else enter(if (hosting) RoomCode.create(wire.server, random) else code, hosting)
        } else if (quick && match?.peer == null && now - pairedAt > PAIR_WAIT) { match = null; lastSeekAt = Long.MIN_VALUE } // the other one went away
        sync()
    }

    /** Sends this phone's state at once, after a move for example. */
    fun sync() {
        val room = seal ?: return
        val current = match ?: return
        wire.send(room.topic, room.close(current.line(myClock())))
    }

    fun receive(topic: String, data: ByteArray, now: Long): List<OnlineMatch.Event> {
        if (topic == LOBBY) { if (quick && match == null) lobby(String(data), now); return emptyList() }
        val room = seal ?: return emptyList()
        val current = match ?: return emptyList()
        if (topic != room.topic || data.size > 20_000) return emptyList()
        val before = current.moves.size
        val events = current.receive(room.open(data) ?: return emptyList())
        if (events.any { it.kind == OnlineMatch.Kind.FULL }) { full = current.peer == null; return emptyList() }
        lastHeard = now
        if (events.isNotEmpty() && current.moves.size >= before) sync()
        return events
    }

    private fun lobby(text: String, now: Long) {
        val words = text.split(" ")
        if (words.size == 2 && words[0] == "SEEK" && words[1].length == 8 && lobbyId < words[1]) {
            // The smaller number opens the room, so two phones never open one each.
            enter(RoomCode.create(wire.server, random), true)
            pairedAt = now
            wire.send(LOBBY, "PAIR ${words[1]} $code".toByteArray())
        } else if (words.size == 3 && words[0] == "PAIR" && words[1] == lobbyId) {
            val room = RoomCode.clean(words[2]) ?: return
            enter(room, false)
            pairedAt = now
            sync()
        }
    }

    fun close() = wire.close()
}
