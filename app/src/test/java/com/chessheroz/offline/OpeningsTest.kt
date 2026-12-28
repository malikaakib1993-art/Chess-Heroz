package com.chessheroz.offline

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningsTest {
    private fun moves(line: String) = line.split(" ")

    @Test fun everyLineIsLegalAndUnique() {
        // position() throws if any move in a line is illegal.
        Openings.all.forEach { Openings.position(it) }
        assertEquals(Openings.all.size, Openings.all.map { it.name }.toSet().size)
        assertEquals(Openings.all.size, Openings.all.map { it.moves }.toSet().size)
    }

    @Test fun mostSpecificNameWins() {
        assertEquals("KING'S GAMBIT", Openings.find(moves("e2e4 e7e5 f2f4"))?.name)
        assertEquals("KING'S GAMBIT ACCEPTED", Openings.find(moves("e2e4 e7e5 f2f4 e5f4 g1f3"))?.name)
        assertEquals("NIMZO-INDIAN DEFENCE", Openings.find(moves("d2d4 g8f6 c2c4 e7e6 b1c3 f8b4"))?.name)
        assertEquals("ENGLISH OPENING", Openings.find(moves("c2c4"))?.name)
        assertEquals("RUY LOPEZ EXCHANGE", Openings.find(moves("e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5c6 d7c6"))?.name)
        assertEquals("SICILIAN SVESHNIKOV", Openings.find(moves("e2e4 c7c5 g1f3 b8c6 d2d4 c5d4 f3d4 g8f6 b1c3 e7e5"))?.name)
        assertEquals("KING'S INDIAN SAMISCH", Openings.find(moves("d2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6 f2f3"))?.name)
        assertEquals("POLISH OPENING", Openings.find(moves("b2b4"))?.name)
        assertNull(Openings.find(moves("a2a3 e7e5")))
    }

    @Test fun notationIsReadable() {
        assertEquals("1. e4 e5  2. f4 exf4", Openings.notation(Openings.all.first { it.name == "KING'S GAMBIT ACCEPTED" }))
        assertEquals("1. d4 Nf6  2. c4 e6  3. Nc3 Bb4", Openings.notation(Openings.all.first { it.name == "NIMZO-INDIAN DEFENCE" }))
    }

    @Test fun notationMarksEnPassantCaptures() {
        val enPassant = Opening("EN PASSANT TEST", moves("e2e4 a7a6 e4e5 d7d5 e5d6"))
        assertEquals("1. e4 a6  2. e5 d5  3. exd6", Openings.notation(enPassant))
    }

    @Test fun everyOpeningCanBeReachedAgainstTheBook() {
        // The player follows a line as White; the book must be able to answer with every Black move in it.
        for (opening in Openings.all) for (ply in 1 until opening.moves.size step 2) {
            val played = opening.moves.subList(0, ply)
            val replies = (0 until 400).mapNotNull { Openings.reply(played, emptySet(), Random(it)) }.toSet()
            assertTrue("${opening.name} at $ply", opening.moves[ply] in replies)
        }
    }

    @Test fun lookupRejectsMalformedMoveHistories() {
        assertNull(Openings.find(listOf("not-a-move")))
        assertNull(Openings.reply(listOf("e2e4", "bad"), emptySet()))
    }

    @Test fun notationUsesCastlingAndMateSymbols() {
        val castle = Opening("CASTLE", moves("e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1"))
        assertEquals("1. e4 e5  2. Nf3 Nc6  3. Bb5 a6  4. Ba4 Nf6  5. O-O", Openings.notation(castle))
        val mate = Opening("FOOLS MATE", moves("f2f3 e7e5 g2g4 d8h4"))
        assertEquals("1. f3 e5  2. g4 Qh4#", Openings.notation(mate))
    }

    @Test fun notationDisambiguatesTwoKnightsOnTheSameDestination() {
        val line = Opening("KNIGHT DISAMBIGUATION", moves("g1f3 g8f6 b1c3 b8c6 f3g5 e7e6 c3e4"))
        assertEquals("1. Nf3 Nf6  2. Nc3 Nc6  3. Ng5 e6  4. Nce4", Openings.notation(line))
    }

    @Test fun liveGameNotationSupportsAnUnfinishedPromotionLine() {
        val played = moves("a2a4 b7b5 a4b5 a7a6 b5a6 b8c6 a6a7 c6b8 a7b8q")
        assertEquals("1. a4 b5  2. axb5 a6  3. bxa6 Nc6  4. a7 Nb8  5. axb8=Q", Openings.notation(played))
    }

    @Test fun noBookReplyOutsideTheBook() = assertNull(Openings.reply(moves("a2a3"), emptySet()))

    @Test fun openingsAreKnownByTheirPosition() {
        for (opening in Openings.all) assertNotNull(opening.name, Openings.at(Openings.position(opening)))
        // The Queen's Gambit Declined, reached over the English Opening.
        val other = moves("c2c4 e7e6 d2d4 d7d5").fold(ChessRules.initial()) { p, name -> ChessRules.apply(p, ChessRules.legal(p).first { ChessRules.uci(it) == name }) }
        assertEquals("QUEEN'S GAMBIT DECLINED", Openings.at(other)?.name)
        assertNull(Openings.at(ChessRules.initial()))
    }

    @Test fun theComputerPlaysNamedOpenings() {
        val seen = HashSet<String>()
        repeat(300) { seed ->
            val random = Random(seed); var position = ChessRules.initial(); var named = 0; var ply = 0
            while (true) {
                val name = Openings.continuation(position, random) ?: break
                position = ChessRules.apply(position, ChessRules.legal(position).first { ChessRules.uci(it) == name })
                Openings.at(position)?.let { named++; seen.add(it.name) }
                ply++; assertTrue("the book ends", ply <= 30)
            }
            assertTrue("game $seed: $named names in $ply moves", named >= 1 && ply >= 2)
        }
        assertTrue("${seen.size} different openings", seen.size > 60)
        assertFalse("GROB OPENING" in seen)
    }
}
