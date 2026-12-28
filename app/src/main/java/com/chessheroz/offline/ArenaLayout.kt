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
    val controlsBottom: Float,
    val statusBaseline: Float
) {
    companion object {
        fun calculate(width: Float, height: Float): ArenaLayout? {
            if (!width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f) return null
            val side = min(width, height * .62f)
            val bar = side * .150f
            val strip = side * .170f
            val left = (width - side) / 2f
            val stackHeight = side + bar * 2f + strip
            // Reserve a readable status line below the controls, even on short landscape screens.
            val maxTop = (height - stackHeight - side * .09f).coerceAtLeast(0f)
            val top = ((height - stackHeight) * .42f).coerceAtLeast(0f).coerceAtMost(maxTop)
            val boardTop = top + bar
            val boardBottom = boardTop + side
            val controlsBottom = boardBottom + bar + strip
            val statusBaseline = controlsBottom + side * .055f
            return ArenaLayout(side, left, top, bar, strip, boardTop, boardBottom, controlsBottom, statusBaseline)
        }
    }
}
