package com.chessheroz.offline

import java.io.File

/**
 * A bundled chess engine: a separate program with its own authors and licence.
 * [look] is the ruler whose figure stands behind the board, [piece] and [color] make its emblem.
 */
internal class EngineInfo(
    val id: String, val title: String, val version: String, val author: String, val licence: String,
    val source: String, val piece: Char, val color: Int, val look: String
)

internal object Engines {
    const val YOU = "YOU"

    private fun engine(id: String, title: String, version: String, author: String, licence: String, source: String, piece: Char, color: Long, king: Boolean) =
        EngineInfo(id, title, version, author, licence, "https://github.com/$source", piece, color.toInt(), if (king) GothicArt.KING else GothicArt.QUEEN)

    val all = listOf(
        engine("stockfish", "STOCKFISH", "19", "The Stockfish developers", "GPL-3.0", "official-stockfish/Stockfish/tree/sf_19", 'n', 0xff1f7a4d, true),
        engine("reckless", "RECKLESS", "0.9.0", "Arseniy Surkov, Shahin M. Shahin, Styx", "AGPL-3.0", "codedeliveryservice/Reckless/tree/v0.9.0", 'q', 0xffc8321e, false),
        engine("plentychess", "PLENTYCHESS", "8.0.0", "Yoshie2000", "GPL-3.0", "Yoshie2000/PlentyChess/tree/b-v8.0.0", 'r', 0xff2f6fb0, true),
        engine("alexandria", "ALEXANDRIA", "9.1.0", "Zuppa, CJ and contributors", "GPL-3.0", "PGG106/Alexandria/tree/v9.1.0", 'b', 0xffb88a2a, false),
        engine("stormphrax", "STORMPHRAX", "8.0.0", "Ciekce", "GPL-3.0", "Ciekce/Stormphrax/tree/v8.0.0", 'q', 0xff5a4fc0, true),
        engine("caissa", "CAISSA", "2.0", "Michal Witanowski", "MIT", "Witek902/Caissa/tree/2.0", 'q', 0xffa03a7a, false),
        engine("berserk", "BERSERK", "14", "Jay Honnold", "GPL-3.0", "jhonnold/berserk/tree/14", 'n', 0xff8c1a1a, true),
        engine("obsidian", "OBSIDIAN", "16", "Gabriele Lombardo", "GPL-3.0", "gab8192/Obsidian/tree/v16.0", 'r', 0xff55506a, false),
        engine("halogen", "HALOGEN", "16", "Kieren Pearson", "GPL-3.0", "KierenP/Halogen/tree/v16", 'b', 0xff1f8f97, true),
        engine("clover", "CLOVER", "9.1", "Luca Metehau", "GPL-3.0", "lucametehau/CloverEngine/tree/v9.1", 'p', 0xff4f8f2a, false)
    )

    fun find(id: String): EngineInfo? = all.firstOrNull { it.id == id }

    /** Name shown on screen for a player, a ruler or an engine. */
    fun title(id: String): String = find(id)?.title ?: id

    fun file(directory: String, id: String) = File(directory, "lib$id.so")

    /** Engines are left out of small builds, so only those that are really installed are offered. */
    fun installed(directory: String): List<String> = all.map { it.id }.filter { file(directory, it).length() > 0L }

    /**
     * What an engine is told to do. Below Hard it looks only a few moves ahead. On Hard it would spend
     * up to a minute on one move of a ten-minute game; against a person ([limited]) ten seconds are
     * the most, which costs it very little strength. Between engines it manages its clock itself.
     */
    fun order(level: Int, whiteMs: Long, blackMs: Long, white: Boolean, limited: Boolean): String = when {
        limited && level == 0 -> "go depth 1"
        limited && level == 1 -> "go depth 7"
        limited -> "go movetime ${((if (white) whiteMs else blackMs) / 40).coerceIn(50L, 10_000L)}"
        else -> "go wtime ${whiteMs.coerceAtLeast(10L)} btime ${blackMs.coerceAtLeast(10L)} winc 0 binc 0"
    }
}
