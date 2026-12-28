package com.chessheroz.offline

/** Who sits on one side of an arena match; [beaten] counts wins against this opponent, [portrait] names a painting,
 * [avatar] is the number of a chosen avatar, and [photo] the own photo, which never leaves for the rival. */
internal class Seat(val kind: Kind, val id: String, val title: String, val rating: Int, val color: Int, val engine: PlayerEngine? = null, val level: Int = 0,
                    val streak: Int = 0, val beaten: Int = 0, val portrait: String = "", val avatar: Int = 0, val photo: String = "") {
    enum class Kind { PERSON, ENGINE, RULER, REMOTE }
}

/** SELENE, the oracle: called once in a match, she plays three moves for the player. */
internal class Helper(private val moves: Int = MOVES) {
    companion object { const val MOVES = 3; const val LEVEL = 2; const val TIME = 2_500L }
    var calls = 1
        private set
    /** Moves she still plays, or 0 while she is away. */
    var left = 0
        private set
    val active get() = left > 0

    fun call(): Boolean {
        if (active || calls == 0) return false
        calls--; left = moves
        return true
    }

    /** One of her moves was played; true when it was the last one. */
    fun played(): Boolean { if (left > 0) left--; return left == 0 }
    fun dismiss() { left = 0 }
}

/** Rules, clocks and result of one arena match. No Android in here, so all of it can be tested. */
internal class ArenaGame {
    enum class End(val text: String) {
        CHECKMATE("Checkmate"), STALEMATE("Stalemate"), DEAD("Not enough pieces to win"), REPETITION("Same position three times"),
        MOVES("Fifty moves without progress"), TIME("Time is over"), RESIGNED("Resignation"), AGREED("Draw agreed"),
        FAILED("The engine failed"), GONE("The rival left")
    }

    var position = ChessRules.initial()
        private set
    val moves = ArrayList<String>()
    val clock = ChessClock()
    var last: Move? = null
        private set
    /** Piece taken by the last move, or a space. */
    var captured = ' '
        private set
    var end: End? = null
        private set
    /** True for White, false for Black, null for a draw or a running game. */
    var winner: Boolean? = null
        private set
    private val seen = HashMap<String, Int>().apply { put(ChessRules.positionKey(ChessRules.initial()), 1) }

    /** Pieces of one side that are gone from the board. */
    fun lost(white: Boolean) = 16 - position.board.count { it != ' ' && it.isUpperCase() == white }

    /** Pieces of one side that were taken, by kind; promoted pawns do not count as taken. */
    fun taken(white: Boolean): Map<Char, Int> {
        val start = linkedMapOf('q' to 1, 'r' to 2, 'b' to 2, 'n' to 2, 'p' to 8)
        val here = start.keys.associateWith { kind -> position.board.count { it == if (white) kind.uppercaseChar() else kind } }
        val promoted = start.entries.sumOf { (kind, count) -> if (kind == 'p') 0 else (here.getValue(kind) - count).coerceAtLeast(0) }
        return start.mapValues { (kind, count) -> (count - here.getValue(kind) - if (kind == 'p') promoted else 0).coerceAtLeast(0) }
    }

    /** Value of the pieces that [white] has lost. */
    fun points(white: Boolean) = taken(white).entries.sumOf { (kind, count) -> count * when (kind) { 'q' -> 9; 'r' -> 5; 'p' -> 1; else -> 3 } }

    /** Plays a legal move written like e7e8q and starts the other clock; false if it is not legal. */
    fun play(name: String, now: Long): Boolean {
        if (end != null) return false
        val move = ChessRules.legal(position).firstOrNull { ChessRules.uci(it) == name } ?: return false
        val before = position
        position = ChessRules.apply(before, move)
        val pawnAside = before.board[move.from].lowercaseChar() == 'p' && move.from % 8 != move.to % 8
        captured = if (pawnAside && before.board[move.to] == ' ') (if (before.white) 'p' else 'P') else before.board[move.to]
        last = move
        moves.add(name)
        val key = ChessRules.positionKey(position)
        val times = (seen[key] ?: 0) + 1
        seen[key] = times
        when {
            ChessRules.legal(position).isEmpty() -> if (ChessRules.inCheck(position)) finish(End.CHECKMATE, before.white, now) else finish(End.STALEMATE, null, now)
            ChessRules.insufficientMaterial(position) -> finish(End.DEAD, null, now)
            times >= 3 -> finish(End.REPETITION, null, now)
            position.half >= 100 -> finish(End.MOVES, null, now)
            else -> clock.run(position.white, now)
        }
        return true
    }

    fun finish(how: End, who: Boolean?, now: Long) {
        if (end != null) return
        clock.stop(now)
        end = how
        winner = who
    }

    /** Ends the game for a side without time; against a bare king that is a draw. */
    fun timeOver(white: Boolean, now: Long) {
        val rivals = position.board.count { it != ' ' && it.isUpperCase() != white }
        finish(End.TIME, if (rivals > 1) !white else null, now)
    }
}
