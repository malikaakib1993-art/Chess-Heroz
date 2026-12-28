package com.chessheroz.offline

import kotlin.random.Random

internal class Profile(val name: String, val engine: Boolean, val rating: Int, val avatar: Int = 0)

/**
 * One online match between two phones. Each phone repeats its whole state every second or two, so
 * a lost message or a short break in the connection repairs itself. Every move is checked by both.
 */
internal class OnlineMatch(val host: Boolean, private val me: Profile, private val random: Random = Random.Default) {
    enum class Kind { JOINED, STARTED, MOVE, DRAW_OFFER, DRAWN, RESIGNED, FLAGGED, HELPED, FULL }
    class Event(val kind: Kind, val move: String = "")

    companion object {
        private const val VERSION = "1"
        fun token(random: Random) = (1..8).map { "0123456789abcdef"[random.nextInt(16)] }.joinToString("")
    }

    private val id = token(random)
    private var peerId = ""
    var peer: Profile? = null
        private set
    var game = 0
        private set
    var hostWhite = true
        private set
    val moves = ArrayList<String>()
    private var position = ChessRules.initial()
    private var end = ""
    private var peerEnd = ""
    private var offeredAt = -1
    private var peerOfferedAt = -1
    private var wanted = 1
    /** True while SELENE plays for the person on this phone; the rival is told. */
    var helped = false
    var peerHelped = false
        private set
    private var peerWanted = 1
    var peerClock = ChessClock.START
        private set

    val iAmWhite get() = hostWhite == host
    val myTurn get() = game > 0 && position.white == iAmWhite
    val peerWantsRematch get() = game > 0 && peerWanted > game
    val offeredDraw get() = offeredAt == moves.size && offeredAt >= 0
    val rivalOfferedDraw get() = peerOfferedAt >= 0 && moves.size - peerOfferedAt in 0..1

    fun line(myClockMs: Long): String = listOf(VERSION, id, peerId, if (host) "H" else "G", game, if (hostWhite) 1 else 0,
        me.name, if (me.engine) "E" else if (helped) "S" else "P", me.rating, moves.joinToString(" "), myClockMs, end, offeredAt, wanted, me.avatar).joinToString("|")

    /** Adds a move of this phone; false if it is not this phone's turn or the move is not legal. */
    fun play(move: String): Boolean = myTurn && add(move)

    private fun add(name: String): Boolean {
        val move = ChessRules.legal(position).firstOrNull { ChessRules.uci(it) == name } ?: return false
        position = ChessRules.apply(position, move)
        moves.add(name)
        return true
    }

    fun resign() { if (end.isEmpty()) end = "RESIGN" }
    fun flag() { if (end.isEmpty()) end = "FLAG" }

    /** Offers a draw, or accepts the rival's offer; true means the game is drawn. */
    fun draw(): Boolean {
        offeredAt = moves.size
        if (!rivalOfferedDraw) return false
        end = "DRAW"
        return true
    }

    fun rematch(): Boolean { wanted = game + 1; return begin() }

    private fun begin(): Boolean {
        if (!host || peer == null || wanted != game + 1 || peerWanted != game + 1) return false
        // The first game's colours are drawn by lot, then the sides change.
        start(if (game == 0) random.nextBoolean() else !hostWhite)
        return true
    }

    private fun start(white: Boolean) {
        game++
        hostWhite = white
        moves.clear()
        position = ChessRules.initial()
        end = ""; peerEnd = ""; offeredAt = -1; peerOfferedAt = -1
        peerClock = ChessClock.START
        wanted = game
        peerWanted = game
        helped = false; peerHelped = false
    }

    /** Takes a line from the other phone and tells what it changed. Damaged or foreign lines are ignored. */
    fun receive(line: String): List<Event> {
        val f = line.split("|")
        // The avatar came later, so a line may end before it.
        if (f.size !in 14..15 || f[0] != VERSION || f[1] == id || !f[1].matches(Regex("[0-9a-f]{8}"))) return emptyList()
        if (f[3] !in setOf("H", "G") || (f[3] == "H") == host || f[5] !in setOf("0", "1") || f[7] !in setOf("E", "P", "S")) return emptyList()
        if (peerId.isNotEmpty() && f[1] != peerId) return emptyList()
        if (f[2].isNotEmpty() && f[2] != id) return listOf(Event(Kind.FULL))
        val theirGame = f[4].toIntOrNull()?.takeIf { it in 0..game + 1 } ?: return emptyList()
        val clock = f[10].toLongOrNull()?.takeIf { it in 0..ChessClock.START } ?: return emptyList()
        val offer = f[12].toIntOrNull()?.takeIf { it in -1..512 } ?: return emptyList()
        val want = f[13].toIntOrNull()?.takeIf { it in 1..theirGame + 1 } ?: return emptyList()
        if (f[11] !in setOf("", "RESIGN", "FLAG", "DRAW")) return emptyList()
        val theirs = if (f[9].isEmpty()) emptyList() else f[9].split(" ")
        if (theirs.size > 512 || theirs.any { !it.matches(Regex("[a-h][1-8][a-h][1-8][qrbn]?")) }) return emptyList()
        // The host can have made the first move already when the message about the start was lost.
        if (theirGame == game + 1 && theirs.size > 1) return emptyList()
        var verified = ChessRules.initial()
        for (name in theirs) {
            val legal = ChessRules.legal(verified).firstOrNull { ChessRules.uci(it) == name } ?: return emptyList()
            verified = ChessRules.apply(verified, legal)
        }
        if (offer > theirs.size) return emptyList()
        val events = ArrayList<Event>()
        val cleanName = PlayerEngines.cleanTitle(f[6])
        if (cleanName.isEmpty()) return emptyList()
        val profile = Profile(cleanName, f[7] == "E", (f[8].toIntOrNull() ?: return emptyList()).coerceIn(100, 4000), PlayerCard.avatar(f.getOrNull(14)?.toIntOrNull() ?: 0))
        if (peer == null) { peerId = f[1]; events.add(Event(Kind.JOINED)) }
        peer = profile
        if (!host && theirGame == game + 1) { start(f[5] == "1"); events.add(Event(Kind.STARTED)) }
        if (theirGame == game) peerWanted = maxOf(peerWanted, want.coerceAtMost(game + 1))
        if (host && begin()) { events.add(Event(Kind.STARTED)); return events }
        if (game == 0 || theirGame != game) return events
        val theyAreHelped = f[7] == "S"
        if (theyAreHelped && !peerHelped) events.add(Event(Kind.HELPED))
        peerHelped = theyAreHelped
        if (theirs.size == moves.size + 1 && !myTurn && theirs.subList(0, moves.size) == moves && add(theirs.last())) {
            events.add(Event(Kind.MOVE, theirs.last()))
        }
        if (theirs == moves) peerClock = clock.coerceIn(0L, ChessClock.START)
        if (offer > peerOfferedAt && offer in moves.size - 1..moves.size) { peerOfferedAt = offer; events.add(Event(Kind.DRAW_OFFER)) }
        if (f[11].isNotEmpty() && peerEnd.isEmpty()) {
            when (f[11]) {
                "RESIGN" -> events.add(Event(Kind.RESIGNED))
                "FLAG" -> events.add(Event(Kind.FLAGGED))
                // A draw needs both sides, so it only counts when this phone offered one.
                "DRAW" -> if (offeredAt >= 0) events.add(Event(Kind.DRAWN)) else return events
                else -> return events
            }
            peerEnd = f[11]
        }
        return events
    }
}
