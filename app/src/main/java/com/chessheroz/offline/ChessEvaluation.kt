package com.chessheroz.offline

/**
 * Lightweight positional evaluation for the built-in engine.
 * Scores are from White's perspective; positive values favour White.
 */
internal object ChessEvaluation {
    private fun value(piece: Char): Int = when (piece.lowercaseChar()) {
        'p' -> 100
        'n' -> 320
        'b' -> 335
        'r' -> 500
        'q' -> 900
        'k' -> 20_000
        else -> 0
    }

    internal fun isolatedPawnPenalty(pawnsByFile: IntArray, file: Int): Int {
        require(pawnsByFile.size == 8) { "Pawn file counts must contain exactly 8 files" }
        require(file in 0..7) { "File must be between 0 and 7" }
        val count = pawnsByFile[file]
        if (count <= 0) return 0
        val left = file > 0 && pawnsByFile[file - 1] > 0
        val right = file < 7 && pawnsByFile[file + 1] > 0
        return if (!left && !right) count * 12 else 0
    }

    internal fun rookFileBonus(hasFriendlyPawn: Boolean, hasEnemyPawn: Boolean): Int =
        if (hasFriendlyPawn) 0 else if (hasEnemyPawn) 10 else 18

    internal fun kingPawnShieldBonus(board: CharArray, kingSquare: Int): Int {
        require(board.size == 64) { "A chess board must contain exactly 64 squares" }
        require(kingSquare in 0..63) { "Square must be between 0 and 63" }
        val king = board[kingSquare]
        if (king.lowercaseChar() != 'k') return 0
        val forward = if (king.isUpperCase()) -1 else 1
        val shieldRow = kingSquare / 8 + forward
        if (shieldRow !in 0..7) return 0
        val file = kingSquare % 8
        var shieldPawns = 0
        for (shieldFile in (file - 1).coerceAtLeast(0)..(file + 1).coerceAtMost(7)) {
            val pawn = board[shieldRow * 8 + shieldFile]
            if (pawn == if (king.isUpperCase()) 'P' else 'p') shieldPawns++
        }
        return shieldPawns * 10 - if (shieldPawns == 0) 12 else 0
    }

    internal fun passedPawnBonus(board: CharArray, square: Int): Int {
        require(board.size == 64) { "A chess board must contain exactly 64 squares" }
        require(square in 0..63) { "Square must be between 0 and 63" }
        val pawn = board[square]
        if (pawn.lowercaseChar() != 'p') return 0
        val side = if (pawn.isUpperCase()) 0 else 1
        val sign = if (side == 0) 1 else -1
        val row = square / 8
        val file = square % 8
        for (enemySquare in board.indices) {
            val enemy = board[enemySquare]
            if (enemy.lowercaseChar() != 'p' || enemy.isUpperCase() == pawn.isUpperCase()) continue
            val enemyRow = enemySquare / 8
            val enemyFile = enemySquare % 8
            val ahead = if (side == 0) enemyRow < row else enemyRow > row
            if (ahead && kotlin.math.abs(enemyFile - file) <= 1) return 0
        }
        val advance = if (side == 0) 6 - row else row - 1
        return sign * (12 + advance * advance * 3)
    }

    fun whiteScore(board: CharArray): Int {
        require(board.size == 64) { "A chess board must contain exactly 64 squares" }
        var score = 0
        val pawns = Array(2) { IntArray(8) }
        val bishops = IntArray(2)
        val rooks = Array(2) { mutableListOf<Int>() }
        var nonPawnMaterial = 0

        for (square in board.indices) {
            val piece = board[square]
            if (piece == ' ') continue
            val side = if (piece.isUpperCase()) 0 else 1
            val sign = if (side == 0) 1 else -1
            val row = square / 8
            val file = square % 8
            val center = 7 - ((kotlin.math.abs(7 - 2 * row) + kotlin.math.abs(7 - 2 * file)) / 2)
            val kind = piece.lowercaseChar()
            score += sign * value(piece)
            when (kind) {
                'p' -> {
                    pawns[side][file]++
                    val advance = if (side == 0) 6 - row else row - 1
                    score += sign * (advance * 7 + center * 2)
                }
                'n' -> { nonPawnMaterial += 320; score += sign * center * 7 }
                'b' -> { nonPawnMaterial += 335; bishops[side]++; score += sign * center * 4 }
                'r' -> { nonPawnMaterial += 500; rooks[side].add(file) }
                'q' -> { nonPawnMaterial += 900; score += sign * center * 2 }
                'k' -> Unit
            }
        }

        for (side in 0..1) {
            val sign = if (side == 0) 1 else -1
            for (file in 0..7) {
                val count = pawns[side][file]
                if (count > 1) score -= sign * (count - 1) * 14
                score -= sign * isolatedPawnPenalty(pawns[side], file)
            }
            if (bishops[side] >= 2) score += sign * 28
            for (file in rooks[side]) {
                score += sign * rookFileBonus(
                    hasFriendlyPawn = pawns[side][file] > 0,
                    hasEnemyPawn = pawns[1 - side][file] > 0
                )
            }
        }

        // Reward passed pawns according to how close they are to promotion.
        for (square in board.indices) {
            score += passedPawnBonus(board, square)
        }

        // In the middlegame, reward a compact pawn shield around the king.
        if (nonPawnMaterial > 2_600) {
            for (square in board.indices) {
                val king = board[square]
                if (king.lowercaseChar() != 'k') continue
                val sign = if (king.isUpperCase()) 1 else -1
                score += sign * kingPawnShieldBonus(board, square)
            }
        }

        // In simplified positions the king should become an active piece.
        if (nonPawnMaterial <= 2_600) {
            for (square in board.indices) {
                val king = board[square]
                if (king.lowercaseChar() != 'k') continue
                val side = if (king.isUpperCase()) 0 else 1
                val sign = if (side == 0) 1 else -1
                val row = square / 8
                val file = square % 8
                val centerDistance = kotlin.math.abs(7 - 2 * row) + kotlin.math.abs(7 - 2 * file)
                score += sign * (14 - centerDistance) * 3
            }
        }
        return score
    }
}
