package com.chessheroz.offline

import java.io.File
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class PlayerEnginesTest {
    private val folder = File.createTempFile("engines", "").let { it.delete(); it.mkdirs(); it }
    @After fun clean() { folder.deleteRecursively(); PlayerEngines.all = emptyList() }

    @Test fun savesEditsAndDeletes() {
        PlayerEngines.load(folder)
        val a = PlayerEngines.save(folder, null, "my bot #1!", "function chooseMove(g){\nreturn 1}")!!
        val b = PlayerEngines.save(folder, null, "", "x\ny")!!
        assertEquals("MY BOT 1", PlayerEngines.find(a)!!.title); assertEquals("MY ENGINE", PlayerEngines.find(b)!!.title)
        assertEquals("function chooseMove(g){\nreturn 1}", PlayerEngines.find(a)!!.code)
        assertEquals(a, PlayerEngines.save(folder, a, "Second", "new"))
        PlayerEngines.all = emptyList(); PlayerEngines.load(folder)
        assertEquals(listOf("SECOND", "MY ENGINE"), PlayerEngines.all.map { it.title }); assertEquals("new", PlayerEngines.find(a)!!.code)
        PlayerEngines.delete(folder, a); assertNull(PlayerEngines.find(a))
        assertNotEquals(b, PlayerEngines.save(folder, null, "c", "z"))
        repeat(20) { PlayerEngines.save(folder, null, "n$it", "z") }
        assertEquals(PlayerEngines.MAX_ENGINES, PlayerEngines.all.size)
    }


    @Test fun loadingSkipsMalformedAndOversizedEngineFiles() {
        PlayerEngines.load(folder)
        File(folder, "E1.js").writeText("valid engine\nfunction chooseMove(g) { return g.legalMoves[0]; }")
        File(folder, "E2.js").writeText("missing newline")
        File(folder, "E3.js").writeText("too large\n" + "x".repeat(PlayerEngines.MAX_CODE + 1))
        File(folder, "notes.txt").writeText("not an engine")
        PlayerEngines.load(folder)
        assertEquals(listOf("E1"), PlayerEngines.all.map { it.id })
        assertEquals("VALID ENGINE", PlayerEngines.all.single().title)
    }


    @Test fun deletedEngineIdsAreNeverReused() {
        PlayerEngines.load(folder)
        val first = PlayerEngines.save(folder, null, "first", "a")!!
        val second = PlayerEngines.save(folder, null, "second", "b")!!
        PlayerEngines.delete(folder, second)
        val third = PlayerEngines.save(folder, null, "third", "c")!!
        assertNotEquals(second, third)
        assertEquals("E2", third)
        assertEquals(first, PlayerEngines.all.first().id)
    }


    @Test fun staleEngineCounterCannotOverwriteAnExistingFile() {
        PlayerEngines.load(folder)
        File(folder, "E0.js").writeText("//! ORIGINAL\noriginal code")
        File(folder, ".next-id").writeText("0")
        PlayerEngines.load(folder)
        val id = PlayerEngines.save(folder, null, "new", "new code")!!
        assertEquals("E1", id)
        assertEquals("original code", File(folder, "E0.js").readText().substringAfter('\n'))
    }

    @Test fun saveRejectsUnknownOrUnsafeUpdateIds() {
        PlayerEngines.load(folder)
        assertNull(PlayerEngines.save(folder, "../escape", "bad", "code"))
        assertNull(PlayerEngines.save(folder, "E99", "missing", "code"))
        assertFalse(File(folder.parentFile, "escape.js").exists())
        val id = PlayerEngines.save(folder, null, "safe", "code")!!
        assertEquals(id, PlayerEngines.save(folder, id, "renamed", "new code"))
        assertEquals("new code", PlayerEngines.find(id)!!.code)
    }

    @Test fun codeIsTakenOutOfAnAiAnswer() {
        assertEquals("function chooseMove(g) { return g.legalMoves[0]; }",
            PlayerEngines.cleanCode("Sure! Here it is:\r\n```javascript\r\nexport default function chooseMove(g) { return g.legalMoves[0]; }\r\n```\r\nHave fun"))
        assertEquals("const a = 1;\nfunction chooseMove(){}", PlayerEngines.cleanCode("export const a = 1;\nexport function chooseMove(){}"))
        assertNotNull(PlayerEngines.problem("")); assertNotNull(PlayerEngines.problem("var a = 1")); assertNull(PlayerEngines.problem("const chooseMove = g => 1"))
    }

    @Test fun codeImportChoosesTheFenceContainingChooseMove() {
        val answer = "Explanation\n```text\nnot code\n```\n```javascript title=bot\nexport default function chooseMove(g) { return g.legalMoves[0]; }\n```"
        assertEquals("function chooseMove(g) { return g.legalMoves[0]; }", PlayerEngines.cleanCode(answer))
        assertEquals("function chooseMove(g){}",
            PlayerEngines.cleanCode("\uFEFF```js\nexport function chooseMove(g){}\n```"))
    }

    @Test fun textSurvivesTheWayIntoThePage() {
        assertEquals("\"a\\\"b\\\\c\\n\\u003c/script\\u003e\\u2028\"", PlayerEngines.quote("a\"b\\c\n</script>\u2028"))
    }

    @Test fun fenIsCorrect() {
        var p = ChessRules.initial()
        assertEquals("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", PlayerEngines.fen(p))
        for (name in listOf("e2e4", "e7e5", "e1e2")) p = ChessRules.apply(p, ChessRules.legal(p).first { ChessRules.uci(it) == name })
        assertEquals("rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPPKPPP/RNBQ1BNR b kq - 1 2", PlayerEngines.fen(p))
        assertTrue("moveTimeMs:5000" in PlayerEngines.question(p, listOf("e2e4"), PlayerEngines.moveTime(600_000), 600_000, 5))
    }

    @Test fun moveBudgetNeverInventsTimeAfterFlagFall() {
        assertEquals(0L, PlayerEngines.moveTime(0L))
        assertEquals(0L, PlayerEngines.moveTime(-50L))
        assertEquals(30L, PlayerEngines.moveTime(1L))
        assertEquals(5_000L, PlayerEngines.moveTime(1_000_000L))
    }

    @Test fun ratingsFollowElo() {
        assertEquals(Record(1516, 1, 1), Record().after(1.0, 1500)); assertEquals(1484, Record().after(0.0, 1500).rating)
        assertEquals(1500, Record().after(.5, 1500).rating); assertEquals(0, Record(streak = 4).after(.5, 1500).streak)
        assertEquals(Record(1600, 2, 5, 1, 3), Record.load("1600,2,5,1,3")); assertEquals(Record(), Record.load("x")); assertEquals(Record(), Record.load("9,-1,0,0,0"))
    }

    @Test fun testQuestionsAreRealPositions() {
        val positions = PlayerEngines.tests.map { game -> game.fold(ChessRules.initial()) { p, name ->
            ChessRules.apply(p, ChessRules.legal(p).firstOrNull { ChessRules.uci(it) == name } ?: throw AssertionError("$name in $game")) } }
        assertTrue(ChessRules.legal(positions[2]).any { it.promotion != ' ' })
        assertTrue(ChessRules.legal(positions[3]).any { val after = ChessRules.apply(positions[3], it); ChessRules.inCheck(after) && ChessRules.legal(after).isEmpty() })
    }

    @Test fun firstMovesAreQuick() {
        assertEquals(700L, PlayerEngines.moveTime(600_000L, 0)); assertEquals(1_500L, PlayerEngines.moveTime(600_000L, 8))
        assertEquals(5_000L, PlayerEngines.moveTime(600_000L, 30)); assertEquals("little time stays little", 50L, PlayerEngines.moveTime(2_000L, 0))
    }
}
