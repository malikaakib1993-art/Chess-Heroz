package com.chessheroz.offline

import kotlin.random.Random

/**
 * Board for the engine's search: moves are played and taken back on one board instead of copying it.
 * [ChessRules] stays the reference for the game itself; tests compare the two position by position.
 *
 * A move is one Int: from, to shl 6, promotion shl 12 (0 none, 1 queen, 2 rook, 3 bishop, 4 knight).
 */
internal class SearchBoard(position: Position) {
    companion object {
        const val PROMOTIONS = " QRBN"
        private const val PIECES = "PNBRQKpnbrqk"
        private val random = Random(20261228)
        private val pieceKeys = Array(12) { LongArray(64) { random.nextLong() } }
        private val castleKeys = LongArray(16) { random.nextLong() }
        private val epKeys = LongArray(8) { random.nextLong() }
        private val sideKey = random.nextLong()
        private val pieceIndex = IntArray(128) { PIECES.indexOf(it.toChar()) }
        /** Castling rights that survive a move from or to a square. */
        private val rightsKept = IntArray(64) { 15 }.also { it[60] = 12; it[63] = 14; it[56] = 13; it[4] = 3; it[7] = 11; it[0] = 7 }

        private fun steps(square: Int, vararg jumps: Int): IntArray {
            val out = ArrayList<Int>()
            for (i in jumps.indices step 2) {
                val r = square / 8 + jumps[i]; val c = square % 8 + jumps[i + 1]
                if (r in 0..7 && c in 0..7) out.add(r * 8 + c)
            }
            return out.toIntArray()
        }
        private fun ray(square: Int, dr: Int, dc: Int): IntArray {
            val out = ArrayList<Int>()
            var r = square / 8 + dr; var c = square % 8 + dc
            while (r in 0..7 && c in 0..7) { out.add(r * 8 + c); r += dr; c += dc }
            return out.toIntArray()
        }
        private val knight = Array(64) { steps(it, -2, -1, -2, 1, -1, -2, -1, 2, 1, -2, 1, 2, 2, -1, 2, 1) }
        private val king = Array(64) { steps(it, -1, -1, -1, 0, -1, 1, 0, -1, 0, 1, 1, -1, 1, 0, 1, 1) }
        /** Rays 0..3 are diagonal, 4..7 straight. */
        private val rays = Array(64) { s -> arrayOf(ray(s, -1, -1), ray(s, -1, 1), ray(s, 1, -1), ray(s, 1, 1), ray(s, -1, 0), ray(s, 1, 0), ray(s, 0, -1), ray(s, 0, 1)) }

        fun origin(move: Int) = move and 63
        fun target(move: Int) = move shr 6 and 63
        fun promotion(move: Int) = move shr 12
        fun encode(move: Move) = move.from or (move.to shl 6) or ((if (move.promotion == ' ') 0 else PROMOTIONS.indexOf(move.promotion)) shl 12)
        fun decode(move: Int) = Move(origin(move), target(move), PROMOTIONS[promotion(move)])
    }

    val squares: CharArray = position.board.copyOf()
    var white = position.white
        private set
    private var castle = position.castle
    var ep = position.ep
        private set
    var half = position.half
        private set
    var key = 0L
        private set
    private var whiteKing = squares.indexOf('K')
    private var blackKing = squares.indexOf('k')

    // What a move destroys, by depth.
    private var depth = 0
    private val oldKeys = LongArray(512)
    private val oldState = IntArray(512)
    private val oldTaken = CharArray(512)

    init {
        for (i in 0..63) if (squares[i] != ' ') key = key xor pieceKeys[pieceIndex[squares[i].code]][i]
        key = key xor castleKeys[castle] xor epKey()
        if (!white) key = key xor sideKey
    }

    /** En passant only makes a position different when a pawn stands ready to capture. */
    private fun epKey(): Long {
        if (ep < 0) return 0L
        val row = ep + if (white) 8 else -8
        val pawn = if (white) 'P' else 'p'
        return if (ep % 8 > 0 && squares[row - 1] == pawn || ep % 8 < 7 && squares[row + 1] == pawn) epKeys[ep % 8] else 0L
    }

    private fun put(square: Int, piece: Char) { squares[square] = piece; key = key xor pieceKeys[pieceIndex[piece.code]][square] }
    private fun lift(square: Int) { key = key xor pieceKeys[pieceIndex[squares[square].code]][square]; squares[square] = ' ' }

    fun make(move: Int) {
        val from = origin(move); val to = target(move)
        val piece = squares[from]
        val pawn = piece == 'P' || piece == 'p'
        oldKeys[depth] = key
        oldState[depth] = castle or (ep + 1 shl 4) or (half shl 11)
        key = key xor castleKeys[castle] xor epKey()
        var taken = squares[to]
        if (taken != ' ') lift(to) else if (pawn && to == ep) { val behind = to + if (white) 8 else -8; taken = squares[behind]; lift(behind) }
        oldTaken[depth++] = taken
        lift(from)
        val promoted = promotion(move)
        put(to, if (promoted == 0) piece else if (white) PROMOTIONS[promoted] else PROMOTIONS[promoted].lowercaseChar())
        if (piece == 'K') whiteKing = to else if (piece == 'k') blackKing = to
        if ((piece == 'K' || piece == 'k') && (to - from == 2 || from - to == 2)) {
            val rook = squares[if (to > from) to + 1 else to - 2]
            lift(if (to > from) to + 1 else to - 2)
            put(if (to > from) to - 1 else to + 1, rook)
        }
        castle = castle and rightsKept[from] and rightsKept[to]
        half = if (pawn || taken != ' ') 0 else half + 1
        ep = if (pawn && (to - from == 16 || from - to == 16)) (from + to) / 2 else -1
        white = !white
        key = key xor castleKeys[castle] xor epKey() xor sideKey
    }

    fun unmake(move: Int) {
        val from = origin(move); val to = target(move)
        white = !white
        val state = oldState[--depth]
        castle = state and 15; ep = (state shr 4 and 127) - 1; half = state shr 11
        val piece = if (promotion(move) != 0) (if (white) 'P' else 'p') else squares[to]
        val taken = oldTaken[depth]
        squares[from] = piece
        squares[to] = ' '
        if (taken != ' ') squares[if ((piece == 'P' || piece == 'p') && to == ep) to + (if (white) 8 else -8) else to] = taken
        if (piece == 'K') whiteKing = from else if (piece == 'k') blackKing = from
        if ((piece == 'K' || piece == 'k') && (to - from == 2 || from - to == 2)) {
            val right = to > from
            squares[if (right) to + 1 else to - 2] = squares[if (right) to - 1 else to + 1]
            squares[if (right) to - 1 else to + 1] = ' '
        }
        key = oldKeys[depth]
    }

    /** Gives the turn away, to see whether a position is good enough even then. */
    fun makeNull() {
        oldKeys[depth] = key
        oldState[depth] = castle or (ep + 1 shl 4) or (half shl 11)
        oldTaken[depth++] = ' '
        key = key xor epKey() xor sideKey
        ep = -1; half++
        white = !white
    }

    fun unmakeNull() {
        white = !white
        val state = oldState[--depth]
        ep = (state shr 4 and 127) - 1; half = state shr 11
        key = oldKeys[depth]
    }

    /** Has this position been on the board since the last capture or pawn move of the searched line? */
    fun repeated(): Boolean {
        var i = depth - 2
        val end = maxOf(0, depth - half)
        while (i >= end) { if (oldKeys[i] == key) return true; i -= 2 }
        return false
    }

    fun attacked(square: Int, byWhite: Boolean): Boolean {
        val row = square / 8; val file = square % 8
        val pawnRow = if (byWhite) row + 1 else row - 1
        if (pawnRow in 0..7) {
            val pawn = if (byWhite) 'P' else 'p'
            if (file > 0 && squares[pawnRow * 8 + file - 1] == pawn || file < 7 && squares[pawnRow * 8 + file + 1] == pawn) return true
        }
        val n = if (byWhite) 'N' else 'n'
        for (s in knight[square]) if (squares[s] == n) return true
        val k = if (byWhite) 'K' else 'k'
        for (s in king[square]) if (squares[s] == k) return true
        val q = if (byWhite) 'Q' else 'q'
        val b = if (byWhite) 'B' else 'b'
        val r = if (byWhite) 'R' else 'r'
        val lines = rays[square]
        for (d in 0..7) for (s in lines[d]) {
            val piece = squares[s]
            if (piece == ' ') continue
            if (piece == q || piece == (if (d < 4) b else r)) return true
            break
        }
        return false
    }

    fun inCheck() = attacked(if (white) whiteKing else blackKing, !white)
    /** After [make]: did the side that moved leave its own king in check? */
    fun illegal() = attacked(if (white) blackKing else whiteKing, white)

    fun hasPieces(): Boolean {
        for (p in squares) if (if (white) p == 'N' || p == 'B' || p == 'R' || p == 'Q' else p == 'n' || p == 'b' || p == 'r' || p == 'q') return true
        return false
    }

    private fun own(piece: Char) = if (white) piece in 'A'..'Z' else piece in 'a'..'z'
    private fun enemy(piece: Char) = if (white) piece in 'a'..'z' else piece in 'A'..'Z'

    /**
     * Writes the moves of the side to move into [out] and returns their number. They may still leave the
     * king in check. With [noisy] only captures and promotions are written.
     */
    fun moves(out: IntArray, noisy: Boolean): Int {
        var n = 0
        for (from in 0..63) {
            val piece = squares[from]
            if (piece == ' ' || !own(piece)) continue
            when (piece) {
                'P', 'p' -> {
                    val step = if (white) -8 else 8
                    val last = if (white) 0 else 7
                    val one = from + step
                    val promotes = one / 8 == last
                    if (squares[one] == ' ' && (promotes || !noisy)) {
                        if (promotes) for (p in 1..4) out[n++] = from or (one shl 6) or (p shl 12)
                        else {
                            out[n++] = from or (one shl 6)
                            if (from / 8 == (if (white) 6 else 1) && squares[one + step] == ' ') out[n++] = from or (one + step shl 6)
                        }
                    }
                    for (side in -1..1 step 2) {
                        if (from % 8 + side !in 0..7) continue
                        val to = one + side
                        if (enemy(squares[to]) || to == ep) {
                            if (promotes) for (p in 1..4) out[n++] = from or (to shl 6) or (p shl 12) else out[n++] = from or (to shl 6)
                        }
                    }
                }
                'N', 'n', 'K', 'k' -> {
                    for (to in if (piece == 'N' || piece == 'n') knight[from] else king[from]) {
                        val target = squares[to]
                        if (enemy(target) || target == ' ' && !noisy) out[n++] = from or (to shl 6)
                    }
                    if (!noisy && (piece == 'K' && from == 60 || piece == 'k' && from == 4)) {
                        val rook = if (white) 'R' else 'r'
                        val rights = if (white) castle else castle shr 2
                        if (rights and 3 != 0 && !attacked(from, !white)) {
                            if (rights and 1 != 0 && squares[from + 3] == rook && squares[from + 1] == ' ' && squares[from + 2] == ' ' && !attacked(from + 1, !white)) out[n++] = from or (from + 2 shl 6)
                            if (rights and 2 != 0 && squares[from - 4] == rook && squares[from - 1] == ' ' && squares[from - 2] == ' ' && squares[from - 3] == ' ' && !attacked(from - 1, !white)) out[n++] = from or (from - 2 shl 6)
                        }
                    }
                }
                else -> {
                    val first = if (piece == 'R' || piece == 'r') 4 else 0
                    val end = if (piece == 'B' || piece == 'b') 3 else 7
                    for (d in first..end) for (to in rays[from][d]) {
                        val target = squares[to]
                        if (target == ' ') { if (!noisy) out[n++] = from or (to shl 6) } else { if (enemy(target)) out[n++] = from or (to shl 6); break }
                    }
                }
            }
        }
        return n
    }
}
