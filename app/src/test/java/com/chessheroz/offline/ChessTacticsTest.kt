package com.chessheroz.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChessTacticsTest {
    /** Rows are listed from rank 8 to rank 1, with '.' for an empty square. */
    private fun play(rows: String, uci: String): String? {
        val position = Position(rows.replace("/", "").replace('.', ' ').toCharArray(), true, 0, -1, 0, 1)
        val move = ChessRules.legal(position).first { ChessRules.uci(it) == uci }
        return ChessTactics.name(move, ChessRules.apply(position, move))
    }

    @Test fun knightForkOfKingAndRook() =
        assertEquals("FORK", play("r...k.../......../......../...N..../......../......../......../....K...", "d5c7"))
    @Test fun forkIsNotAnnouncedWhenThePieceCanBeTaken() =
        assertNull(play("r..qk.../......../......../...N..../......../......../......../....K...", "d5c7"))
    @Test fun discoveredCheck() =
        assertEquals("DISCOVERED CHECK", play("....k.../......../......../......../....N.../......../......../....R.K.", "e4c3"))
    @Test fun doubleCheck() =
        assertEquals("DOUBLE CHECK", play("....k.../......../......../......../....N.../......../......../....R.K.", "e4f6"))
    @Test fun pinAgainstKing() =
        assertEquals("PIN", play("....k.../......../..n...../......../......../......../......../.....BK.", "f1b5"))
    @Test fun quietMoveHasNoName() =
        assertNull(play("....k.../......../......../......../......../......../....P.../....K...", "e2e4"))
}
