package com.chessheroz.offline

import kotlin.random.Random

/** One tournament game. [result] is empty until it is played, then "1-0", "0-1", "1/2" or "BYE". */
internal class Match(val round: Int, val white: String, val black: String, var result: String = "") {
    val played get() = result.isNotEmpty()
    /** In a cup a drawn game sends Black through, so White has to play for a win. */
    fun advances(): String = if (result == "1-0" || result == "BYE") white else black
}

internal class Standing(val name: String, val points: Float, val wins: Int, val draws: Int, val losses: Int, val tiebreak: Float)

/** A league (everybody meets everybody once) or a cup (the loser is out). */
internal class Tournament private constructor(val cup: Boolean, val players: List<String>, val matches: MutableList<Match>) {
    companion object {
        fun create(cup: Boolean, players: List<String>, random: Random = Random.Default): Tournament {
            require(players.size in 2..32 && players.toSet().size == players.size)
            require(players.all { it.isNotBlank() && it.none { ch -> ch in "|,;" } }) {
                "Player names must be non-empty and cannot contain save delimiters"
            }
            val order = players.shuffled(random)
            val tournament = Tournament(cup, players, mutableListOf())
            if (cup) tournament.drawRound(1, order, random) else tournament.matches.addAll(league(order, random))
            return tournament
        }

        /** Circle method: the first player stays, the others rotate. Colours are drawn by lot. */
        private fun league(order: List<String>, random: Random): List<Match> {
            var ring: List<String?> = if (order.size % 2 == 0) order else order + null
            val out = ArrayList<Match>()
            for (round in 1 until ring.size) {
                for (i in 0 until ring.size / 2) {
                    val one = ring[i]; val two = ring[ring.size - 1 - i]
                    if (one != null && two != null) out.add(if (random.nextBoolean()) Match(round, one, two) else Match(round, two, one))
                }
                ring = listOf(ring[0], ring.last()) + ring.subList(1, ring.size - 1)
            }
            return out
        }

        /** Reads what [save] wrote; anything damaged gives null. */
        fun load(text: String): Tournament? = try {
            val parts = text.split("|")
            require(parts.size == 3 && parts[0] in setOf("CUP", "LEAGUE"))
            val players = parts[1].split(",")
            require(players.size in 2..32 && players.toSet().size == players.size)
            require(players.all { it.isNotBlank() && it.none { ch -> ch in "|,;" } })
            val matches = parts[2].split(";").map { line ->
                val f = line.split(",")
                require(f.size == 4)
                val round = f[0].toInt()
                val white = f[1]
                val black = f[2]
                val result = f[3]
                require(round >= 1 && white in players && black in players)
                require(result in setOf("", "1-0", "0-1", "1/2", "BYE"))
                require(if (result == "BYE") white == black else white != black)
                Match(round, white, black, result)
            }
            require(matches.isNotEmpty())
            // A player can appear only once in a round, including a BYE pairing.
            require(matches.groupBy { it.round }.values.all { roundMatches ->
                val participants = roundMatches.flatMap { if (it.result == "BYE") listOf(it.white) else listOf(it.white, it.black) }
                participants.size == participants.toSet().size
            })
            if (parts[0] == "LEAGUE") {
                val expectedPairs = players.size * (players.size - 1) / 2
                val pairs = matches.map { setOf(it.white, it.black) }
                require(matches.none { it.result == "BYE" })
                require(matches.all { it.white != it.black })
                require(matches.size == expectedPairs && pairs.toSet().size == expectedPairs)
                require(matches.flatMap { listOf(it.white, it.black) }.toSet() == players.toSet())
            } else {
                val byRound = matches.groupBy { it.round }
                require(byRound.keys.minOrNull() == 1)
                val firstRoundParticipants = byRound.getValue(1).flatMap {
                    if (it.result == "BYE") listOf(it.white) else listOf(it.white, it.black)
                }.toSet()
                require(firstRoundParticipants == players.toSet())
                require(byRound.keys.sorted().zipWithNext().all { (previous, next) ->
                    val previousMatches = byRound.getValue(previous)
                    val actualNext = byRound.getValue(next).flatMap {
                        if (it.result == "BYE") listOf(it.white) else listOf(it.white, it.black)
                    }.toSet()
                    val expectedNext = previousMatches.map { it.advances() }.toSet()
                    next == previous + 1 && previousMatches.all { it.played } && actualNext == expectedNext
                })
            }
            val maxRound = if (parts[0] == "CUP") 32 - Integer.numberOfLeadingZeros(players.size - 1) else players.size - 1
            require(matches.all { it.round <= maxRound })
            Tournament(parts[0] == "CUP", players, matches.toMutableList())
        } catch (_: RuntimeException) { null }
    }

    fun save(): String = listOf(if (cup) "CUP" else "LEAGUE", players.joinToString(","),
        matches.joinToString(";") { "${it.round},${it.white},${it.black},${it.result}" }).joinToString("|")

    /** The first round gives byes, so that every later round has 2, 4, 8 … players. */
    private fun drawRound(round: Int, order: List<String>, random: Random) {
        var size = 1
        while (size < order.size) size *= 2
        val byes = size - order.size
        for (name in order.take(byes)) matches.add(Match(round, name, name, "BYE"))
        order.drop(byes).chunked(2).forEach { (one, two) -> matches.add(if (random.nextBoolean()) Match(round, one, two) else Match(round, two, one)) }
    }

    val next: Match? get() = matches.firstOrNull { !it.played }
    val finished get() = next == null
    val round get() = next?.round ?: matches.last().round
    val rounds: Int get() {
        if (!cup) return matches.maxOf { it.round }
        var count = 0
        while (1 shl count < players.size) count++
        return count
    }

    fun roundTitle(number: Int): String = if (!cup) "ROUND $number OF $rounds" else when (rounds - number) { 0 -> "FINAL"; 1 -> "SEMI-FINAL"; 2 -> "QUARTER-FINAL"; else -> "ROUND $number" }

    fun record(match: Match, result: String, random: Random = Random.Default) {
        require(match === next && result in setOf("1-0", "0-1", "1/2"))
        match.result = result
        if (cup && finished && round < rounds) drawRound(round + 1, matches.filter { it.round == round }.map { it.advances() }, random)
    }

    val champion: String? get() = if (!finished) null else if (cup) matches.last().advances() else standings().first().name

    /** Points, then the points of beaten opponents plus half of those drawn (Sonneborn-Berger), then wins. */
    fun standings(): List<Standing> {
        fun score(match: Match, name: String) = when { match.result == "1/2" -> .5f; (match.result == "1-0") == (match.white == name) -> 1f; else -> 0f }
        val games = matches.filter { it.played && it.result != "BYE" }
        val points = players.associateWith { name -> games.filter { it.white == name || it.black == name }.map { score(it, name) }.sum() }
        return players.map { name ->
            val own = games.filter { it.white == name || it.black == name }
            val tiebreak = own.map { score(it, name) * points.getValue(if (it.white == name) it.black else it.white) }.sum()
            Standing(name, points.getValue(name), own.count { score(it, name) == 1f }, own.count { score(it, name) == .5f }, own.count { score(it, name) == 0f }, tiebreak)
        }.sortedWith(compareByDescending<Standing> { it.points }.thenByDescending { it.tiebreak }.thenByDescending { it.wins })
    }
}


/** Strict parser for persisted game seats. Empty legacy values are handled by the caller. */
internal data class SavedGameSeats(
    val white: String,
    val black: String,
    val whiteMs: Long,
    val blackMs: Long,
    val inTournament: Boolean
) {
    companion object {
        fun parse(value: String): SavedGameSeats? {
            val fields = value.split(",")
            if (fields.size != 5) return null
            val whiteMs = fields[2].toLongOrNull()?.takeIf { it >= 0L } ?: return null
            val blackMs = fields[3].toLongOrNull()?.takeIf { it >= 0L } ?: return null
            val inTournament = when (fields[4]) {
                "true" -> true
                "false" -> false
                else -> return null
            }
            if (fields[0].isBlank() || fields[1].isBlank() || fields[0] == fields[1]) return null
            return SavedGameSeats(fields[0], fields[1], whiteMs, blackMs, inTournament)
        }
    }
}
