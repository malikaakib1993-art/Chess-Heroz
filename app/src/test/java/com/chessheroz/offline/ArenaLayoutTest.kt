package com.chessheroz.offline

import org.junit.Assert.*
import org.junit.Test

class ArenaLayoutTest {
    @Test fun rejectsInvalidViewportSizes() {
        assertNull(ArenaLayout.calculate(0f, 800f))
        assertNull(ArenaLayout.calculate(400f, 0f))
        assertNull(ArenaLayout.calculate(Float.NaN, 800f))
        assertNull(ArenaLayout.calculate(400f, Float.POSITIVE_INFINITY))
    }

    @Test fun boardAndPlayerBarsStayInsideCommonPhoneViewports() {
        val viewports = listOf(
            320f to 800f,   // narrow phone
            360f to 800f,   // tall phone
            393f to 873f,   // common portrait
            412f to 915f,   // large portrait
            800f to 360f,   // landscape
            640f to 320f    // short landscape
        )
        for ((width, height) in viewports) {
            val layout = requireNotNull(ArenaLayout.calculate(width, height))
            assertTrue("left edge at $width x $height", layout.left >= 0f)
            assertTrue("right edge at $width x $height", layout.left + layout.side <= width + .01f)
            assertTrue("top edge at $width x $height", layout.top >= 0f)
            assertTrue("controls bottom at $width x $height", layout.controlsBottom <= height + .01f)
            assertTrue("status baseline at $width x $height", layout.statusBaseline + layout.side * .012f <= height + .01f)
            assertTrue(layout.boardTop >= layout.top)
            assertTrue(layout.boardBottom > layout.boardTop)
            assertTrue(layout.controlsBottom > layout.boardBottom + layout.bar)
        }
    }

    @Test fun layoutScalesWithoutNegativePlayerBars() {
        for (width in listOf(320f, 360f, 412f, 800f)) {
            for (height in listOf(320f, 640f, 800f, 915f)) {
                val layout = requireNotNull(ArenaLayout.calculate(width, height))
                assertTrue(layout.side > 0f)
                assertTrue(layout.bar > 0f)
                assertTrue(layout.strip > 0f)
            }
        }
    }
}
