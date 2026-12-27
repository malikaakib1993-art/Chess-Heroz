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
internal class Effects {
    enum class Kind { GLOW, SHARD, STAR }

    private class Particle(
        var x: Float, var y: Float, var vx: Float, var vy: Float, val gravity: Float,
        val life: Float, val size: Float, val color: Int, val kind: Kind, var angle: Float, val spin: Float
    ) { var age = 0f }

    private val particles = ArrayList<Particle>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val random = Random(7)
    private val limit = 260
    private var lastTime = -1L

    val active: Boolean get() = particles.isNotEmpty()

    fun clear() = particles.clear()

    private fun range(from: Float, to: Float) = from + random.nextFloat() * (to - from)

    /** Radial burst used when a piece lands. */
    fun burst(x: Float, y: Float, unit: Float, colors: IntArray, count: Int, kind: Kind, speed: Float = 3f, gravity: Float = 0f) {
        repeat(count) {
            if (particles.size >= limit) return
            val direction = range(0f, 6.283f)
            val velocity = unit * speed * range(.35f, 1f)
            particles.add(Particle(x, y, cos(direction) * velocity, sin(direction) * velocity, gravity * unit,
                range(.35f, .85f), unit * range(.05f, .13f), colors[random.nextInt(colors.size)], kind,
                range(0f, 360f), range(-500f, 500f)))
        }
    }

    /** Particles spread over a horizontal span: rising stars for a win, drifting ash for a loss. */
    fun curtain(left: Float, right: Float, y: Float, unit: Float, velocityY: Float, colors: IntArray, count: Int, kind: Kind, life: Float) {
        repeat(count) {
            if (particles.size >= limit) return
            particles.add(Particle(range(left, right), y, unit * range(-.5f, .5f), unit * velocityY * range(.6f, 1.2f), 0f,
                life * range(.6f, 1f), unit * range(.06f, .18f), colors[random.nextInt(colors.size)], kind,
                range(0f, 360f), range(-120f, 120f)))
        }
    }

    fun draw(c: Canvas, now: Long) {
        val dt = if (lastTime < 0) 0f else ((now - lastTime) / 1000f).coerceIn(0f, .05f)
        lastTime = now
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
