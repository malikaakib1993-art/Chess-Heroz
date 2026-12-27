package com.chessheroz.offline

/** Ten minutes for each side. [speed] makes engine matches run faster than real time. */
internal class ChessClock {
    companion object {
        const val START = 600_000L
        fun text(ms: Long): String {
            val left = ms.coerceAtLeast(0L)
            // Whole seconds are rounded up, so the clock shows 0:00 only when the time is really over.
            return if (left < 10_000L) "0:0${left / 1000}.${left / 100 % 10}" else (left / 1000 + if (left % 1000 == 0L) 0 else 1).let { "${it / 60}:${(it % 60).toString().padStart(2, '0')}" }
        }
    }

    private var white = START
    private var black = START
    private var side: Boolean? = null
    private var since = 0L
    var speed = 1
        private set

    val running get() = side != null

    fun reset(whiteMs: Long = START, blackMs: Long = START) { white = whiteMs.coerceAtLeast(0L); black = blackMs.coerceAtLeast(0L); side = null }

    fun left(forWhite: Boolean, now: Long): Long {
        val stored = if (forWhite) white else black
        if (side != forWhite) return stored
        val elapsed = (now - since).coerceAtLeast(0L)
        val multiplier = speed.toLong()
        // Compare before multiplying so a very large elapsed interval cannot overflow.
        return if (elapsed > stored / multiplier) 0L else stored - elapsed * multiplier
    }

    /** Starts the clock of one side; time already used by either side is kept. */
    fun run(forWhite: Boolean, now: Long) { stop(now); side = forWhite; since = now }

    fun stop(now: Long) {
        val current = side ?: return
        val left = left(current, now)
        if (current) white = left else black = left
        side = null
    }

    /** Stops the clock and sets one side's remaining time to a measured value. */
    fun settle(forWhite: Boolean, leftMs: Long) {
        side = null
        if (forWhite) white = leftMs.coerceAtLeast(0L) else black = leftMs.coerceAtLeast(0L)
    }

    fun setSpeed(value: Int, now: Long) {
        val current = side
        stop(now)
        speed = value.coerceAtLeast(1)
        if (current != null) run(current, now)
    }

    /** The side whose time is over, or null. */
    fun fallen(now: Long): Boolean? = side?.takeIf { left(it, now) <= 0L }
}
