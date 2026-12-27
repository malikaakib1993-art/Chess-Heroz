package com.chessheroz.offline

import java.io.File
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** Uses small shell scripts that behave like good, slow, crashing and hanging engines. */
class UciEngineTest {
    private val folder = File.createTempFile("uci", "").let { it.delete(); it.mkdirs(); it }

    @After fun clean() { folder.deleteRecursively() }

    private fun engine(name: String, onGo: String) = UciEngine(File(folder, name).apply {
        writeText("""#!/bin/sh
while read line; do case "${'$'}line" in
 uci) echo "id name T"; echo "option name Hash type spin default 1 min 1 max 9"; echo uciok;;
 isready) echo readyok;;
 setoption*|position*) echo "${'$'}line" >> "$folder/log";;
 stop) echo "bestmove a2a3";;
 quit) exit;;
 go*) $onGo;;
esac; done
""")
        setExecutable(true)
    })

    @Test fun playsAndReportsItsSearch() {
        val e = engine("good", "echo 'info depth 9 seldepth 12 score cp -35 nodes 5 pv e7e5'; echo 'bestmove e7e5 ponder g1f3'")
        assertEquals("e7e5", e.bestMove(listOf("e2e4"), "go depth 1", 5_000)); assertEquals("DEPTH 9  •  -0.35", e.info)
        assertEquals("e7e5", e.bestMove(emptyList(), "go depth 1", 5_000))
        e.close()
        assertNull(e.bestMove(emptyList(), "go depth 1", 5_000))
        val log = File(folder, "log").readText()
        assertTrue(log, "setoption name Hash value 32" in log && "Threads" !in log && "position startpos moves e2e4\n" in log && "position startpos\n" in log)
    }

    @Test fun stopDropsTheResult() {
        val e = engine("slow", ":")
        Thread { Thread.sleep(600); e.stop() }.start()
        assertNull(e.bestMove(emptyList(), "go infinite", 10_000))
        e.close()
    }

    @Test fun brokenEnginesGiveNullQuickly() {
        val start = System.nanoTime()
        assertNull(engine("crash", "exit 1").bestMove(emptyList(), "go depth 1", 10_000))
        assertNull(engine("hang", ":").bestMove(emptyList(), "go depth 1", 500))
        assertNull(UciEngine(File(folder, "missing")).bestMove(emptyList(), "go depth 1", 10_000))
        assertTrue((System.nanoTime() - start) / 1_000_000 < 8_000)
    }

    @Test fun interruptedWaitReturnsNullAndRestoresInterruptFlag() {
        val e = engine("interrupted", ":")
        Thread.currentThread().interrupt()
        try {
            assertNull(e.bestMove(emptyList(), "go infinite", 10_000))
            assertTrue(Thread.currentThread().isInterrupted)
        } finally {
            Thread.interrupted()
            e.close()
        }
    }

    @Test fun ordersFitTheLevelAndTheClock() {
        assertEquals("go depth 1", Engines.order(0, 600_000, 600_000, true, true))
        assertEquals("go movetime 10000", Engines.order(2, 600_000, 9_000, true, true))
        assertEquals("go movetime 225", Engines.order(2, 600_000, 9_000, false, true))
        assertEquals("go movetime 50", Engines.order(2, 100, 9_000, true, true))
        assertEquals("go wtime 600000 btime 10 winc 0 binc 0", Engines.order(0, 600_000, 3, true, false))
    }

    @Test fun everyEngineHasItsOwnFileAndDetails() {
        assertTrue(Engines.all.size >= 10)
        assertEquals(Engines.all.size, Engines.all.map { it.id }.toSet().size)
        assertEquals(emptyList<String>(), Engines.installed(folder.path))
        assertEquals("STOCKFISH", Engines.title("stockfish")); assertEquals("LYRA", Engines.title("LYRA"))
    }
}
