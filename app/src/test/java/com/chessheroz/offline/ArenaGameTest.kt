package com.chessheroz.offline

import org.junit.Assert.*
import org.junit.Test

class ArenaGameTest {
    private fun play(moves: String) = ArenaGame().also { game -> moves.split(" ").forEachIndexed { i, name -> assertTrue(name, game.play(name, i * 1000L)) } }

    @Test fun checkmateNamesTheWinnerAndStopsTheClock() {
        val game = play("f2f3 e7e5 g2g4 d8h4")
        assertEquals(ArenaGame.End.CHECKMATE, game.end); assertEquals(false, game.winner)
        assertFalse(game.clock.running); assertFalse("Nothing is played after the end", game.play("a2a3", 9000L))
    }

    @Test fun illegalMovesChangeNothing() {
        val game = play("e2e4")
        assertFalse(game.play("e2e4", 1)); assertFalse(game.play("", 1)); assertFalse(game.play("undefined", 1))
        assertEquals(listOf("e2e4"), game.moves)
    }

    @Test fun repeatedPositionIsADraw() {
        val game = play("g1f3 g8f6 f3g1 f6g8 g1f3 g8f6 f3g1 f6g8")
        assertEquals(ArenaGame.End.REPETITION, game.end); assertNull(game.winner)
    }

    @Test fun capturesAreCountedAlsoEnPassant() {
        val game = play("e2e4 a7a6 e4e5 d7d5 e5d6")
        assertEquals('p', game.captured); assertEquals(1, game.lost(false)); assertEquals(0, game.lost(true))
    }

    @Test fun timeRunsForTheSideToMove() {
        val game = ArenaGame()
        game.clock.run(true, 0L); game.play("e2e4", 5_000L)
        assertEquals(ChessClock.START - 5_000L, game.clock.left(true, 60_000L)); assertEquals(ChessClock.START - 55_000L, game.clock.left(false, 60_000L))
        game.timeOver(false, 60_000L)
        assertEquals(true, game.winner); assertEquals(ArenaGame.End.TIME, game.end)
    }
}
