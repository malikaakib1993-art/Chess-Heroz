package com.chessheroz.offline

import kotlin.math.abs
import kotlin.math.max

/** Names the tactical idea behind a move, for on-screen effects only; it never affects play. */
internal object ChessTactics {
    private fun value(piece: Char) = when (piece.lowercaseChar()) { 'p' -> 1; 'n', 'b' -> 3; 'r' -> 5; 'q' -> 9; 'k' -> 100; else -> 0 }
    fun points(piece: Char): Int = if (piece.lowercaseChar() == 'k') 0 else value(piece)

    fun attacksFrom(board: CharArray, from: Int, to: Int): Boolean {
        if (board.size != 64 || from !in 0..63 || to !in 0..63) return false
        val piece = board[from]
        if (piece == ' ' || from == to) return false
        val dr = to / 8 - from / 8
        val dc = to % 8 - from % 8
        val straight = dr == 0 || dc == 0
        val diagonal = abs(dr) == abs(dc)
        return when (piece.lowercaseChar()) {
            'p' -> dr == (if (piece.isUpperCase()) -1 else 1) && abs(dc) == 1
            'n' -> abs(dr * dc) == 2
            'k' -> max(abs(dr), abs(dc)) == 1
            'b' -> diagonal && clear(board, from, to)
            'r' -> straight && clear(board, from, to)
            'q' -> (straight || diagonal) && clear(board, from, to)
            else -> false
        }
    }

    private fun between(from: Int, to: Int): List<Int> {
        val step = (to / 8 - from / 8).compareTo(0) * 8 + (to % 8 - from % 8).compareTo(0)
        val squares = ArrayList<Int>()
        var square = from + step
        while (square != to) { squares.add(square); square += step }
        return squares
    }

    private fun clear(board: CharArray, from: Int, to: Int) = between(from, to).all { board[it] == ' ' }

    /** Returns DOUBLE CHECK, DISCOVERED CHECK, FORK, PIN or null for the move that led to [after]. */
    fun name(move: Move, after: Position): String? {
        val board = after.board
        val mover = board[move.to]
        val white = mover.isUpperCase()
        fun enemy(p: Char) = p != ' ' && p.isUpperCase() != white
        val king = board.indexOf(if (white) 'k' else 'K')
        if (king !in 0..63) return null
        val castling = mover.lowercaseChar() == 'k' && abs(move.to - move.from) == 2
        val checkers = board.indices.filter { board[it] != ' ' && !enemy(board[it]) && attacksFrom(board, it, king) }
        if (checkers.size > 1) return "DOUBLE CHECK"
        if (checkers.size == 1 && checkers[0] != move.to && !castling) return "DISCOVERED CHECK"
        // A fork or pin is only announced when the piece cannot simply be captured.
        if (ChessRules.legal(after).any { it.to == move.to }) return null
        val targets = board.indices.filter { square ->
            enemy(board[square]) && attacksFrom(board, move.to, square) &&
                (value(board[square]) > value(mover) ||
                    value(board[square]) >= 3 && !ChessRules.attacked(after, square, if (white) -1 else 1))
        }
        if (targets.size >= 2) return "FORK"
        val dr = king / 8 - move.to / 8
        val dc = king % 8 - move.to % 8
        val slides = when (mover.lowercaseChar()) { 'b' -> abs(dr) == abs(dc); 'r' -> dr == 0 || dc == 0; 'q' -> abs(dr) == abs(dc) || dr == 0 || dc == 0; else -> false }
        if (slides) {
            val blockers = between(move.to, king).filter { board[it] != ' ' }
            if (blockers.size == 1 && enemy(board[blockers[0]]) && value(board[blockers[0]]) >= 3) return "PIN"
        }
        return null
    }
}
