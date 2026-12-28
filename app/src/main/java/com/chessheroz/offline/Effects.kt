package com.chessheroz.offline

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal fun withAlpha(color: Int, alpha: Float): Int =
    (color and 0x00ffffff) or ((alpha.coerceIn(0f, 1f) * 255f).toInt() shl 24)

internal fun easeOut(t: Float): Float { val u = 1f - t.coerceIn(0f, 1f); return 1f - u * u * u }

/** Small particle system. All sizes are pixels, all times are seconds. */
internal class Effects(seed: Int = 7) {
    enum class Kind { GLOW, SHARD, STAR }

    private class Particle(
        var x: Float, var y: Float, var vx: Float, var vy: Float, val gravity: Float,
        val life: Float, val size: Float, val color: Int, val kind: Kind, var angle: Float, val spin: Float
    ) { var age = 0f }

    private val particles = ArrayList<Particle>()
    // Lazy so the simulation/emitter logic can be unit-tested on the JVM without Android graphics stubs.\n    private val paint by lazy { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val random = Random(seed)
    private val limit = 260
    private var lastTime = -1L

    val active: Boolean get() = particles.isNotEmpty()
    /** Useful for keeping several independent effects within a predictable frame budget. */
    val particleCount: Int get() = particles.size
    val capacity: Int get() = limit

    fun clear() {
        particles.clear()
        lastTime = -1L
    }

    private fun range(from: Float, to: Float) = from + random.nextFloat() * (to - from)
    private fun room(requested: Int) = requested.coerceAtLeast(0).coerceAtMost(limit - particles.size)
    private fun valid(vararg values: Float) = values.all { it.isFinite() }

    /** Radial burst used when a piece lands. Invalid or empty palettes are safely ignored. */
    fun burst(x: Float, y: Float, unit: Float, colors: IntArray, count: Int, kind: Kind, speed: Float = 3f, gravity: Float = 0f) {
        if (colors.isEmpty() || !valid(x, y, unit, speed, gravity) || unit <= 0f || speed < 0f) return
        repeat(room(count)) {
            val direction = range(0f, 6.283f)
            val velocity = unit * speed * range(.35f, 1f)
            particles.add(Particle(x, y, cos(direction) * velocity, sin(direction) * velocity, gravity * unit,
                range(.35f, .85f), unit * range(.05f, .13f), colors[random.nextInt(colors.size)], kind,
                range(0f, 360f), range(-500f, 500f)))
        }
    }

    /** Particles spread over a horizontal span: rising stars for a win, drifting ash for a loss. */
    fun curtain(left: Float, right: Float, y: Float, unit: Float, velocityY: Float, colors: IntArray, count: Int, kind: Kind, life: Float) {
        if (colors.isEmpty() || !valid(left, right, y, unit, velocityY, life) || right < left || unit <= 0f || life <= 0f) return
        repeat(room(count)) {
            particles.add(Particle(range(left, right), y, unit * range(-.5f, .5f), unit * velocityY * range(.6f, 1.2f), 0f,
                life * range(.6f, 1f), unit * range(.06f, .18f), colors[random.nextInt(colors.size)], kind,
                range(0f, 360f), range(-120f, 120f)))
        }
    }

    /**
     * Seeds a fine luminous trail between two board points. Even spacing keeps the path readable
     * at different frame sizes; a little normal-direction drift prevents it looking like a dotted ruler.
     */
    fun trail(
        x1: Float, y1: Float, x2: Float, y2: Float, unit: Float, colors: IntArray,
        count: Int, kind: Kind = Kind.GLOW, spread: Float = .12f, life: Float = .55f
    ) {
        if (colors.isEmpty() || !valid(x1, y1, x2, y2, unit, spread, life) || unit <= 0f || spread < 0f || life <= 0f) return
        val amount = room(count)
        if (amount == 0) return
        val dx = x2 - x1
        val dy = y2 - y1
        val length = kotlin.math.sqrt(dx * dx + dy * dy)
        val nx = if (length > .001f) -dy / length else 0f
        val ny = if (length > .001f) dx / length else -1f
        repeat(amount) { index ->
            val t = (index + .5f) / amount
            val offset = unit * spread * range(-1f, 1f)
            val drift = unit * range(.08f, .28f)
            particles.add(Particle(
                x1 + dx * t + nx * offset, y1 + dy * t + ny * offset,
                nx * drift, ny * drift, 0f, life * range(.75f, 1.15f),
                unit * range(.035f, .075f), colors[random.nextInt(colors.size)], kind,
                range(0f, 360f), range(-100f, 100f)
            ))
        }
    }

    /** Uniform outward ring, useful for a check, promotion or a strong capture landing. */
    fun ring(
        x: Float, y: Float, radius: Float, unit: Float, colors: IntArray, count: Int,
        kind: Kind = Kind.STAR, speed: Float = 2.5f, life: Float = .65f
    ) {
        if (colors.isEmpty() || !valid(x, y, radius, unit, speed, life) || radius < 0f || unit <= 0f || speed < 0f || life <= 0f) return
        val amount = room(count)
        if (amount == 0) return
        repeat(amount) { index ->
            val direction = index * (6.2831853f / amount) + range(-.08f, .08f)
            val start = (radius + unit * range(-.06f, .06f)).coerceAtLeast(0f)
            val velocity = unit * speed * range(.75f, 1.15f)
            particles.add(Particle(
                x + cos(direction) * start, y + sin(direction) * start,
                cos(direction) * velocity, sin(direction) * velocity, 0f,
                life * range(.75f, 1.15f), unit * range(.045f, .095f),
                colors[random.nextInt(colors.size)], kind, direction * 57.2958f, range(-180f, 180f)
            ))
        }
    }

    fun draw(c: Canvas, now: Long) {
        val dt = if (lastTime < 0) 0f else ((now - lastTime).coerceAtLeast(0L) / 1000f).coerceAtMost(.05f)
        if (lastTime < 0 || now > lastTime) lastTime = now
        val iterator = particles.iterator()
        while (iterator.hasNext()) {
            val p = iterator.next()
            p.age += dt
            if (p.age >= p.life) { iterator.remove(); continue }
            p.vy += p.gravity * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.angle += p.spin * dt
            val fade = 1f - p.age / p.life
            when (p.kind) {
                Kind.GLOW -> {
                    paint.color = withAlpha(p.color, fade * .22f)
                    c.drawCircle(p.x, p.y, p.size * 2.4f, paint)
                    paint.color = withAlpha(p.color, fade)
                    c.drawCircle(p.x, p.y, p.size * .7f, paint)
                }
                Kind.SHARD -> {
                    paint.color = withAlpha(p.color, fade)
                    c.drawPath(polygon(p.x, p.y, p.size * 1.6f, p.size * .7f, 3, p.angle), paint)
                }
                Kind.STAR -> {
                    paint.color = withAlpha(p.color, fade)
                    c.drawPath(polygon(p.x, p.y, p.size * 1.5f, p.size * .4f, 4, p.angle), paint)
                }
            }
        }
    }

    companion object {
        /** Star polygon with [points] tips. */
        fun polygon(x: Float, y: Float, outer: Float, inner: Float, points: Int, degrees: Float) = Path().apply {
            for (i in 0 until points * 2) {
                val angle = Math.toRadians((degrees + i * 180f / points).toDouble())
                val radius = if (i % 2 == 0) outer else inner
                val px = x + cos(angle).toFloat() * radius
                val py = y + sin(angle).toFloat() * radius
                if (i == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
    }
}
