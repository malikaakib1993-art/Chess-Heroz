package com.chessheroz.offline

import java.io.File
import java.io.IOException

/** A chess engine added by the player: JavaScript with a function chooseMove(game). [color] marks it in lists and matches. */
internal class PlayerEngine(val id: String, val title: String, val code: String, val color: Int)

internal object PlayerEngines {
    const val MAX_ENGINES = 9
    const val MAX_CODE = 100_000

    /** Games before the test questions: start, middle game, a pawn that can promote, and a mate in one. */
    val tests: List<List<String>> = listOf("", "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 d2d3 f8c5", "d2d4 c7c5 d4c5 b7b5 c5b6 d8c7 b6a7 g8f6", "e2e4 e7e5 d1h5 b8c6 f1c4 g8f6")
        .map { if (it.isEmpty()) emptyList() else it.split(" ") }

    @Volatile var all: List<PlayerEngine> = emptyList()

    private val colors = intArrayOf(0xff1f7a4d.toInt(), 0xffc8321e.toInt(), 0xff2f6fb0.toInt(), 0xffb88a2a.toInt(), 0xff5a4fc0.toInt(), 0xffa03a7a.toInt(), 0xff8c1a1a.toInt(), 0xff1f8f97.toInt(), 0xff4f8f2a.toInt())

    fun find(id: String): PlayerEngine? = all.firstOrNull { it.id == id }

    fun load(folder: File) {
        all = folder.listFiles().orEmpty()
            .filter { it.isFile && it.name.matches(Regex("E\\d{1,6}\\.js")) && it.length() in 1..(MAX_CODE + 256).toLong() }
            .sortedBy { number(it.name) }.take(MAX_ENGINES).mapNotNull { file ->
                val text = try { file.readText() } catch (_: IOException) { return@mapNotNull null }
                val split = text.indexOf('\n')
                if (split < 0 || text.length - split - 1 > MAX_CODE) return@mapNotNull null
                val title = text.substring(0, split).removePrefix("//! ").trim()
                info(file.name.removeSuffix(".js"), cleanTitle(title), text.substring(split + 1))
            }
    }

    private fun number(name: String) = name.filter { it.isDigit() }.toInt()

    private fun info(id: String, title: String, code: String): PlayerEngine {
        val n = number(id)
        return PlayerEngine(id, title, code, colors[n % colors.size])
    }

    /** Stores a new engine, or a new version of [id]; returns its id, or null if it cannot be stored. */
    fun save(folder: File, id: String?, title: String, code: String): String? {
        if (code.length > MAX_CODE || (id == null && all.size >= MAX_ENGINES)) return null
        val name = if (id != null) {
            if (!id.matches(Regex("E\\d{1,6}")) || find(id) == null || !File(folder, "$id.js").isFile) return null
            id
        } else {
            try {
                folder.mkdirs()
                val counter = File(folder, ".next-id")
                val nextOnDisk = folder.listFiles().orEmpty().mapNotNull { file ->
                    Regex("^E(\\d{1,6})\\.js$").matchEntire(file.name)?.groupValues?.get(1)?.toIntOrNull()
                }.maxOrNull()?.plus(1) ?: 0
                val next = maxOf(counter.takeIf { it.isFile }?.readText()?.trim()?.toIntOrNull() ?: 0, nextOnDisk)
                if (next !in 0..999_999) return null
                counter.writeText((next + 1).toString())
                "E$next"
            } catch (_: IOException) { return null }
        }
        try {
            folder.mkdirs()
            val draft = File(folder, "$name.tmp")
            draft.writeText("//! ${cleanTitle(title)}\n$code")
            if (!draft.renameTo(File(folder, "$name.js"))) { draft.delete(); return null }
        } catch (_: IOException) { File(folder, "$name.tmp").delete(); return null }
        load(folder)
        return name
    }

    fun delete(folder: File, id: String) {
        if (find(id) == null) return
        File(folder, "$id.js").delete()
        load(folder)
    }

    /** Names travel to other phones and into saved tournaments, so only plain characters stay. */
    fun cleanTitle(text: String): String = text.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' || it == ' ' || it == '-' }
        .trim().replace(Regex(" +"), " ").take(14).trim().ifEmpty { "MY ENGINE" }

    /** AI answers often wrap the code in Markdown fences or talk around it. */
    fun cleanCode(text: String): String {
        val plain = text.replace("\r\n", "\n").trim().removePrefix("\uFEFF")
        val fenced = Regex("```[^\\n]*\\n(.*?)```", RegexOption.DOT_MATCHES_ALL).findAll(plain).map { it.groupValues[1] }.toList()
        val code = fenced.firstOrNull { "chooseMove" in it } ?: plain
        return code.replace(Regex("(?m)^\\s*export\\s+(default\\s+)?(?=(async\\s+)?function|const|let|var|class)"), "").trim()
    }

    /** What is wrong with the code at first sight, or null. */
    fun problem(code: String): String? = when {
        code.isBlank() -> "Paste the code of your engine first."
        code.length > MAX_CODE -> "The code is too long (limit ${MAX_CODE / 1000} KB)."
        !Regex("\\bchooseMove\\b").containsMatchIn(code) -> "The code has no function chooseMove(game). Use the AI prompt, it asks for one."
        else -> null
    }

    /** Text as a JavaScript string that is also safe inside a page. */
    fun quote(text: String): String = buildString(text.length + 16) {
        append('"')
        for (ch in text) when (ch) {
            '\\' -> append("\\\\"); '"' -> append("\\\""); '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t")
            '<', '>', '\u2028', '\u2029' -> append("\\u%04x".format(ch.code))
            else -> if (ch < ' ') append("\\u%04x".format(ch.code)) else append(ch)
        }
        append('"')
    }

    /** The game as an engine sees it. */
    fun question(position: Position, moves: List<String>, moveMs: Long, leftMs: Long, otherMs: Long): String {
        fun list(items: List<String>) = items.joinToString(",", "[", "]") { "\"$it\"" }
        return "{fen:\"${fen(position)}\",legalMoves:${list(ChessRules.legal(position).map { ChessRules.uci(it) })},moves:${list(moves)}," +
            "white:${position.white},moveTimeMs:$moveMs,timeLeftMs:$leftMs,opponentTimeMs:$otherMs}"
    }

    /** Share of the clock for one move: about a fortieth, at most five seconds and less in the opening. */
    fun moveTime(leftMs: Long, ply: Int = Int.MAX_VALUE): Long = if (leftMs <= 0L) 0L else (leftMs / 40).coerceIn(30L, 5_000L).coerceAtMost(openingTime(ply))

    /** Longest thinking time after [ply] half-moves: the first moves are quick, then it grows to the full time. */
    fun openingTime(ply: Int): Long = when { ply < 8 -> 700L; ply < 14 -> 1_500L; ply < 20 -> 3_000L; else -> 5_000L }

    fun fen(p: Position): String {
        val rows = (0..7).joinToString("/") { r ->
            p.board.concatToString(r * 8, r * 8 + 8).replace(Regex(" +")) { it.value.length.toString() }
        }
        val castling = "KQkq".filterIndexed { i, _ -> p.castle and (1 shl i) != 0 }.ifEmpty { "-" }
        val ep = if (p.ep < 0) "-" else "abcdefgh"[p.ep % 8].toString() + (8 - p.ep / 8)
        return "$rows ${if (p.white) "w" else "b"} $castling $ep ${p.half} ${p.full}"
    }
}
