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
        "BIRD'S OPENING" to "f2f4",
        "RUY LOPEZ EXCHANGE" to "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5c6 d7c6",
        "RUY LOPEZ MARSHALL ATTACK" to "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1 f8e7 f1e1 b7b5 a4b3 e8g8 c2c3 d7d5",
        "SICILIAN ALAPIN" to "e2e4 c7c5 c2c3",
        "SICILIAN CLASSICAL" to "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3",
        "SICILIAN TAIMANOV" to "e2e4 c7c5 g1f3 e7e6 d2d4 c5d4 f3d4 b8c6",
        "SICILIAN SVESHNIKOV" to "e2e4 c7c5 g1f3 b8c6 d2d4 c5d4 f3d4 g8f6 b1c3 e7e5",
        "FRENCH EXCHANGE" to "e2e4 e7e6 d2d4 d7d5 e4d5 e6d5",
        "FRENCH TARRASCH" to "e2e4 e7e6 d2d4 d7d5 b1d2",
        "CARO-KANN CLASSICAL" to "e2e4 c7c6 d2d4 d7d5 b1c3 d5e4 c3e4 c8f5",
        "CARO-KANN PANOV ATTACK" to "e2e4 c7c6 d2d4 d7d5 e4d5 c6d5 c2c4",
        "SCANDINAVIAN MAIN LINE" to "e2e4 d7d5 e4d5 d8d5 b1c3 d5a5",
        "ALEKHINE FOUR PAWNS ATTACK" to "e2e4 g8f6 e4e5 f6d5 d2d4 d7d6 c2c4 d5b6 f2f4",
        "PIRC AUSTRIAN ATTACK" to "e2e4 d7d6 d2d4 g8f6 b1c3 g7g6 f2f4",
        "QUEEN'S GAMBIT ORTHODOX DEFENCE" to "d2d4 d7d5 c2c4 e7e6 b1c3 g8f6 c1g5 f8e7",
        "TARRASCH DEFENCE" to "d2d4 d7d5 c2c4 e7e6 b1c3 c7c5",
        "SEMI-SLAV DEFENCE" to "d2d4 d7d5 c2c4 c7c6 b1c3 g8f6 g1f3 e7e6",
        "SLAV EXCHANGE VARIATION" to "d2d4 d7d5 c2c4 c7c6 c4d5 c6d5",
        "GRUNFELD EXCHANGE VARIATION" to "d2d4 g8f6 c2c4 g7g6 b1c3 d7d5 c4d5 f6d5 e2e4 d5c3 b2c3",
        "KING'S INDIAN CLASSICAL" to "d2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6 g1f3 e8g8 f1e2",
        "KING'S INDIAN SAMISCH" to "d2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6 f2f3",
        "BENKO GAMBIT" to "d2d4 g8f6 c2c4 c7c5 d4d5 b7b5",
        "MODERN BENONI" to "d2d4 g8f6 c2c4 c7c5 d4d5 e7e6 b1c3 e6d5 c4d5 d7d6",
        "DUTCH LENINGRAD" to "d2d4 f7f5 g2g3 g8f6 f1g2 g7g6 g1f3 f8g7",
        "DUTCH STONEWALL" to "d2d4 f7f5 c2c4 e7e6 b1c3 g8f6 g1f3 d7d5",
        "ENGLISH FOUR KNIGHTS" to "c2c4 e7e5 b1c3 g8f6 g1f3 b8c6",
        "ENGLISH BOTVINNIK SYSTEM" to "c2c4 e7e5 g2g3 b8c6 f1g2 g7g6 b1c3 f8g7",
        "RETI KING'S INDIAN ATTACK" to "g1f3 d7d5 g2g3 c7c5 f1g2 b8c6 e1g1 e7e5",
        "NIMZOWITSCH-LARSEN ATTACK" to "b2b3 d7d5 c1b2",
        "POLISH OPENING" to "b2b4",
        "GROB OPENING" to "g2g4",
        "PONZIANI OPENING" to "e2e4 e7e5 g1f3 b8c6 c2c3",
        "VIENNA GAMBIT" to "e2e4 e7e5 b1c3 g8f6 f2f4",
        "SCOTCH GAMBIT" to "e2e4 e7e5 g1f3 b8c6 d2d4 e5d4 f1c4",
        "FOUR KNIGHTS SCOTCH" to "e2e4 e7e5 g1f3 b8c6 b1c3 g8f6 d2d4",
        "KING'S GAMBIT FALKEER COUNTERGAMBIT" to "e2e4 e7e5 f2f4 d7d5",
        "LONDON JOBAVA SYSTEM" to "d2d4 d7d5 b1c3 g8f6 c1f4",
        "TROMPOWSKY ATTACK" to "d2d4 g8f6 c1g5",
        "TORRE ATTACK" to "d2d4 g8f6 g1f3 e7e6 c1g5",
        "COLLE SYSTEM" to "d2d4 d7d5 g1f3 g8f6 e2e3 e7e6 f1d3",
        "VERESOV ATTACK" to "d2d4 d7d5 b1c3 g8f6 c1g5",
        "KING'S PAWN OPENING" to "e2e4",
        "QUEEN'S PAWN OPENING" to "d2d4",
        "QUEEN'S PAWN GAME" to "d2d4 d7d5",
        "LARSEN'S OPENING" to "b2b3",
        "VAN GEET OPENING" to "b1c3",
        "VAN'T KRUIJS OPENING" to "e2e3",
        "KING'S FIANCHETTO" to "g2g3",
        "MODERN DEFENCE" to "e2e4 g7g6",
        "NIMZOWITSCH DEFENCE" to "e2e4 b8c6",
        "OWEN'S DEFENCE" to "e2e4 b7b6",
        "PIRC SETUP" to "e2e4 d7d6",
        "DAMIANO DEFENCE" to "e2e4 e7e5 g1f3 f7f6",
        "LATVIAN GAMBIT" to "e2e4 e7e5 g1f3 f7f5",
        "ELEPHANT GAMBIT" to "e2e4 e7e5 g1f3 d7d5",
        "KNIGHTS OF THE KING'S PAWN" to "e2e4 e7e5 g1f3 b8c6",
        "THREE KNIGHTS GAME" to "e2e4 e7e5 g1f3 b8c6 b1c3",
        "CENTER GAME ACCEPTED" to "e2e4 e7e5 d2d4 e5d4",
        "VIENNA FALKBEER" to "e2e4 e7e5 b1c3 g8f6",
        "BISHOP'S OPENING BERLIN" to "e2e4 e7e5 f1c4 g8f6",
        "SCOTCH GAME ACCEPTED" to "e2e4 e7e5 g1f3 b8c6 d2d4 e5d4 f3d4",
        "SCOTCH SCHMIDT VARIATION" to "e2e4 e7e5 g1f3 b8c6 d2d4 e5d4 f3d4 g8f6",
        "SCOTCH CLASSICAL" to "e2e4 e7e5 g1f3 b8c6 d2d4 e5d4 f3d4 f8c5",
        "FRIED LIVER ATTACK" to "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 f3g5 d7d5 e4d5 f6d5 g5f7",
        "TWO KNIGHTS KNIGHT ATTACK" to "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 f3g5",
        "GIUOCO PIANISSIMO" to "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 d2d3",
        "ITALIAN CLASSICAL" to "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 c2c3",
        "HUNGARIAN DEFENCE" to "e2e4 e7e5 g1f3 b8c6 f1c4 f8e7",
        "SPANISH FOUR KNIGHTS" to "e2e4 e7e5 g1f3 b8c6 b1c3 g8f6 f1b5",
        "PETROV CLASSICAL" to "e2e4 e7e5 g1f3 g8f6 f3e5 d7d6 e5f3 f6e4",
        "STEINITZ DEFENCE" to "e2e4 e7e5 g1f3 b8c6 f1b5 d7d6",
        "CLOSED RUY LOPEZ" to "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1 f8e7",
        "OPEN RUY LOPEZ" to "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1 f6e4",
        "OPEN SICILIAN" to "e2e4 c7c5 g1f3 d7d6 d2d4",
        "OLD SICILIAN" to "e2e4 c7c5 g1f3 b8c6",
        "SICILIAN KAN" to "e2e4 c7c5 g1f3 e7e6 d2d4 c5d4 f3d4 a7a6",
        "SMITH-MORRA GAMBIT" to "e2e4 c7c5 d2d4 c5d4 c2c3",
        "SICILIAN ROSSOLIMO" to "e2e4 c7c5 g1f3 b8c6 f1b5",
        "FRENCH CLASSICAL" to "e2e4 e7e6 d2d4 d7d5 b1c3 g8f6",
        "FRENCH NORMAL VARIATION" to "e2e4 e7e6 d2d4 d7d5",
        "CARO-KANN TWO KNIGHTS" to "e2e4 c7c6 b1c3 d7d5 g1f3",
        "CARO-KANN EXCHANGE" to "e2e4 c7c6 d2d4 d7d5 e4d5 c6d5",
        "SCANDINAVIAN MODERN" to "e2e4 d7d5 e4d5 g8f6",
        "ALEKHINE MODERN" to "e2e4 g8f6 e4e5 f6d5 d2d4 d7d6 g1f3",
        "LONDON SYSTEM INDIAN" to "d2d4 g8f6 c1f4",
        "INDIAN KNIGHTS VARIATION" to "d2d4 g8f6 g1f3",
        "INDIAN NORMAL VARIATION" to "d2d4 g8f6 c2c4",
        "BOGO-INDIAN DEFENCE" to "d2d4 g8f6 c2c4 e7e6 g1f3 f8b4",
        "KING'S INDIAN SETUP" to "d2d4 g8f6 c2c4 g7g6",
        "BUDAPEST GAMBIT" to "d2d4 g8f6 c2c4 e7e5",
        "QUEEN'S PAWN KNIGHT VARIATION" to "d2d4 d7d5 g1f3",
        "QUEEN'S KNIGHT VARIATION" to "d2d4 d7d5 b1c3",
        "ALBIN COUNTERGAMBIT" to "d2d4 d7d5 c2c4 e7e5",
        "CHIGORIN DEFENCE" to "d2d4 d7d5 c2c4 b8c6",
        "QUEEN'S GAMBIT EXCHANGE" to "d2d4 d7d5 c2c4 e7e6 b1c3 g8f6 c4d5 e6d5",
        "ENGLUND GAMBIT" to "d2d4 e7e5",
        "REVERSED SICILIAN" to "c2c4 e7e5",
        "ANGLO-INDIAN DEFENCE" to "c2c4 g8f6",
        "RETI MAIN LINE" to "g1f3 d7d5 c2c4",
    ).map { (name, moves) -> Opening(name, moves.split(" ")) }

    // Longest lines first: opening recognition is on the hot path after every half-move.
    private val bySpecificity = all.sortedByDescending { it.moves.size }
    private val uciPattern = Regex("[a-h][1-8][a-h][1-8][qrbn]?")

    /** The most specific opening whose moves were all played, in order. Malformed input is ignored. */
    fun find(played: List<String>): Opening? {
        if (played.any { !uciPattern.matches(it) }) return null
        return bySpecificity.firstOrNull { line ->
            line.moves.size <= played.size && played.subList(0, line.moves.size) == line.moves
        }
    }

    /** Openings by the position they lead to; the name with the longer line wins. */
    private val byPosition: Map<String, Opening> by lazy { all.sortedBy { it.moves.size }.associateBy { ChessRules.positionKey(position(it)) } }

    /** Longest line in the book, in half-moves. */
    val longest: Int = all.maxOf { it.moves.size }

    /** The opening that has exactly this position, whatever the order of the moves was. */
    fun at(position: Position): Opening? = byPosition[ChessRules.positionKey(position)]

    /**
     * A move from the book for the position on the board, also when it was reached in another order; null outside
     * the book. Joke openings are left to the players.
     */
    fun continuation(position: Position, random: Random = Random.Default): String? {
        val legal = ChessRules.legal(position)
        val known = legal.map { ChessRules.uci(it) to ChessRules.apply(position, it) }.filter { (_, after) -> ChessRules.positionKey(after) in onTheWay }.map { it.first }
        val choice = if (ChessRules.positionKey(position) == start) known.filter { it !in JOKES } else known
        return choice.randomOrNull(random)
    }

    private val start: String by lazy { ChessRules.positionKey(ChessRules.initial()) }
    private val JOKES = setOf("g2g4", "b2b4", "f2f4", "e2e3", "b1c3", "g2g3")

    /** All positions along the lines of the book, but not those of dubious defences. */
    private val onTheWay: Set<String> by lazy {
        val out = HashSet<String>()
        for (opening in all) if (opening.name !in DUBIOUS) opening.moves.fold(ChessRules.initial()) { position, name ->
            ChessRules.apply(position, ChessRules.legal(position).first { ChessRules.uci(it) == name }).also { out.add(ChessRules.positionKey(it)) }
        }
        out
    }
    private val DUBIOUS = setOf("DAMIANO DEFENCE", "LATVIAN GAMBIT", "ELEPHANT GAMBIT", "ENGLUND GAMBIT", "FRIED LIVER ATTACK", "GROB OPENING", "OWEN'S DEFENCE", "KING'S GAMBIT FALKEER COUNTERGAMBIT")

    /** Builds the tables; about a hundred short games, so not on the thread that draws. */
    fun prepare() { byPosition.size; onTheWay.size }

    /**
     * A book reply for the computer, or null outside the book. Lines the player has not unlocked
     * yet are favoured, so every opening in the collection can actually appear.
     */
    fun reply(played: List<String>, unlocked: Set<String>, random: Random = Random.Default): String? {
        if (played.any { !uciPattern.matches(it) }) return null
        val lines = all.filter { it.moves.size > played.size && it.moves.subList(0, played.size) == played }
        if (lines.isEmpty()) return null
        // Several named variations can share the same next move. Pick among moves, not duplicate
        // catalog rows, so adding another name cannot silently skew the engine's opening choice.
        val choices = lines.groupBy { it.moves[played.size] }.map { (move, variants) ->
            move to if (variants.any { it.name !in unlocked }) 4 else 1
        }
        val total = choices.sumOf { it.second }
        var pick = random.nextInt(total)
        choices.forEach { (move, weight) -> pick -= weight; if (pick < 0) return move }
        return null
    }

    /** Notation for a live, possibly unfinished game history. */
    fun notation(played: List<String>): String = notation(Opening("MATCH", played))

    /** Position after the line, used for the preview board. */
    fun position(opening: Opening): Position = opening.moves.fold(ChessRules.initial()) { position, name ->
        ChessRules.apply(position, ChessRules.legal(position).first { ChessRules.uci(it) == name })
    }

    /** The line in standard algebraic notation, such as "1. e4 e5  2. O-O". */
    fun notation(opening: Opening): String {
        var position = ChessRules.initial()
        val out = StringBuilder()
        opening.moves.forEachIndexed { index, name ->
            val legal = ChessRules.legal(position)
            val move = legal.firstOrNull { ChessRules.uci(it) == name }
                ?: throw IllegalArgumentException("Illegal opening move: $name")
            val piece = position.board[move.from].uppercaseChar()
            val capture = position.board[move.to] != ' ' || (piece == 'P' && move.to == position.ep && move.from % 8 != move.to % 8)
            if (index % 2 == 0) out.append(if (index > 0) "  " else "").append(index / 2 + 1).append(". ") else out.append(' ')
            when {
                piece == 'K' && move.to - move.from == 2 -> out.append("O-O")
                piece == 'K' && move.from - move.to == 2 -> out.append("O-O-O")
                else -> {
                    if (piece != 'P') {
                        out.append(piece)
                        val rivals = legal.filter { it.from != move.from && it.to == move.to && position.board[it.from].uppercaseChar() == piece }
                        if (rivals.isNotEmpty()) {
                            val sameFile = rivals.any { it.from % 8 == move.from % 8 }
                            val sameRank = rivals.any { it.from / 8 == move.from / 8 }
                            when {
                                !sameFile -> out.append(('a'.code + move.from % 8).toChar())
                                !sameRank -> out.append(('8'.code - move.from / 8).toChar())
                                else -> out.append(('a'.code + move.from % 8).toChar()).append(('8'.code - move.from / 8).toChar())
                            }
                        }
                    } else if (capture) out.append(name.take(1))
                    if (capture) out.append('x')
                    out.append(name.substring(2, 4))
                    if (move.promotion != ' ') out.append('=').append(move.promotion.uppercaseChar())
                }
            }
            position = ChessRules.apply(position, move)
            if (ChessRules.legal(position).isEmpty() && ChessRules.inCheck(position)) out.append('#')
            else if (ChessRules.inCheck(position)) out.append('+')
        }
        return out.toString()
    }
}
