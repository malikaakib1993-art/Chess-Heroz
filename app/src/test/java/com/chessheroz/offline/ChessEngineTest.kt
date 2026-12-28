package com.chessheroz.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessEngineTest {
    private fun fen(value: String): Position {
        val p = value.split(" ")
        val board = p[0].replace("/", "").map { if (it.isDigit()) " ".repeat(it.digitToInt()) else it.toString() }
            .joinToString("").toCharArray()
        val rights = "KQkq".foldIndexed(0) { i, acc, c -> if (c in p[2]) acc or (1 shl i) else acc }
        val ep = if (p[3] == "-") -1 else (8 - p[3][1].digitToInt()) * 8 + (p[3][0] - 'a')
        return Position(board, p[1] == "w", rights, ep, 0, 1)
    }

    private fun perft(s: Position, depth: Int): Long {
        if (depth == 0) return 1
        return ChessRules.legal(s).sumOf { perft(ChessRules.apply(s, it), depth - 1) }
    }

    // Published perft node counts: any move-generation error changes these totals.
    @Test fun perftStartPosition() = assertEquals(197_281L, perft(ChessRules.initial(), 4))
    @Test fun perftCastlingAndPins() =
        assertEquals(97_862L, perft(fen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"), 3))
    @Test fun perftEnPassantPins() =
        assertEquals(43_238L, perft(fen("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1"), 4))
    @Test fun perftPromotions() =
        assertEquals(9_467L, perft(fen("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1"), 3))
    @Test fun perftDiscoveredChecks() =
        assertEquals(62_379L, perft(fen("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8"), 3))

    @Test fun findsMateInOneAtEveryLevel() {
        val s = fen("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1")
        for (level in 0..2) assertEquals("a1a8", ChessRules.uci(ChessEngine().chooseMove(s, level, 20_000)!!))
    }

    @Test fun returnsNullWhenMated() =
        assertNull(ChessEngine().chooseMove(fen("R5k1/5ppp/8/8/8/8/8/6K1 b - - 0 1"), 1))

    @Test fun respectsTimeLimitAndCancel() {
        val s = fen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1")
        val start = System.nanoTime()
        assertTrue(ChessEngine().chooseMove(s, 2, 200) in ChessRules.legal(s))
        assertTrue((System.nanoTime() - start) / 1_000_000 < 1_500)
        val cancelled = ChessEngine().apply { cancel() }
        assertTrue(cancelled.chooseMove(s, 2) in ChessRules.legal(s))
    }

    @Test fun capturesAnUndefendedQueen() {
        val s = fen("q3k3/8/8/8/8/8/8/R3K3 w - - 0 1")
        val best = ChessEngine().chooseMove(s, 2, 5_000)
        assertEquals("a1a8", ChessRules.uci(best!!))
    }

    @Test fun choosesPromotionWhenItWinsImmediately() {
        val s = fen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        val best = ChessEngine().chooseMove(s, 1, 5_000)
        assertTrue(best != null && best.from == 8 && best.to == 0)
        assertTrue(best!!.promotion.lowercaseChar() in charArrayOf('q', 'r', 'b', 'n'))
    }


    @Test fun initialPositionHasTwentyLegalMovesForBothSides() {
        val start = ChessRules.initial()
        assertEquals(20, ChessRules.legal(start).size)
        val after = ChessRules.apply(start, ChessRules.legal(start).first())
        assertEquals(20, ChessRules.legal(after).size)
    }

    @Test fun stalemateHasNoLegalMoveAndIsNotCheck() {
        val s = fen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertTrue(ChessRules.legal(s).isEmpty())
        assertTrue(!ChessRules.inCheck(s))
    }

    @Test fun checkmateHasNoLegalMoveAndKingIsInCheck() {
        val s = fen("7k/6Q1/6K1/8/8/8/8/8 b - - 0 1")
        assertTrue(ChessRules.legal(s).isEmpty())
        assertTrue(ChessRules.inCheck(s))
    }

    @Test fun blackPromotionGeneratesFourChoices() {
        val s = fen("7k/8/8/8/8/8/p7/7K b - - 0 1")
        val promotions = ChessRules.legal(s).filter { it.from == 48 && it.to == 56 }
        assertEquals(4, promotions.size)
        assertTrue(promotions.map { it.promotion.lowercaseChar() }.toSet() == setOf('q', 'r', 'b', 'n'))
    }

    @Test fun engineNeverReturnsAnIllegalMoveInAComplexPosition() {
        val s = fen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1")
        val selected = ChessEngine().chooseMove(s, 2, 500)
        assertTrue(selected != null && selected in ChessRules.legal(s))
    }

    /** The limit once ended up inside a comment, and the old limit test was too generous to notice. */
    @Test fun aShortLimitReallyEndsTheSearch() {
        val s = fen("r1bq1rk1/ppp2ppp/2n5/8/2BPn3/2P2N2/P4PPP/R1BQ1RK1 w - - 0 10")
        ChessEngine().chooseMove(s, 2, 300)
        for (limit in listOf(0L, 50L, 400L)) {
            val start = System.nanoTime()
            assertTrue(ChessEngine().chooseMove(s, 2, limit) in ChessRules.legal(s))
            val used = (System.nanoTime() - start) / 1_000_000
            assertTrue("limit $limit used $used ms", used <= limit + 150)
        }
    }

    @Test fun findsLongerMates() {
        // Mate in two, and mate in three.
        for ((position, first) in listOf("r2qkb1r/pp2nppp/3p4/2pNN1B1/2BnP3/3P4/PPP2PPP/R2bK2R w KQkq - 1 0" to "d5f6", "r5rk/5p1p/5R2/4B3/8/8/7P/7K w - - 1 0" to "f6a6"))
            assertEquals(first, ChessRules.uci(ChessEngine().chooseMove(fen(position), 2, 5_000)!!))
    }

    @Test fun doesNotStalemateWhenWinning() {
        val s = fen("7k/8/5K2/6Q1/8/8/8/8 w - - 0 1")
        val after = ChessRules.apply(s, ChessEngine().chooseMove(s, 1, 2_000)!!)
        assertTrue(ChessRules.legal(after).isNotEmpty() || ChessRules.inCheck(after))
    }

    @Test fun oneInstanceCanSearchAgain() {
        val engine = ChessEngine()
        val s = ChessRules.initial()
        repeat(3) { assertTrue(engine.chooseMove(s, 2, 60) in ChessRules.legal(s)) }
    }

    @Test fun cancelledEngineCanBeReusedForANewSearch() {
        val position = ChessRules.initial()
        val engine = ChessEngine()
        engine.cancel()
        val selected = engine.chooseMove(position, 2, 1_500)
        assertTrue(selected != null && selected in ChessRules.legal(position))
        assertTrue("A fresh search should complete at least one iteration", engine.completedDepth > 0)
        assertTrue("A fresh search should visit nodes", engine.nodes > 0)
    }

    @Test fun zeroTimeBudgetStillReturnsALegalFallbackMove() {
        val position = ChessRules.initial()
        val selected = ChessEngine().chooseMove(position, 2, 0)
        assertTrue(selected != null && selected in ChessRules.legal(position))
    }

    @Test fun aspirationSearchStillFindsImmediateMate() {
        val position = fen("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1")
        val engine = ChessEngine()
        val selected = engine.chooseMove(position, 2, 2_000)
        assertEquals("a1a8", ChessRules.uci(selected!!))
        assertTrue(engine.completedDepth > 0)
    }
}
