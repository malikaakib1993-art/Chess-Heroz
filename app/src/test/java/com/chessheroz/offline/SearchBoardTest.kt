package com.chessheroz.offline

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class SearchBoardTest {
    private fun fen(value: String): Position {
        val p = value.split(" ")
        val board = p[0].replace("/", "").map { if (it.isDigit()) " ".repeat(it.digitToInt()) else it.toString() }.joinToString("").toCharArray()
        val rights = "KQkq".foldIndexed(0) { i, acc, c -> if (c in p[2]) acc or (1 shl i) else acc }
        return Position(board, p[1] == "w", rights, if (p[3] == "-") -1 else (8 - p[3][1].digitToInt()) * 8 + (p[3][0] - 'a'), 0, 1)
    }

    private fun legal(board: SearchBoard): List<Int> {
        val list = IntArray(256)
        return list.take(board.moves(list, false)).filter { board.make(it); val ok = !board.illegal(); board.unmake(it); ok }
    }

    private fun perft(board: SearchBoard, depth: Int): Long {
        if (depth == 0) return 1
        var total = 0L
        for (move in legal(board)) { board.make(move); total += perft(board, depth - 1); board.unmake(move) }
        return total
    }

    @Test fun publishedPerftNumbers() {
        for ((position, depth, count) in listOf(
            Triple("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq -", 4, 197_281L),
            Triple("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq -", 4, 4_085_603L),
            Triple("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - -", 5, 674_624L),
            Triple("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq -", 4, 422_333L),
            Triple("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ -", 4, 2_103_487L)
        )) assertEquals(position, count, perft(SearchBoard(fen(position)), depth))
    }

    /** Random games: same legal moves as the rules of the game, and the same key however a position is reached. */
    @Test fun agreesWithTheRulesInRandomGames() {
        for (seed in 0 until 60) {
            val random = Random(seed)
            var position = ChessRules.initial()
            val board = SearchBoard(position)
            for (ply in 0 until 150) {
                val rules = ChessRules.legal(position)
                assertEquals(rules.toSet(), legal(board).map { SearchBoard.decode(it) }.toSet())
                assertEquals(ChessRules.inCheck(position), board.inCheck())
                assertArrayEquals(position.board, board.squares)
                assertEquals(SearchBoard(position).key, board.key)
                val noisy = IntArray(256)
                assertEquals(rules.count { position.board[it.to] != ' ' || it.promotion != ' ' || it.to == position.ep && position.board[it.from].lowercaseChar() == 'p' },
                    noisy.take(board.moves(noisy, true)).count { board.make(it); val ok = !board.illegal(); board.unmake(it); ok })
                if (rules.isEmpty()) break
                val move = rules[random.nextInt(rules.size)]
                position = ChessRules.apply(position, move)
                board.make(SearchBoard.encode(move))
            }
        }
    }

    @Test fun repetitionIsNoticed() {
        val board = SearchBoard(ChessRules.initial())
        fun play(name: String) = board.make(legal(board).first { ChessRules.uci(SearchBoard.decode(it)) == name })
        for (name in listOf("g1f3", "g8f6", "f3g1")) { play(name); assertFalse(board.repeated()) }
        play("f6g8"); assertTrue(board.repeated())
        play("e2e4"); assertFalse(board.repeated())
    }
}
