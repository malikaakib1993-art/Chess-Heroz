package com.chessheroz.offline

internal data class Move(val from: Int, val to: Int, val promotion: Char = ' ')
internal data class Position(
    val board: CharArray, val white: Boolean, val castle: Int, val ep: Int,
    val half: Int, val full: Int
) {
    fun copyDeep() = copy(board = board.copyOf())
}

/** Pure Kotlin move generation, without Android dependencies, so it can be unit tested. */
internal object ChessRules {
    fun uci(m: Move): String {
        fun name(i:Int) = "abcdefgh"[i%8].toString() + (8-i/8).toString()
        return name(m.from)+name(m.to)+(if(m.promotion!=' ') m.promotion.lowercaseChar().toString() else "")
    }

    fun effectiveEnPassantSquare(position: Position): Int {
        if (position.ep < 0) return -1
        val hasLegalCapture = pseudo(position).any { move ->
            position.board[move.from].lowercaseChar() == 'p' &&
                move.to == position.ep &&
                !inCheck(apply(position, move), position.white)
        }
        return ChessPositionKeys.effectiveEnPassantSquare(position.ep, hasLegalCapture)
    }

    fun positionKey(position: Position): String =
        ChessPositionKeys.repetition(position.board.concatToString(), position.white, position.castle, effectiveEnPassantSquare(position))

    fun searchCacheKey(position: Position): String =
        ChessPositionKeys.search(position.board.concatToString(), position.white, position.castle, effectiveEnPassantSquare(position), position.half)

    fun insufficientMaterial(position: Position): Boolean =
        ChessDrawRules.insufficientMaterial(position.board)

    fun initial()=Position("rnbqkbnrpppppppp                                PPPPPPPPRNBQKBNR".toCharArray(),true,15,-1,0,1)
    private fun inside(i:Int)=i in 0..63
    private fun side(p:Char)=if(p==' ')0 else if(p.isUpperCase())1 else -1
    fun attacked(s:Position,t:Int,by:Int):Boolean {
        for(f in 0..63){val p=s.board[f];if(side(p)!=by)continue
            val fr=f/8;val fc=f%8;val tr=t/8;val tc=t%8;val dr=tr-fr;val dc=tc-fc
            when(p.lowercaseChar()){
                'p' -> if(dr== -by && kotlin.math.abs(dc)==1)return true
                'n' -> if((kotlin.math.abs(dr)==2&&kotlin.math.abs(dc)==1)||(kotlin.math.abs(dr)==1&&kotlin.math.abs(dc)==2))return true
                'k' -> if(kotlin.math.max(kotlin.math.abs(dr),kotlin.math.abs(dc))==1)return true
                'b','r','q' -> {
                    val diagonal=kotlin.math.abs(dr)==kotlin.math.abs(dc)&&dr!=0
                    val straight=(dr==0||dc==0)&&(dr!=0||dc!=0)
                    if((p.lowercaseChar()=='b'&&diagonal)||(p.lowercaseChar()=='r'&&straight)||(p.lowercaseChar()=='q'&&(diagonal||straight))){
                        val sr=dr.compareTo(0);val sc=dc.compareTo(0);var rr=fr+sr;var cc=fc+sc;var clear=true
                        while(rr!=tr||cc!=tc){if(s.board[rr*8+cc]!=' '){clear=false;break};rr+=sr;cc+=sc}
                        if(clear)return true
                    }
                }
            }
        };return false
    }
    fun inCheck(s:Position,white:Boolean=s.white):Boolean {val k=s.board.indexOf(if(white)'K' else 'k');return k>=0&&attacked(s,k,if(white)-1 else 1)}
    fun pseudo(s:Position):List<Move>{
        val out=mutableListOf<Move>()
        for(f in 0..63){val p=s.board[f];if(side(p)!=(if(s.white)1 else -1))continue
            val r=f/8;val c=f%8;val white=s.white
            fun add(t:Int){if(inside(t)&&side(s.board[t])!=side(p)&&s.board[t].lowercaseChar()!='k'){val promotions=if(p.lowercaseChar()=='p') ChessMoveRules.promotionChoices(t) else charArrayOf();if(promotions.isNotEmpty()){for(choice in promotions)out.add(Move(f,t,choice))}else out.add(Move(f,t))}}
            when(p.lowercaseChar()){
                'p'->{val d=if(white)-1 else 1;val one=(r+d)*8+c;if(inside(one)&&s.board[one]==' '){add(one);val two=(r+2*d)*8+c;if((white&&r==6)||(!white&&r==1))if(s.board[two]==' ')add(two)}
                    for(dc in listOf(-1,1)){val rr=r+d;val cc=c+dc;if(rr in 0..7&&cc in 0..7){val t=rr*8+cc;if(side(s.board[t])== -side(p)||t==s.ep)add(t)}}}
                'n'->{for((dr,dc) in listOf(-2 to -1,-2 to 1,-1 to -2,-1 to 2,1 to -2,1 to 2,2 to -1,2 to 1)){val rr=r+dr;val cc=c+dc;if(rr in 0..7&&cc in 0..7)add(rr*8+cc)}}
                else->{val dirs=when(p.lowercaseChar()){'b'->listOf(-1 to -1,-1 to 1,1 to -1,1 to 1);'r'->listOf(-1 to 0,1 to 0,0 to -1,0 to 1);'q','k'->listOf(-1 to -1,-1 to 1,1 to -1,1 to 1,-1 to 0,1 to 0,0 to -1,0 to 1);else-> emptyList()}
                    for((dr,dc) in dirs){var rr=r+dr;var cc=c+dc;while(rr in 0..7&&cc in 0..7){val t=rr*8+cc;if(side(s.board[t])==side(p))break;add(t);if(s.board[t]!=' '||p.lowercaseChar()=='k')break;rr+=dr;cc+=dc}}
                }
            }
        }
        // Castling requires the correct rook, rights, empty path and safe king path.
        val kingSquare = if (s.white) 60 else 4
        if (s.board[kingSquare] == if (s.white) 'K' else 'k') {
            val enemy = if (s.white) -1 else 1
            if (ChessMoveRules.canCastle(s.board, s.white, true, s.castle) { attacked(s, it, enemy) }) {
                out.add(Move(kingSquare, kingSquare + 2))
            }
            if (ChessMoveRules.canCastle(s.board, s.white, false, s.castle) { attacked(s, it, enemy) }) {
                out.add(Move(kingSquare, kingSquare - 2))
            }
        }
        return out
    }
    fun apply(s:Position,m:Move):Position {
        val b=s.board.copyOf();val p=b[m.from];b[m.from]=' ';b[m.to]=if(m.promotion!=' ')if(s.white)m.promotion else m.promotion.lowercaseChar() else p
        if(p.lowercaseChar()=='p'&&m.to==s.ep)b[m.to+(if(s.white)8 else -8)]=' '
        val rights = ChessMoveRules.updateCastlingRights(s.castle, p, m.from, m.to)
        ChessMoveRules.enPassantCaptureSquare(m.to, s.white, s.ep)?.let { capturedSquare ->
            if (p.lowercaseChar() == 'p') b[capturedSquare] = ' '
        }
        if(p.lowercaseChar()=='k'&&kotlin.math.abs(m.to-m.from)==2){if(m.to>m.from){b[m.to-1]=b[m.to+1];b[m.to+1]=' '}else{b[m.to+1]=b[m.to-2];b[m.to-2]=' '}}
        val ep=if(p.lowercaseChar()=='p'&&kotlin.math.abs(m.to-m.from)==16)(m.to+m.from)/2 else -1
        return Position(b,!s.white,rights,ep,if(p.lowercaseChar()=='p'||s.board[m.to]!=' ')0 else s.half+1,s.full+if(!s.white)1 else 0)
    }
    fun legal(s:Position):List<Move> = pseudo(s).filter{m->!inCheck(apply(s,m),s.white)}
}

/** Local computer opponent. Use one instance per search; [cancel] may be called from any thread. */
internal class ChessEngine {
    companion object {
        /** Upper bound on thinking time per move for Easy, Normal and Hard. */
        fun timeLimitFor(difficulty: Int): Long = when (difficulty) { 0 -> 1_000L; 1 -> 2_500L; else -> 5_000L }

        /** Easy and Normal look a fixed number of moves ahead; Hard goes as deep as its time allows. */
        fun depthFor(difficulty: Int): Int = when (difficulty) { 0 -> 2; 1 -> 3; else -> 40 }

        private const val INFINITE = 1_000_000
        private const val MATE = 100_000
        private const val MAX_PLY = 96
        private const val TABLE = 1 shl 17
        private const val EXACT = 0
        private const val LOWER = 1
        private const val UPPER = 2
        /** At least this many of the longest moves lists fit; no chess position has more than 218 moves. */
        private const val MAX_MOVES = 256
    }

    private class SearchStopped : RuntimeException(null, null, false, false)

    @Volatile private var cancelled = false
    private var deadline = Long.MAX_VALUE
    private lateinit var board: SearchBoard

    /** Positions looked at in the last search, for measurements. */
    var nodes = 0L
        private set
    /** Depth completed in the last search, for measurements. */
    var completedDepth = 0
        private set

    private val moveLists = Array(MAX_PLY + 2) { IntArray(MAX_MOVES) }
    private val scoreLists = Array(MAX_PLY + 2) { IntArray(MAX_MOVES) }
    private val killers = Array(MAX_PLY + 2) { IntArray(2) }
    private val history = IntArray(2 * 64 * 64)
    // Transposition table: the full key, and depth, bound, move and score packed into one number.
    private val tableKeys = LongArray(TABLE)
    private val tableData = LongArray(TABLE)
    private val evalKeys = LongArray(TABLE)
    private val evalScores = IntArray(TABLE)

    fun cancel() { cancelled = true }

    private fun checkStopped() { if (cancelled || System.nanoTime() - deadline >= 0) throw SearchStopped() }

    private fun evaluate(): Int {
        val key = board.key
        val slot = (key and (TABLE - 1).toLong()).toInt()
        if (evalKeys[slot] != key) { evalKeys[slot] = key; evalScores[slot] = ChessEvaluation.whiteScore(board.squares) }
        return if (board.white) evalScores[slot] else -evalScores[slot]
    }

    private fun store(depth: Int, bound: Int, move: Int, score: Int, ply: Int) {
        val slot = (board.key and (TABLE - 1).toLong()).toInt()
        // Mate scores are kept relative to the position, not to the start of the search.
        val fixed = if (score > MATE - MAX_PLY) score + ply else if (score < -MATE + MAX_PLY) score - ply else score
        val oldDepth = if (tableKeys[slot] == board.key) (tableData[slot] shr 44).toInt() else -1
        // Keep a deeper entry for the same position; replace collisions and equally deep entries.
        if (tableKeys[slot] != board.key || depth >= oldDepth || bound == EXACT) {
            tableKeys[slot] = board.key
            tableData[slot] = (fixed + INFINITE).toLong() or (move.toLong() shl 24) or (bound.toLong() shl 40) or (depth.toLong() shl 44)
        }
    }

    /** Rates the moves for searching the most promising first. */
    private fun rate(count: Int, ply: Int, first: Int) {
        val moves = moveLists[ply]; val scores = scoreLists[ply]; val squares = board.squares
        val side = if (board.white) 0 else 4096
        for (i in 0 until count) {
            val move = moves[i]
            val from = SearchBoard.origin(move); val to = SearchBoard.target(move)
            val mover = squares[from]
            val victim = if (squares[to] == ' ' && to == board.ep && (mover == 'P' || mover == 'p')) 'p' else squares[to]
            scores[i] = when {
                move == first -> Int.MAX_VALUE
                victim != ' ' -> 1_000_000 + ChessMoveOrdering.capturePriority(victim, mover, board.attacked(to, !board.white)) + SearchBoard.promotion(move).let { if (it == 1) 9_000 else 0 }
                move >= 4096 -> if (SearchBoard.promotion(move) == 1) 1_009_000 else -1
                move == killers[ply][0] -> 900_001
                move == killers[ply][1] -> 900_000
                else -> history[side + from * 64 + to]
            }
        }
    }

    /** Brings the best remaining move to place [i]; most nodes only need the first few. */
    private fun pick(i: Int, count: Int, ply: Int): Int {
        val moves = moveLists[ply]; val scores = scoreLists[ply]
        var best = i
        for (j in i + 1 until count) if (scores[j] > scores[best]) best = j
        val move = moves[best]; val score = scores[best]
        moves[best] = moves[i]; scores[best] = scores[i]
        moves[i] = move; scores[i] = score
        return move
    }

    private fun dead() = board.half >= 150 || ChessDrawRules.insufficientMaterial(board.squares)

    /** Follows captures, promotions and check evasions until the position is quiet. */
    private fun quiet(alphaStart: Int, beta: Int, ply: Int, left: Int): Int {
        if (++nodes and 1023 == 0L) checkStopped()
        val check = board.inCheck()
        if (ply >= MAX_PLY || left <= -4) return evaluate()
        var alpha = alphaStart
        var best = -MATE + ply
        if (!check) {
            best = evaluate()
            if (best >= beta || left <= 0) return best
            if (best > alpha) alpha = best
        }
        val count = board.moves(moveLists[ply], !check)
        rate(count, ply, 0)
        for (i in 0 until count) {
            val move = pick(i, count, ply)
            board.make(move)
            if (board.illegal()) { board.unmake(move); continue }
            val score = -quiet(-beta, -alpha, ply + 1, left - 1)
            board.unmake(move)
            if (score > best) { best = score; if (score > alpha) alpha = score; if (alpha >= beta) break }
        }
        return best
    }

    private fun search(depthLeft: Int, alphaStart: Int, betaStart: Int, ply: Int, afterNull: Boolean): Int {
        if (++nodes and 1023 == 0L) checkStopped()
        if (board.repeated() || dead()) return 0
        val check = board.inCheck()
        // A check is never the end of the story, so look one move further.
        val depth = if (check) depthLeft + 1 else depthLeft
        if (depth <= 0 || ply >= MAX_PLY) return quiet(alphaStart, betaStart, ply, 8)
        // A mate already found nearer to the start cannot be beaten here.
        var alpha = maxOf(alphaStart, -MATE + ply)
        val beta = minOf(betaStart, MATE - ply - 1)
        if (alpha >= beta) return alpha
        val slot = (board.key and (TABLE - 1).toLong()).toInt()
        var first = 0
        if (tableKeys[slot] == board.key) {
            val data = tableData[slot]
            first = (data shr 24 and 0xffff).toInt()
            if ((data shr 44).toInt() >= depth) {
                val raw = (data and 0xffffff).toInt() - INFINITE
                val score = if (raw > MATE - MAX_PLY) raw - ply else if (raw < -MATE + MAX_PLY) raw + ply else raw
                val bound = (data shr 40 and 3).toInt()
                if (bound == EXACT || bound == LOWER && score >= beta || bound == UPPER && score <= alpha) return score
            }
        }
        val narrow = beta - alpha == 1
        if (narrow && !check && !afterNull && depth >= 3 && beta < MATE - MAX_PLY && board.hasPieces() && evaluate() >= beta) {
            board.makeNull()
            val score = -search(depth - 3, -beta, -beta + 1, ply + 1, true)
            board.unmakeNull()
            if (score >= beta) return if (score > MATE - MAX_PLY) beta else score
        }
        val count = board.moves(moveLists[ply], false)
        rate(count, ply, first)
        val start = alpha
        var best = -INFINITE
        var bestMove = 0
        var played = 0
        val quietTried = IntArray(MAX_MOVES)
        var quietTriedCount = 0
        for (i in 0 until count) {
            val move = pick(i, count, ply)
            val calm = board.squares[SearchBoard.target(move)] == ' ' && move < 4096
            board.make(move)
            if (board.illegal()) { board.unmake(move); continue }
            played++
            if (calm) quietTried[quietTriedCount++] = move
            var score: Int
            if (played == 1) score = -search(depth - 1, -beta, -alpha, ply + 1, false)
            else {
                // Late quiet moves are rarely best: look less deeply first, and again if one surprises.
                val less = if (depth >= 3 && played > 4 && calm && !check && !board.inCheck()) (if (played > 12) 2 else 1) else 0
                score = -search(depth - 1 - less, -alpha - 1, -alpha, ply + 1, false)
                if (less > 0 && score > alpha) score = -search(depth - 1, -alpha - 1, -alpha, ply + 1, false)
                if (score > alpha && score < beta) score = -search(depth - 1, -beta, -alpha, ply + 1, false)
            }
            board.unmake(move)
            if (score > best) { best = score; bestMove = move }
            if (score > alpha) alpha = score
            if (alpha >= beta) {
                if (calm) {
                    if (killers[ply][0] != move) { killers[ply][1] = killers[ply][0]; killers[ply][0] = move }
                    val index = (if (board.white) 0 else 4096) + SearchBoard.origin(move) * 64 + SearchBoard.target(move)
                    history[index] = minOf(history[index] + depth * depth, 800_000)
                    for (q in 0 until quietTriedCount) {
                        val failed = quietTried[q]
                        if (failed == move) continue
                        val failedIndex = (if (board.white) 0 else 4096) + SearchBoard.origin(failed) * 64 + SearchBoard.target(failed)
                        history[failedIndex] = maxOf(0, history[failedIndex] - depth * depth)
                    }
                }
                break
            }
        }
        if (played == 0) return if (check) -MATE + ply else 0
        store(depth, if (best <= start) UPPER else if (best >= beta) LOWER else EXACT, bestMove, best, ply)
        return best
    }

    /**
     * Iterative deepening search. Always returns a legal move, or null when there is none.
     * When time runs out, the best move found so far is returned: the previous
     * iteration's best move is searched first, so a partial iteration is still usable.
     */
    /** Searches the root with PVS and returns only after every legal root move is resolved. */
    private fun searchRoot(order: List<Int>, depth: Int, alphaStart: Int, beta: Int): Pair<Int, Int> {
        var alpha = alphaStart
        var bestScore = -INFINITE
        var bestMove = order.first()
        for (i in order.indices) {
            checkStopped()
            val move = order[i]
            board.make(move)
            val score = if (i == 0) {
                -search(depth - 1, -beta, -alpha, 1, false)
            } else {
                var value = -search(depth - 1, -alpha - 1, -alpha, 1, false)
                if (value > alpha && value < beta) value = -search(depth - 1, -beta, -alpha, 1, false)
                value
            }
            board.unmake(move)
            if (score > bestScore) { bestScore = score; bestMove = move }
            if (score > alpha) alpha = score
            if (alpha >= beta) break
        }
        return bestScore to bestMove
    }

    /**
     * Iterative deepening with aspiration windows. A completed iteration is always retained;
     * a timed-out iteration cannot replace the last fully searched best move.
     */
    fun chooseMove(s: Position, difficulty: Int, timeLimitMs: Long = timeLimitFor(difficulty)): Move? {
        cancelled = false
        val legal = ChessRules.legal(s)
        if (legal.isEmpty()) return null
        val limit = timeLimitMs.coerceIn(0L, 60_000L) * 1_000_000L
        val began = System.nanoTime()
        deadline = began + limit
        nodes = 0L; completedDepth = 0
        if (legal.size == 1) return legal[0]
        board = SearchBoard(s)
        val order = legal.map { SearchBoard.encode(it) }.toMutableList()
        moveLists[0].let { list -> order.forEachIndexed { i, move -> list[i] = move } }
        rate(order.size, 0, 0)
        val scores = scoreLists[0].copyOf(order.size)
        val ranking = order.indices.sortedByDescending { scores[it] }.map { order[it] }
        order.clear(); order.addAll(ranking)
        var best = order[0]
        var previousScore = 0
        try {
            for (depth in 1..depthFor(difficulty)) {
                checkStopped()
                var window = if (depth >= 4) 40 else INFINITE
                var alpha = if (window == INFINITE) -INFINITE else maxOf(-INFINITE, previousScore - window)
                var beta = if (window == INFINITE) INFINITE else minOf(INFINITE, previousScore + window)
                var iterationBest = best
                var iterationScore = -INFINITE
                while (true) {
                    val (score, move) = searchRoot(order, depth, alpha, beta)
                    iterationBest = move
                    iterationScore = score
                    if (score <= alpha && alpha > -INFINITE) {
                        window = (window * 2).coerceAtMost(INFINITE)
                        alpha = maxOf(-INFINITE, score - window)
                        beta = minOf(INFINITE, score + window / 2)
                        continue
                    }
                    if (score >= beta && beta < INFINITE) {
                        window = (window * 2).coerceAtMost(INFINITE)
                        alpha = maxOf(-INFINITE, score - window / 2)
                        beta = minOf(INFINITE, score + window)
                        continue
                    }
                    break
                }
                best = iterationBest
                previousScore = iterationScore
                completedDepth = depth
                order.remove(best); order.add(0, best)
                // Reserve a small safety margin for returning to the Android game thread.
                if (System.nanoTime() - began > limit * 9 / 10) break
                if (iterationScore > MATE - MAX_PLY && MATE - iterationScore <= depth ||
                    iterationScore < -MATE + MAX_PLY && depth > 6) break
            }
        } catch (_: SearchStopped) { }
        return SearchBoard.decode(best)
    }
}
