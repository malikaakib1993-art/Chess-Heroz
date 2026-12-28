package com.chessheroz.offline

import android.content.SharedPreferences
import java.util.UUID

/** Points for the weekly ranking. A week begins on Monday at 00:00 UTC, for everybody at the same moment. */
internal object Ranking {
    private const val DAY = 86_400_000L
    const val SHOWN = 30
    /** Shorter matches count only if they end with mate, so that nobody collects points from rivals who leave at once. */
    const val SHORTEST = 10

    /** The Monday of the week, in days since 1970. */
    fun week(time: Long): Int { val day = Math.floorDiv(time, DAY).toInt(); return day - Math.floorMod(day - 4, 7) }
    fun ends(week: Int): Long = (week + 7) * DAY

    fun remaining(week: Int, time: Long): String {
        val minutes = ((ends(week) - time) / 60_000L).coerceAtLeast(0L)
        return when { minutes >= 1_440 -> "${minutes / 1_440} d ${minutes / 60 % 24} h"; minutes >= 60 -> "${minutes / 60} h ${minutes % 60} min"; else -> "$minutes min" }
    }

    /** Points of a player for one match: people are worth most, then the computer by its level. */
    fun points(score: Double, rival: Seat): Int {
        val win = when (rival.kind) { Seat.Kind.REMOTE -> 5; Seat.Kind.RULER -> rival.level + 1; else -> 0 }
        return when { score == 1.0 -> win; score == .5 -> win / 2; else -> 0 }
    }

    /** Whether a match counts at all: the player moves the pieces himself, and it was a real game. */
    fun counts(player: Seat, rival: Seat, moves: Int, mate: Boolean) =
        player.kind == Seat.Kind.PERSON && (rival.kind == Seat.Kind.REMOTE || rival.kind == Seat.Kind.RULER) && (mate || moves >= SHORTEST)

    /** Crowns for the place in a finished week. */
    fun prize(place: Int): Int = when { place < 1 -> 0; place == 1 -> 500; place == 2 -> 300; place == 3 -> 200; place <= 10 -> 100; else -> 0 }

    fun name(text: String?): String = if (text.isNullOrBlank() || text.none { it.isLetterOrDigit() }) "PLAYER" else PlayerEngines.cleanTitle(text)

    /** Results of some matches in one week. */
    data class Results(val week: Int, val points: Int = 0, val wins: Int = 0, val draws: Int = 0, val losses: Int = 0) {
        val games get() = wins + draws + losses
        operator fun plus(o: Results) = copy(points = points + o.points, wins = wins + o.wins, draws = draws + o.draws, losses = losses + o.losses)
        fun save() = "$week,$points,$wins,$draws,$losses"
        companion object {
            fun load(text: String): Results? {
                val n = text.split(",").map { it.toIntOrNull() ?: return null }
                return if (n.size == 5 && n.all { it >= 0 }) Results(n[0], n[1], n[2], n[3], n[4]) else null
            }
        }
    }

    /** One line of the ranking; [last] names the newest batch of results in it. */
    data class Row(val uid: String, val name: String, val results: Results, val last: String = "", val avatar: Int = 0)

    /** Places of rows that are sorted by points; the same points give the same place. */
    fun places(rows: List<Row>): List<Int> = rows.map { row -> 1 + rows.count { it.results.points > row.results.points } }

    // Results wait on the phone until the server has them. A batch on its way keeps its name, so that
    // it is never counted twice, even if the answer of the server gets lost.
    private const val WAITING = "rank_waiting"
    private const val SENDING = "rank_sending"

    @Synchronized fun add(p: SharedPreferences, result: Results) {
        val old = Results.load(p.getString(WAITING, "").orEmpty())
        p.edit().putString(WAITING, (if (old?.week == result.week) old + result else result).save()).commit()
    }

    /** The batch to send now, with its name, or null; results of a week that is over are dropped. */
    @Synchronized fun next(p: SharedPreferences, week: Int): Pair<String, Results>? {
        val parts = p.getString(SENDING, "").orEmpty().split(";")
        val sending = if (parts.size == 2) Results.load(parts[1]) else null
        if (sending?.week == week) return parts[0] to sending
        val waiting = Results.load(p.getString(WAITING, "").orEmpty())?.takeIf { it.week == week }
        val edit = p.edit().remove(SENDING).remove(WAITING)
        val id = UUID.randomUUID().toString()
        if (waiting != null) edit.putString(SENDING, "$id;${waiting.save()}")
        edit.commit()
        return waiting?.let { id to it }
    }

    @Synchronized fun sent(p: SharedPreferences) { p.edit().remove(SENDING).commit() }
    fun waits(p: SharedPreferences) = p.getString(SENDING, "").orEmpty().isNotEmpty() || p.getString(WAITING, "").orEmpty().isNotEmpty()

    /** What the screen shows for one week. [place] is 0 without a result of the own. */
    class Board(val week: Int, val rows: List<Row>, val mine: Row?, val place: Int, val time: Long)
}
