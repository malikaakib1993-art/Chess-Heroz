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
    }

    private class SearchStopped : RuntimeException(null, null, false, false)

    @Volatile private var cancelled = false
    private var deadline = Long.MAX_VALUE

    fun cancel() { cancelled = true }

    private fun checkStopped() {
        if (cancelled || System.nanoTime() - deadline >= 0) throw SearchStopped()
    }

    private fun legal(s: Position) = ChessRules.legal(s)
    private fun apply(s: Position, m: Move) = ChessRules.apply(s, m)
    private fun inCheck(s: Position) = ChessRules.inCheck(s)
    private fun insufficientMaterial(s: Position) = ChessRules.insufficientMaterial(s)
    private fun searchCacheKey(s: Position) = ChessRules.searchCacheKey(s)

    private fun pieceValue(piece: Char): Int = when (piece.lowercaseChar()) {
        'p' -> 100
        'n' -> 320
        'b' -> 335
        'r' -> 500
        'q' -> 900
        'k' -> 20000
        else -> 0
    }

    private val killerMoves = Array(128) { arrayOfNulls<Move>(2) }
    private val historyScores = IntArray(2 * 64 * 64)

    private fun scoreMove(s: Position, m: Move, ply: Int = 0): Int {
        val moving = s.board[m.from]
        val target = if (moving.lowercaseChar() == 'p' && m.to == s.ep && s.board[m.to] == ' ') 'p' else s.board[m.to]
        val captureScore = if (target == ' ') 0 else {
            val afterCapture = apply(s, m)
            val defended = ChessRules.attacked(afterCapture, m.to, if (s.white) -1 else 1)
            ChessMoveOrdering.capturePriority(target, moving, defended)
        }
        val promotionScore = if (m.promotion != ' ') 8000 + pieceValue(m.promotion) else 0
        val givesCheck = inCheck(apply(s, m))
        val quiet = target == ' ' && m.promotion == ' '
        val sideIndex = if (s.white) 0 else 1
        val killerBonus = if (quiet && ply in killerMoves.indices) when (m) {
            killerMoves[ply][0] -> 7_000
            killerMoves[ply][1] -> 6_000
            else -> 0
        } else 0
        val historyIndex = sideIndex * 4096 + m.from * 64 + m.to
        val historyBonus = if (quiet) historyScores[historyIndex] else 0
        return captureScore + promotionScore + killerBonus + historyBonus + if (givesCheck) 500 else 0
    }

    private fun evaluate(s: Position): Int {
        val whiteScore = ChessEvaluation.whiteScore(s.board)
        return if (s.white) whiteScore else -whiteScore
    }

    private fun quiescence(s: Position, alphaStart: Int, beta: Int, remaining: Int): Int {
        checkStopped()
        val checked = inCheck(s)
        // Detect mate and stalemate even at the quiescence horizon.
        val moves = legal(s)
        if (moves.isEmpty()) return if (checked) -100000 else 0
        if (ChessDrawRules.isAutomaticDraw(s.half, insufficientMaterial(s))) return 0
        if (remaining <= 0 && !checked) return evaluate(s)
        // Extend forced check evasions a little beyond the normal horizon.
        // At the hard cap, evaluate after one legal evasion to prevent runaway checks.
        if (remaining <= -3) return if (checked) moves.maxOf { -evaluate(apply(s, it)) } else evaluate(s)
        var alpha = alphaStart
        if (!checked) {
            val standPat = evaluate(s)
            if (standPat >= beta) return beta
            if (standPat > alpha) alpha = standPat
        }
        val tactical = if (checked) moves else moves.filter {
            s.board[it.to] != ' ' || (s.board[it.from].lowercaseChar() == 'p' && it.to == s.ep) || it.promotion != ' '
        }
        if (tactical.isEmpty()) return alpha
        var best = if (checked) -1_000_000 else alpha
        for (move in tactical.sortedByDescending { scoreMove(s, it) }) {
            val value = -quiescence(apply(s, move), -beta, -alpha, remaining - 1)
            if (value > best) best = value
            if (value > alpha) alpha = value
            if (alpha >= beta) break
        }
        return best
    }

    private data class SearchEntry(
        val depth: Int,
        val score: Int,
        val bound: Int, // 0 exact, 1 lower bound, 2 upper bound
        val bestMove: Move?
    )

    private val transpositionTable = LinkedHashMap<String, SearchEntry>(4096, 0.75f, true)
    private val transpositionLimit = 120_000

    private fun rememberQuietCutoff(s: Position, move: Move, ply: Int, depth: Int) {
        if (s.board[move.to] != ' ' || move.promotion != ' ' ||
            (s.board[move.from].lowercaseChar() == 'p' && move.to == s.ep)) return
        if (ply in killerMoves.indices && killerMoves[ply][0] != move) {
            killerMoves[ply][1] = killerMoves[ply][0]
            killerMoves[ply][0] = move
        }
        val sideIndex = if (s.white) 0 else 1
        val index = sideIndex * 4096 + move.from * 64 + move.to
        historyScores[index] = (historyScores[index] + depth * depth).coerceAtMost(200_000)
    }

    private fun search(s: Position, depth: Int, alphaStart: Int, beta: Int, ply: Int = 0): Int {
        checkStopped()
        if (depth <= 0) return quiescence(s, alphaStart, beta, 5)
        val moves = legal(s)
        if (moves.isEmpty()) return if (inCheck(s)) -100000 - depth else 0
        if (ChessDrawRules.isAutomaticDraw(s.half, insufficientMaterial(s))) return 0
        val key = searchCacheKey(s)
        val cached = transpositionTable[key]
        var alpha = alphaStart
        if (cached != null && cached.depth >= depth) {
            when (cached.bound) {
                0 -> return cached.score
                1 -> if (cached.score >= beta) return cached.score
                2 -> if (cached.score <= alpha) return cached.score
            }
        }
        val originalAlpha = alpha
        val ordered = if (cached?.bestMove != null) {
            moves.sortedWith(compareByDescending<Move> { it == cached.bestMove }.thenByDescending { scoreMove(s, it, ply) })
        } else moves.sortedByDescending { scoreMove(s, it, ply) }
        var best = -1_000_000
        var bestMove: Move? = null
        for (move in ordered) {
            val value = -search(apply(s, move), depth - 1, -beta, -alpha, ply + 1)
            if (value > best) {
                best = value
                bestMove = move
            }
            if (value > alpha) alpha = value
            if (alpha >= beta) {
                rememberQuietCutoff(s, move, ply, depth)
                break
            }
        }
        val bound = when {
            best <= originalAlpha -> 2
            best >= beta -> 1
            else -> 0
        }
        transpositionTable[key] = SearchEntry(depth, best, bound, bestMove)
        if (transpositionTable.size > transpositionLimit) {
            val iterator = transpositionTable.entries.iterator()
            repeat(transpositionTable.size / 4) { if (iterator.hasNext()) { iterator.next(); iterator.remove() } }
        }
        return best
    }

    /**
     * Iterative deepening search. Always returns a legal move, or null when there is none.
     * When time runs out, the best move found so far is returned: the previous
     * iteration's best move is searched first, so a partial iteration is still usable.
     */
    fun chooseMove(s: Position, difficulty: Int, timeLimitMs: Long = timeLimitFor(difficulty)): Move? {
        val moves = legal(s)
        if (moves.isEmpty()) return null
        transpositionTable.clear()
        killerMoves.forEach { it[0] = null; it[1] = null }
        historyScores.fill(0)
        // Keep conversion bounded; callers cannot accidentally wrap the monotonic deadline.\n        val boundedMillis = timeLimitMs.coerceIn(0L, 60_000L)\n        deadline = System.nanoTime() + boundedMillis * 1_000_000L
        var bestMove = moves.first()
        val maxDepth = difficulty + 2
        for (depth in 1..maxDepth) {
            var iterationBest = bestMove
            var iterationScore = -1_000_000
            var alpha = -1_000_000
            val ordered = if (depth == 1) moves.sortedByDescending { scoreMove(s, it) }
                else moves.sortedWith(compareByDescending<Move> { it == bestMove }.thenByDescending { scoreMove(s, it) })
            try {
                for (move in ordered) {
                    val value = -search(apply(s, move), depth - 1, -1_000_000, -alpha)
                    if (value > iterationScore) {
                        iterationScore = value
                        iterationBest = move
                    }
                    if (value > alpha) alpha = value
                }
            } catch (_: SearchStopped) {
                return iterationBest
            }
            bestMove = iterationBest
        }
        return bestMove
    }
}
