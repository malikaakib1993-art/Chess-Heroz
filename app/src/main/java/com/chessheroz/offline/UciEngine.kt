package com.chessheroz.offline

import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Talks to one engine program over its standard input and output (the UCI protocol).
 * [bestMove] blocks, so it belongs on a worker thread; [stop] and [close] may come from any thread.
 */
internal class UciEngine(private val file: File, private val hashMb: Int = 32) {
    @Volatile private var process: Process? = null
    @Volatile private var closed = false
    @Volatile private var stopped = false
    /** Depth and score of the search in progress, for display. */
    @Volatile var info = ""
        private set
    private val lines = LinkedBlockingQueue<String>()

    private fun send(command: String) {
        val out = process?.outputStream ?: return
        synchronized(out) { out.write((command + "\n").toByteArray()); out.flush() }
    }

    /** Next line that starts with [word], or null when the engine died or took too long. */
    private fun await(word: String, timeoutMs: Long, onLine: (String) -> Unit = {}): String? {
        // UCI callers may pass an effectively unlimited clock; cap the safety timeout
        // before converting milliseconds to nanoseconds to avoid deadline overflow.
        val boundedTimeoutMs = timeoutMs.coerceIn(1L, 15L * 60L * 1_000L)
        val end = System.nanoTime() + boundedTimeoutMs * 1_000_000L
        while (true) {
            val line = try {
                lines.poll(end - System.nanoTime(), TimeUnit.NANOSECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return null
            } ?: return null
            if (line === END) return null
            if (line.startsWith(word)) return line
            onLine(line)
        }
    }

    private fun start(): Boolean {
        if (process != null) return true
        lines.clear()
        val started = ProcessBuilder(file.path).directory(file.parentFile).redirectErrorStream(true).start()
        process = started
        if (closed) { shutDown(); return false }
        Thread({
            try { started.inputStream.bufferedReader().forEachLine { lines.put(it) } } catch (_: java.io.IOException) { }
            lines.put(END)
        }, "uci-${file.name}").apply { isDaemon = true }.start()
        val options = HashSet<String>()
        send("uci")
        await("uciok", 15_000L) { line -> if (line.startsWith("option name ")) options.add(line.removePrefix("option name ").substringBefore(" type")) } ?: return false
        // One thread keeps the phone cool and the match fair.
        val wanted = listOf("Threads" to "1", "Hash" to "$hashMb", "Move Overhead" to "50", "MoveOverhead" to "50", "EnableWeirdTCs" to "true")
        for ((name, value) in wanted) if (name in options) send("setoption name $name value $value")
        send("ucinewgame")
        send("isready")
        return await("readyok", 15_000L) != null
    }

    /** Starts the program, so that loading it is not counted as thinking. Failures show up in [bestMove]. */
    @Synchronized
    fun prepare() {
        if (closed) return
        try { if (!start()) shutDown() } catch (_: java.io.IOException) { shutDown() }
    }

    /**
     * Best move in UCI notation, or null if the search was stopped or the engine does not work.
     * [timeoutMs] is only a safety net for an engine that hangs.
     */
    @Synchronized
    fun bestMove(moves: List<String>, order: String, timeoutMs: Long): String? {
        if (closed) return null
        stopped = false
        info = ""
        try {
            if (!start()) { shutDown(); return null }
            if (stopped || closed) return null
            send("position startpos" + if (moves.isEmpty()) "" else moves.joinToString(" ", " moves "))
            send(order)
            val reply = await("bestmove", timeoutMs) { note(it) }
            if (reply == null) { shutDown(); return null }
            if (stopped) return null
            return reply.split(" ").getOrNull(1)
        } catch (_: java.io.IOException) {
            shutDown()
            return null
        }
    }

    private fun note(line: String) {
        if (!line.startsWith("info ") || " score " !in line || "bound" in line) return
        val words = line.split(" ")
        fun after(word: String) = words.getOrNull(words.indexOf(word) + 1).orEmpty()
        val value = words.getOrNull(words.indexOf("score") + 2)?.toLongOrNull() ?: return
        val magnitude = kotlin.math.abs(value)
        val score = if (after("score") == "mate") "MATE $magnitude" else (if (value >= 0L) "+" else "-") + "%d.%02d".format(java.util.Locale.US, magnitude / 100L, magnitude % 100L)
        info = "DEPTH ${after("depth")}  •  $score"
    }

    /** Ends the current search early; its result is dropped. */
    fun stop() {
        stopped = true
        try { send("stop") } catch (_: java.io.IOException) { }
    }

    private fun shutDown() {
        process?.destroy()
        process = null
    }

    fun close() {
        closed = true
        stopped = true
        shutDown()
    }

    private companion object { val END = String(charArrayOf('E')) }
}
