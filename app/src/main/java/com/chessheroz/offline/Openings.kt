package com.chessheroz.offline

import kotlin.random.Random

/** One named opening; [moves] are UCI moves from the starting position. */
internal class Opening(val name: String, val moves: List<String>) {
    /** Longer lines are harder to reach, so they pay more crowns. */
    val reward: Int = when { moves.size <= 2 -> 10; moves.size <= 5 -> 20; else -> 40 }
}

internal object Openings {
    val all: List<Opening> = listOf(
        "OPEN GAME" to "e2e4 e7e5",
        "KING'S KNIGHT OPENING" to "e2e4 e7e5 g1f3",
        "KING'S GAMBIT" to "e2e4 e7e5 f2f4",
        "KING'S GAMBIT ACCEPTED" to "e2e4 e7e5 f2f4 e5f4",
        "KING'S GAMBIT DECLINED" to "e2e4 e7e5 f2f4 f8c5",
        "VIENNA GAME" to "e2e4 e7e5 b1c3",
        "BISHOP'S OPENING" to "e2e4 e7e5 f1c4",
        "CENTER GAME" to "e2e4 e7e5 d2d4 e5d4 d1d4",
        "DANISH GAMBIT" to "e2e4 e7e5 d2d4 e5d4 c2c3",
        "SCOTCH GAME" to "e2e4 e7e5 g1f3 b8c6 d2d4",
        "ITALIAN GAME" to "e2e4 e7e5 g1f3 b8c6 f1c4",
        "GIUOCO PIANO" to "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5",
        "EVANS GAMBIT" to "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 b2b4",
        "TWO KNIGHTS DEFENCE" to "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6",
        "RUY LOPEZ" to "e2e4 e7e5 g1f3 b8c6 f1b5",
        "MORPHY DEFENCE" to "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6",
        "BERLIN DEFENCE" to "e2e4 e7e5 g1f3 b8c6 f1b5 g8f6",
        "FOUR KNIGHTS GAME" to "e2e4 e7e5 g1f3 b8c6 b1c3 g8f6",
        "PETROV DEFENCE" to "e2e4 e7e5 g1f3 g8f6",
        "PHILIDOR DEFENCE" to "e2e4 e7e5 g1f3 d7d6",
        "FRENCH DEFENCE" to "e2e4 e7e6",
        "FRENCH ADVANCE" to "e2e4 e7e6 d2d4 d7d5 e4e5",
        "WINAWER VARIATION" to "e2e4 e7e6 d2d4 d7d5 b1c3 f8b4",
        "SICILIAN DEFENCE" to "e2e4 c7c5",
        "CLOSED SICILIAN" to "e2e4 c7c5 b1c3",
        "SICILIAN NAJDORF" to "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 a7a6",
        "SICILIAN DRAGON" to "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 g7g6",
        "CARO-KANN DEFENCE" to "e2e4 c7c6",
        "CARO-KANN ADVANCE" to "e2e4 c7c6 d2d4 d7d5 e4e5",
        "SCANDINAVIAN DEFENCE" to "e2e4 d7d5",
        "ALEKHINE DEFENCE" to "e2e4 g8f6",
        "PIRC DEFENCE" to "e2e4 d7d6 d2d4 g8f6 b1c3 g7g6",
        "QUEEN'S GAMBIT" to "d2d4 d7d5 c2c4",
        "QUEEN'S GAMBIT ACCEPTED" to "d2d4 d7d5 c2c4 d5c4",
        "QUEEN'S GAMBIT DECLINED" to "d2d4 d7d5 c2c4 e7e6",
        "SLAV DEFENCE" to "d2d4 d7d5 c2c4 c7c6",
        "LONDON SYSTEM" to "d2d4 d7d5 c1f4",
        "INDIAN DEFENCE" to "d2d4 g8f6",
        "NIMZO-INDIAN DEFENCE" to "d2d4 g8f6 c2c4 e7e6 b1c3 f8b4",
        "QUEEN'S INDIAN DEFENCE" to "d2d4 g8f6 c2c4 e7e6 g1f3 b7b6",
        "KING'S INDIAN DEFENCE" to "d2d4 g8f6 c2c4 g7g6 b1c3 f8g7",
        "GRUNFELD DEFENCE" to "d2d4 g8f6 c2c4 g7g6 b1c3 d7d5",
        "CATALAN OPENING" to "d2d4 g8f6 c2c4 e7e6 g2g3",
        "BENONI DEFENCE" to "d2d4 g8f6 c2c4 c7c5",
        "DUTCH DEFENCE" to "d2d4 f7f5",
        "ENGLISH OPENING" to "c2c4",
        "SYMMETRICAL ENGLISH" to "c2c4 c7c5",
        "RETI OPENING" to "g1f3",
        "BIRD'S OPENING" to "f2f4"
    ).map { (name, moves) -> Opening(name, moves.split(" ")) }

    /** The most specific opening whose moves were all played, in order. */
    fun find(played: List<String>): Opening? =
        all.filter { it.moves.size <= played.size && played.subList(0, it.moves.size) == it.moves }.maxByOrNull { it.moves.size }

    /**
     * A book reply for the computer, or null outside the book. Lines the player has not unlocked
     * yet are favoured, so every opening in the collection can actually appear.
     */
    fun reply(played: List<String>, unlocked: Set<String>, random: Random = Random.Default): String? {
        val lines = all.filter { it.moves.size > played.size && it.moves.subList(0, played.size) == played }
        if (lines.isEmpty()) return null
        val weights = lines.map { if (it.name in unlocked) 1 else 4 }
        var pick = random.nextInt(weights.sum())
        lines.forEachIndexed { index, line -> pick -= weights[index]; if (pick < 0) return line.moves[played.size] }
        return null
    }

    /** Position after the line, used for the preview board. */
    fun position(opening: Opening): Position = opening.moves.fold(ChessRules.initial()) { position, name ->
        ChessRules.apply(position, ChessRules.legal(position).first { ChessRules.uci(it) == name })
    }

    /** The line in ordinary notation, such as "1. e4 e5  2. f4". */
    fun notation(opening: Opening): String {
        var position = ChessRules.initial()
        val out = StringBuilder()
        opening.moves.forEachIndexed { index, name ->
            val move = ChessRules.legal(position).first { ChessRules.uci(it) == name }
            val piece = position.board[move.from].uppercaseChar()
            val capture = position.board[move.to] != ' ' || (piece == 'P' && move.to == position.ep && move.from % 8 != move.to % 8)
            if (index % 2 == 0) out.append(if (index > 0) "  " else "").append(index / 2 + 1).append(". ") else out.append(' ')
            out.append(if (piece == 'P') (if (capture) name.take(1) else "") else piece.toString())
            if (capture) out.append('x')
            out.append(name.substring(2, 4))
            if (move.promotion != ' ') out.append('=').append(move.promotion.uppercaseChar())
            position = ChessRules.apply(position, move)
            if (ChessRules.inCheck(position)) out.append('+')
        }
        return out.toString()
    }
}
