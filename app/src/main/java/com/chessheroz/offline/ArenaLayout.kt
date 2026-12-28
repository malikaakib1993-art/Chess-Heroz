package com.chessheroz.offline

import kotlin.math.min

/**
 * Responsive geometry for the Arena match stack. Kept independent of Android Canvas
 * so narrow/tall and short/wide layouts can be covered by JVM unit tests.
 */
internal data class ArenaLayout(
    val side: Float,
    val left: Float,
    val top: Float,
    val bar: Float,
    val strip: Float,
    val boardTop: Float,
    val boardBottom: Float,
    val controlsBottom: Float
) {
    companion object {
        fun calculate(width: Float, height: Float): ArenaLayout? {
            if (!width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f) return null
            val side = min(width, height * .62f)
            val bar = side * .150f
            val strip = side * .170f
            val left = (width - side) / 2f
            val top = ((height - side - bar * 2f - strip) * .42f).coerceAtLeast(0f)
            val boardTop = top + bar
            val boardBottom = boardTop + side
            val controlsBottom = boardBottom + bar + strip
            return ArenaLayout(side, left, top, bar, strip, boardTop, boardBottom, controlsBottom)
        }
    }
}
