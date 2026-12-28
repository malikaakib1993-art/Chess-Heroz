package com.chessheroz.offline

import android.graphics.*
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Original dark gothic artwork. Scenes and characters are paintings made for this game; pieces, frames and icons are drawn in code. */
internal class GothicArt(private val resources: android.content.res.Resources) {
    companion object {
        val INK = 0xff080405.toInt()
        val IVORY = 0xfff7e7cb.toInt()
        val MUTED = 0xffbf9d78.toInt()
        val GOLD = 0xffe2a951.toInt()
        val CRIMSON = 0xffc0151f.toInt()
        val FLAME = 0xffff4a3d.toInt()
        val GLOW = 0xffffd27a.toInt()
        const val QUEEN = "LYRA"
        const val KING = "ORION"
        /** The player's own portrait. */
        const val PLAYER = "YOU"
    }

    /** Android multiplies a gradient by the alpha of the last colour, so alpha is reset before each gradient. */
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val t = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val serif = Typeface.create("serif", Typeface.BOLD)
    private val sans = Typeface.create("sans-serif", Typeface.NORMAL)
    private val sansBold = Typeface.create("sans-serif", Typeface.BOLD)

    private val pieces = HashMap<String, Bitmap>()

    // ---------------------------------------------------------------- text

    fun label(c: Canvas, value: String, x: Float, y: Float, size: Float, color: Int, maxWidth: Float = Float.MAX_VALUE,
              heading: Boolean = false, bold: Boolean = false, left: Boolean = false, metal: Boolean = false) {
        t.textAlign = if (left) Paint.Align.LEFT else Paint.Align.CENTER
        t.typeface = if (heading) serif else if (bold) sansBold else sans
        t.textSize = size
        val width = t.measureText(value)
        if (width > maxWidth) t.textSize = size * maxWidth / width
        t.color = color
        if (metal) {
            t.color = withAlpha(INK, (color ushr 24) / 255f)
            c.drawText(value, x + t.textSize * .035f, y + t.textSize * .05f, t)
            t.color = color
            t.shader = LinearGradient(0f, y - t.textSize * .78f, 0f, y + t.textSize * .08f,
                intArrayOf(0xfffff0b8.toInt(), 0xfff0b952.toInt(), 0xff9a5a1c.toInt(), 0xffffdc8c.toInt()), floatArrayOf(0f, .42f, .60f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawText(value, x, y, t)
        t.shader = null
    }

    /** Width of [value] in the heading typeface. */
    fun width(value: String, size: Float): Float { t.typeface = serif; t.textSize = size; return t.measureText(value) }

    // ---------------------------------------------------------------- scenery

    /** Decoded paintings. Only the two most recent backgrounds are kept, because each needs about 8 MB. */
    private val paintings = HashMap<Int, Bitmap>()
    private val recentScenes = ArrayList<Int>()
    private val target = RectF()
    private val source = Rect()

    private fun painting(id: Int): Bitmap? = paintings[id] ?: try {
        BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inScaled = false })?.also { paintings[id] = it }
    } catch (_: OutOfMemoryError) { null }

    enum class Scene(val image: Int) {
        HOME(R.drawable.bg_home), MATCH(R.drawable.bg_match), TITLE(R.drawable.bg_title), VICTORY(R.drawable.bg_victory), DEFEAT(R.drawable.bg_defeat)
    }

    /** Fills the screen with a painted scene; [animated] adds a slow camera drift, flickering light, smoke and embers. */
    fun background(c: Canvas, w: Int, h: Int, now: Long, dim: Float, animated: Boolean, scene: Scene = Scene.HOME, alpha: Float = 1f) {
        val fw = w.toFloat(); val fh = h.toFloat(); val s = now / 1000f
        recentScenes.remove(scene.image); recentScenes.add(scene.image)
        while (recentScenes.size > 2) paintings.remove(recentScenes.removeAt(0))
        val image = painting(scene.image)
        if (image == null) { p.color = INK; c.drawRect(0f, 0f, fw, fh, p) } else {
            val zoom = if (animated) 1.035f + .03f * sin(s * .16f) else 1f
            val scale = maxOf(fw / image.width, fh / image.height) * zoom
            val iw = image.width * scale; val ih = image.height * scale
            val left = (fw - iw) / 2f + (if (animated) sin(s * .11f) * fw * .010f else 0f)
            val top = (fh - ih) / 2f
            target.set(left, top, left + iw, top + ih)
            bitmapPaint.isFilterBitmap = true
            bitmapPaint.alpha = (alpha * 255f).toInt()
            c.drawBitmap(image, null, target, bitmapPaint)
            bitmapPaint.alpha = 255
            if (animated) {
                fun light(x: Float, y: Float, radius: Float, color: Int, strength: Float) {
                    val cx = left + iw * x; val cy = top + ih * y; val r = iw * radius
                    p.style = Paint.Style.FILL
                    p.alpha = 255; p.shader = RadialGradient(cx, cy, r, withAlpha(color, strength * alpha), withAlpha(color, 0f), Shader.TileMode.CLAMP)
                    c.drawCircle(cx, cy, r, p)
                    p.shader = null
                }
                fun flicker(seed: Float) = .5f + .25f * sin(s * 9f + seed) + .25f * sin(s * 13.7f + seed * 2.3f)
                when (scene) {
                    Scene.HOME -> {
                        light(.065f, .67f, .20f, 0xffff7a20.toInt(), .20f + .30f * flicker(0f))
                        light(.935f, .67f, .20f, 0xffff7a20.toInt(), .20f + .30f * flicker(4f))
                        light(.62f, .155f, .42f, 0xffff3a30.toInt(), .12f + .08f * sin(s * .9f))
                    }
                    Scene.TITLE -> light(.50f, .54f, .62f, 0xffff2a20.toInt(), .14f + .12f * sin(s * 1.4f))
                    Scene.VICTORY -> light(.50f, .25f, .60f, GLOW, .22f + .14f * sin(s * 2.1f))
                    Scene.DEFEAT -> light(.70f, .12f, .50f, 0xffd04a58.toInt(), .12f + .08f * sin(s * .8f))
                    Scene.MATCH -> light(.50f, .28f, .50f, 0xffff2a38.toInt(), .10f + .08f * sin(s * 1.1f))
                }
            }
        }
        if (animated && scene != Scene.DEFEAT) {
            if (scene == Scene.HOME) for (band in 0..2) smoke(c, fw, fh, s, band)
            for (i in 0..25) {
                val phase = (s * (.05f + i % 5 * .013f) + i * .137f) % 1f
                val x = fw * ((i * .291f + .05f) % 1f) + sin(s * 1.3f + i) * fw * .03f
                val y = fh * (1.02f - phase * .95f)
                val glow = sin(phase * 3.1416f) * (.65f + .35f * sin(s * 7f + i * 2f)) * alpha
                p.color = withAlpha(0xffff5a28.toInt(), glow * .22f); c.drawCircle(x, y, fw * .010f, p)
                p.color = withAlpha(if (i % 3 == 0) GLOW else 0xffff7a38.toInt(), glow)
                c.drawPath(Effects.polygon(x, y, fw * (.004f + i % 4 * .0012f), fw * .002f, 2, s * 60f + i * 40f), p)
            }
        }
        if (dim > 0f) { p.color = withAlpha(INK, dim); c.drawRect(0f, 0f, fw, fh, p) }
    }

    /** Slow red silk of smoke near the bottom of the screen. */
    private fun smoke(c: Canvas, w: Float, h: Float, s: Float, band: Int) {
        val base = h * (.80f + band * .075f)
        fun wave(x: Float) = sin(x * 4f + s * (.3f + band * .1f) + band * 2f) * h * .026f + sin(x * 9f - s * .4f) * h * .008f
        p.alpha = 255; p.shader = LinearGradient(0f, base - h * .03f, 0f, base + h * .10f, intArrayOf(0x00c0151f, withAlpha(CRIMSON, .24f + .05f * sin(s + band)), 0x00c0151f), floatArrayOf(0f, .3f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(Path().apply {
            moveTo(0f, base + wave(0f))
            for (i in 1..20) lineTo(w * i / 20f, base + wave(i / 20f))
            for (i in 20 downTo 0) lineTo(w * i / 20f, base + h * .09f + wave(i / 20f + .3f))
            close()
        }, p)
        p.shader = null
    }

    // ---------------------------------------------------------------- panels and buttons

    /** Rectangle with cut corners, the shared shape of every panel and button. */
    private fun cut(r: RectF, size: Float) = Path().apply {
        moveTo(r.left + size, r.top); lineTo(r.right - size, r.top); lineTo(r.right, r.top + size)
        lineTo(r.right, r.bottom - size); lineTo(r.right - size, r.bottom); lineTo(r.left + size, r.bottom)
        lineTo(r.left, r.bottom - size); lineTo(r.left, r.top + size); close()
    }

    private fun goldEdge(r: RectF) = LinearGradient(r.left, r.top, r.right, r.bottom,
        intArrayOf(0xffffe6a0.toInt(), 0xffa86524.toInt(), 0xfff5c668.toInt(), 0xff7c4314.toInt()), floatArrayOf(0f, .35f, .65f, 1f), Shader.TileMode.CLAMP)

    /** Dark lacquer plate in a gold frame; the active version is red glass. */
    fun panel(c: Canvas, r: RectF, w: Float, active: Boolean = false, solid: Boolean = false) {
        val shape = cut(r, minOf(r.height() * .30f, w * .04f))
        p.style = Paint.Style.FILL
        val alpha = if (solid) 1f else .90f
        val fill = if (active) intArrayOf(0xffd01a26.toInt(), 0xff7c0812.toInt(), 0xff4a040a.toInt())
            else intArrayOf(withAlpha(0xff2b1a1b.toInt(), alpha), withAlpha(0xff150b0d.toInt(), alpha), withAlpha(0xff0b0506.toInt(), alpha))
        p.alpha = 255; p.shader = LinearGradient(r.left, r.top, r.left, r.bottom, fill, floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(shape, p)
        p.alpha = 255; p.shader = goldEdge(r)
        p.style = Paint.Style.STROKE
        p.strokeWidth = w * (if (active) .0075f else .0045f)
        c.drawPath(shape, p)
        p.shader = null
        val m = w * .011f
        if (r.height() > m * 5f) {
            p.strokeWidth = w * .0016f; p.color = if (active) 0x88ffb0a0.toInt() else 0x66c98f45
            c.drawPath(cut(RectF(r.left + m, r.top + m, r.right - m, r.bottom - m), minOf(r.height() * .24f, w * .034f)), p)
        }
        p.style = Paint.Style.FILL
    }

    fun gem(c: Canvas, x: Float, y: Float, s: Float) {
        fun diamond(k: Float) = Path().apply { moveTo(x, y - s * 1.25f * k); lineTo(x + s * k, y); lineTo(x, y + s * 1.25f * k); lineTo(x - s * k, y); close() }
        p.style = Paint.Style.FILL
        p.alpha = 255; p.shader = LinearGradient(x - s, y - s, x + s, y + s, intArrayOf(0xffffe6a0.toInt(), 0xff8a4d18.toInt()), null, Shader.TileMode.CLAMP)
        c.drawPath(diamond(1f), p)
        p.alpha = 255; p.shader = LinearGradient(x, y - s, x, y + s, intArrayOf(0xffff6a5e.toInt(), 0xffc20f1c.toInt(), 0xff5c040c.toInt()), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(diamond(.72f), p)
        p.shader = null
        p.color = 0xaaffd0c4.toInt()
        c.drawPath(Path().apply { moveTo(x, y - s * .75f); lineTo(x - s * .5f, y - s * .05f); lineTo(x - s * .12f, y - s * .2f); close() }, p)
    }

    /** Crown icon, the game's reward currency. */
    fun crown(c: Canvas, x: Float, y: Float, s: Float) {
        p.style = Paint.Style.FILL
        p.alpha = 255; p.shader = LinearGradient(x, y - s, x, y + s, intArrayOf(0xfffff0b8.toInt(), 0xffe9ae4a.toInt(), 0xff9a5a1c.toInt()), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(Path().apply {
            moveTo(x - s * .82f, y + s * .45f); lineTo(x - s, y - s * .5f); lineTo(x - s * .45f, y - s * .02f); lineTo(x, y - s * .85f)
            lineTo(x + s * .45f, y - s * .02f); lineTo(x + s, y - s * .5f); lineTo(x + s * .82f, y + s * .45f); close()
        }, p)
        c.drawRect(x - s * .82f, y + s * .56f, x + s * .82f, y + s * .78f, p)
        p.shader = null
        gem(c, x, y + s * .12f, s * .20f)
    }

    /** Padlock; [open] runs from 0 (closed) to 1 (shackle raised). */
    fun lock(c: Canvas, x: Float, y: Float, s: Float, open: Float) {
        if (s < 1f) return
        val body = RectF(x - s * .72f, y - s * .10f, x + s * .72f, y + s)
        val lift = s * .42f * open
        c.save()
        c.rotate(-24f * open, x + s * .44f, y)
        p.style = Paint.Style.STROKE; p.strokeWidth = s * .22f; p.shader = null; p.color = 0xff9c8a78.toInt()
        c.drawPath(Path().apply {
            moveTo(x - s * .44f, y + s * .05f - lift); lineTo(x - s * .44f, y - s * .42f - lift)
            cubicTo(x - s * .44f, y - s * 1.12f - lift, x + s * .44f, y - s * 1.12f - lift, x + s * .44f, y - s * .42f - lift); lineTo(x + s * .44f, y + s * .05f - lift)
        }, p)
        c.restore()
        p.style = Paint.Style.FILL
        p.alpha = 255; p.shader = goldEdge(body); c.drawRoundRect(body, s * .18f, s * .18f, p)
        p.alpha = 255; p.shader = LinearGradient(0f, body.top, 0f, body.bottom, 0xff3b2a28.toInt(), 0xff120a0a.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(body.left + s * .10f, body.top + s * .10f, body.right - s * .10f, body.bottom - s * .10f), s * .12f, s * .12f, p)
        p.shader = null
        gem(c, x, y + s * .45f, s * .22f)
    }

    /** The large pointed PLAY button. */
    fun playButton(c: Canvas, r: RectF, value: String, w: Float, now: Long, pressed: Boolean) {
        c.save()
        if (pressed) c.scale(.95f, .95f, r.centerX(), r.centerY())
        val cy = r.centerY(); val glow = .5f + .5f * sin(now / 420f)
        p.alpha = 255; p.shader = RadialGradient(r.centerX(), cy, r.width() * .62f, intArrayOf(withAlpha(0xffff2a20.toInt(), .30f + .18f * glow), 0x00ff2a20), null, Shader.TileMode.CLAMP)
        c.drawCircle(r.centerX(), cy, r.width() * .62f, p)
        p.alpha = 255; p.shader = goldEdge(r)
        for (side in floatArrayOf(-1f, 1f)) {
            val edge = r.centerX() + side * (r.width() / 2f - r.height() * .5f)
            for (k in intArrayOf(-1, 0, 1)) c.drawPath(Path().apply {
                val reach = if (k == 0) .98f else .62f
                moveTo(edge, cy + k * r.height() * .30f - r.height() * .13f)
                cubicTo(edge + side * r.height() * .3f, cy + k * r.height() * .40f, edge + side * r.height() * reach * .7f, cy + k * r.height() * .34f, edge + side * r.height() * reach, cy + k * r.height() * .22f)
                cubicTo(edge + side * r.height() * reach * .6f, cy + k * r.height() * .18f, edge + side * r.height() * .2f, cy + k * r.height() * .2f, edge, cy + k * r.height() * .30f + r.height() * .13f)
                close()
            }, p)
        }
        fun hexagon(m: Float) = Path().apply {
            val left = r.left + r.height() * .18f + m; val right = r.right - r.height() * .18f - m; val point = r.height() * .46f - m * .4f
            moveTo(left, cy); lineTo(left + point, r.top + m); lineTo(right - point, r.top + m); lineTo(right, cy); lineTo(right - point, r.bottom - m); lineTo(left + point, r.bottom - m); close()
        }
        c.drawPath(hexagon(0f), p)
        p.shader = null
        p.color = 0xff1c0608.toInt(); c.drawPath(hexagon(w * .013f), p)
        p.alpha = 255; p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(0xffe0202c.toInt(), 0xff8a0a14.toInt(), 0xff4e050b.toInt(), 0xffa3101a.toInt()), floatArrayOf(0f, .45f, .7f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(hexagon(w * .019f), p)
        p.shader = null
        val sweep = (now % 3000L) / 900f
        if (sweep < 1f) {
            val x = r.left + r.height() * .8f + (r.width() - r.height() * 2.2f) * sweep; val m = w * .02f
            p.color = withAlpha(GLOW, .30f * sin(sweep * 3.1416f))
            c.drawPath(Path().apply { moveTo(x + r.height() * .3f, r.top + m); lineTo(x + r.height() * .6f, r.top + m); lineTo(x + r.height() * .3f, r.bottom - m); lineTo(x, r.bottom - m); close() }, p)
        }
        gem(c, r.centerX(), r.top, w * .020f); gem(c, r.centerX(), r.bottom, w * .020f)
        val size = r.height() * .40f; val half = width(value, size) / 2f; val shift = size * .42f
        p.alpha = 255; p.shader = LinearGradient(0f, cy - size * .5f, 0f, cy + size * .5f, intArrayOf(0xfffff0b8.toInt(), 0xffd98f35.toInt()), null, Shader.TileMode.CLAMP)
        c.drawPath(Path().apply { moveTo(r.centerX() - half - shift, cy - size * .42f); lineTo(r.centerX() - half + size * .28f, cy); lineTo(r.centerX() - half - shift, cy + size * .42f); close() }, p)
        p.shader = null
        label(c, value, r.centerX() + shift, cy + size * .35f, size, IVORY, heading = true, metal = true)
        c.restore()
    }

    /** Icon in a gold-rimmed hexagon with a caption below. */
    fun iconButton(c: Canvas, r: RectF, icon: String, caption: String, w: Float, pressed: Boolean, lit: Boolean = false) {
        c.save()
        val s = minOf(r.width(), r.height() * .74f) / 2f; val x = r.centerX(); val y = r.top + s
        if (pressed) c.scale(.92f, .92f, x, y)
        fun hexagon(k: Float) = Path().apply {
            moveTo(x, y - s * k); lineTo(x + s * .9f * k, y - s * .5f * k); lineTo(x + s * .9f * k, y + s * .5f * k)
            lineTo(x, y + s * k); lineTo(x - s * .9f * k, y + s * .5f * k); lineTo(x - s * .9f * k, y - s * .5f * k); close()
        }
        p.style = Paint.Style.FILL
        p.alpha = 255; p.shader = goldEdge(RectF(x - s, y - s, x + s, y + s)); c.drawPath(hexagon(1f), p)
        p.alpha = 255; p.shader = LinearGradient(0f, y - s, 0f, y + s, if (lit) intArrayOf(0xffc41822.toInt(), 0xff4e050b.toInt()) else intArrayOf(0xff2f2022.toInt(), 0xff0d0607.toInt()), null, Shader.TileMode.CLAMP)
        c.drawPath(hexagon(.90f), p)
        p.shader = null
        icon(c, icon, x, y, s * .46f)
        label(c, caption, x, r.bottom - r.height() * .03f, r.height() * .15f, IVORY, r.width() * 1.08f, bold = true)
        c.restore()
    }

    private fun icon(c: Canvas, name: String, x: Float, y: Float, s: Float) {
        val gold = LinearGradient(0f, y - s, 0f, y + s, intArrayOf(0xffffecb0.toInt(), 0xffe0a048.toInt(), 0xffa86524.toInt()), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        p.color = GOLD; p.alpha = 255; p.shader = gold
        fun poly(vararg v: Float) = c.drawPath(Path().apply { for (i in v.indices step 2) if (i == 0) moveTo(x + v[0] * s, y + v[1] * s) else lineTo(x + v[i] * s, y + v[i + 1] * s); close() }, p)
        fun stroke(width: Float, block: () -> Unit) { p.style = Paint.Style.STROKE; p.strokeWidth = s * width; block(); p.style = Paint.Style.FILL }
        fun arc(from: Float, to: Float, radius: Float) = c.drawPath(Path().apply {
            for (i in 0..18) { val a = Math.toRadians((from + (to - from) * i / 18f).toDouble()); val px = x + cos(a).toFloat() * radius * s; val py = y + sin(a).toFloat() * radius * s; if (i == 0) moveTo(px, py) else lineTo(px, py) }
        }, p)
        when (name) {
            "UNDO" -> { stroke(.24f) { c.drawPath(Path().apply { moveTo(x - s * .5f, y - s * .35f); lineTo(x + s * .25f, y - s * .35f); cubicTo(x + s * 1.05f, y - s * .35f, x + s * 1.05f, y + s * .75f, x + s * .2f, y + s * .75f) }, p) }; poly(-1f, -.35f, -.35f, -.9f, -.35f, .2f) }
            "HINT" -> { c.drawCircle(x, y - s * .25f, s * .68f, p); poly(-.36f, .2f, .36f, .2f, .28f, .6f, -.28f, .6f); poly(-.28f, .68f, .28f, .68f, .16f, .95f, -.16f, .95f)
                p.shader = null; p.color = 0xaa7a3d10.toInt(); poly(-.26f, -.3f, 0f, .05f, .26f, -.3f, .2f, -.38f, 0f, -.12f, -.2f, -.38f) }
            "DRAW" -> { poly(-.72f, -.95f, -.52f, -.95f, -.52f, 1f, -.72f, 1f); c.drawPath(Path().apply { moveTo(x - s * .52f, y - s * .85f); cubicTo(x - s * .1f, y - s * 1.1f, x + s * .3f, y - s * .5f, x + s * .95f, y - s * .8f); lineTo(x + s * .75f, y + s * .1f); cubicTo(x + s * .3f, y + s * .35f, x - s * .1f, y - s * .15f, x - s * .52f, y + s * .15f); close() }, p) }
            "NEW" -> { stroke(.24f) { arc(-40f, 235f, .72f) }; poly(.28f, -.98f, 1.02f, -.62f, .34f, -.10f) }
            "EQUAL" -> { poly(-.8f, -.5f, .8f, -.5f, .8f, -.12f, -.8f, -.12f); poly(-.8f, .16f, .8f, .16f, .8f, .54f, -.8f, .54f) }
            "SPEED" -> for (o in floatArrayOf(-.75f, .1f)) poly(o, -.75f, o + .75f, 0f, o, .75f)
            "TOURNAMENT" -> {
                stroke(.13f) { for (side in floatArrayOf(-1f, 1f)) c.drawPath(Path().apply { moveTo(x + side * s * .5f, y - s * .72f); cubicTo(x + side * s * 1.2f, y - s * .8f, x + side * s * 1.05f, y + s * .02f, x + side * s * .36f, y + s * .05f) }, p) }
                c.drawPath(Path().apply { moveTo(x - s * .6f, y - s * .92f); lineTo(x + s * .6f, y - s * .92f); cubicTo(x + s * .6f, y - s * .1f, x + s * .35f, y + s * .22f, x, y + s * .3f); cubicTo(x - s * .35f, y + s * .22f, x - s * .6f, y - s * .1f, x - s * .6f, y - s * .92f); close() }, p)
                poly(-.12f, .2f, .12f, .2f, .16f, .62f, -.16f, .62f); poly(-.5f, .62f, .5f, .62f, .6f, .95f, -.6f, .95f)
            }
            "HOME" -> { poly(0f, -.95f, 1f, .02f, .7f, .02f, .7f, .85f, .2f, .85f, .2f, .3f, -.2f, .3f, -.2f, .85f, -.7f, .85f, -.7f, .02f, -1f, .02f) }
            "SETTINGS" -> {
                for (i in 0..7) { val a = i * .7854f; val ax = cos(a); val ay = sin(a); poly(ax * 1f - ay * .17f, ay * 1f + ax * .17f, ax * 1f + ay * .17f, ay * 1f - ax * .17f, ax * .5f + ay * .26f, ay * .5f - ax * .26f, ax * .5f - ay * .26f, ay * .5f + ax * .26f) }
                c.drawCircle(x, y, s * .72f, p); p.shader = null; p.color = 0xff1b0e0f.toInt(); c.drawCircle(x, y, s * .32f, p)
            }
            "COLLECTION" -> { for (i in -1..1) { val o = i * .42f; p.alpha = 255; p.shader = gold; poly(o - .42f, -.7f + kotlin.math.abs(i) * .16f, o + .42f, -.7f + kotlin.math.abs(i) * .16f, o + .42f, .7f + kotlin.math.abs(i) * .16f, o - .42f, .7f + kotlin.math.abs(i) * .16f)
                stroke(.06f) { p.shader = null; p.color = 0xff2a1210.toInt(); poly(o - .42f, -.7f + kotlin.math.abs(i) * .16f, o + .42f, -.7f + kotlin.math.abs(i) * .16f, o + .42f, .7f + kotlin.math.abs(i) * .16f, o - .42f, .7f + kotlin.math.abs(i) * .16f) } }
                gem(c, x + s * .42f, y + s * .16f, s * .24f) }
            "PRACTICE" -> for (side in floatArrayOf(-1f, 1f)) {
                poly(side * -.95f, -.95f, side * -.62f, -.86f, side * .42f, .34f, side * .24f, .50f, side * -.86f, -.62f)
                poly(side * .02f, .60f, side * .52f, .12f, side * .64f, .24f, side * .14f, .72f)
                poly(side * .42f, .46f, side * .56f, .34f, side * .98f, .80f, side * .82f, .96f)
            }
            else -> { val level = name.last() - '0'; for (i in 0..2) { p.shader = null; val gx = x + (i - 1) * s * .72f; val gy = y + (if (i == 1) -.18f else .22f) * s
                if (i <= level) gem(c, gx, gy, s * .34f) else { p.color = 0xff5a4030.toInt(); c.drawPath(Path().apply { moveTo(gx, gy - s * .4f); lineTo(gx + s * .32f, gy); lineTo(gx, gy + s * .4f); lineTo(gx - s * .32f, gy); close() }, p) } } }
        }
        p.shader = null
    }

    fun button(c: Canvas, r: RectF, value: String, w: Float, now: Long, active: Boolean = false, pressed: Boolean = false, textSize: Float = .042f, gems: Boolean = true) {
        c.save()
        if (pressed) c.scale(.95f, .95f, r.centerX(), r.centerY())
        panel(c, r, w, active)
        if (active) {
            // A band of light crosses the main button every few seconds.
            val sweep = (now % 3200L) / 900f
            if (sweep < 1f) {
                val x = r.left + r.height() * .3f + (r.width() - r.height() * 1.1f) * sweep
                p.color = withAlpha(IVORY, .22f * sin(sweep * 3.1416f))
                c.drawPath(Path().apply {
                    moveTo(x + r.height() * .35f, r.top); lineTo(x + r.height() * .7f, r.top)
                    lineTo(x + r.height() * .35f, r.bottom); lineTo(x, r.bottom); close()
                }, p)
            }
        }
        if (gems) for (x in floatArrayOf(r.left + r.height() * .42f, r.right - r.height() * .42f)) {
            gem(c, x, r.centerY(), w * .013f)
        }
        label(c, value, r.centerX(), r.centerY() + w * textSize * .35f, w * textSize, IVORY, r.width() * (if (gems) .72f else .88f), bold = true)
        c.restore()
    }

    // ---------------------------------------------------------------- guardians

    private fun figureImage(name: String) = when (Engines.find(name)?.look ?: name) { KING -> R.drawable.char_orion; PLAYER -> R.drawable.char_you; else -> R.drawable.char_lyra }

    /** Height of a figure drawn [width] wide. */
    fun figureHeight(width: Float) = width * 1192f / 900f

    private val meshColumns = 9
    private val meshRows = 12
    private val mesh = FloatArray((meshColumns + 1) * (meshRows + 1) * 2)

    /**
     * Painted character, cut out from its background. While animated the figure breathes and the
     * loose hair and cloak at the trailing side drift; the head stays nearly still.
     */
    fun figure(c: Canvas, name: String, left: Float, top: Float, width: Float, now: Long, animated: Boolean = true, flip: Boolean = false, alpha: Float = 1f) {
        val image = painting(figureImage(name)) ?: return
        val height = figureHeight(width); val s = if (animated) now / 1000f + (if (name == KING) 2f else 0f) else 0f
        c.save()
        if (flip) c.scale(-1f, 1f, left + width / 2f, top)
        bitmapPaint.isFilterBitmap = true
        bitmapPaint.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        val breath = sin(s * 1.5f)
        var i = 0
        for (row in 0..meshRows) for (column in 0..meshColumns) {
            val u = column / meshColumns.toFloat(); val v = row / meshRows.toFloat()
            // Zero around the face, growing towards the loose side of the picture.
            val loose = ((u - .52f) / .48f).coerceIn(0f, 1f) * (v / .8f).coerceIn(0f, 1f)
            val chest = kotlin.math.exp(-((v - .62f) * (v - .62f)) / .05f)
            val dx = loose * (sin(s * 1.2f - v * 4f) * .020f + sin(s * 2.1f - v * 7f) * .008f) + (u - .45f) * chest * breath * .012f
            val dy = -chest * breath * .005f - (1f - v) * breath * .003f + loose * sin(s * 1.6f - u * 5f) * .006f
            mesh[i++] = left + (u + dx) * width
            mesh[i++] = top + v * height + dy * width
        }
        c.drawBitmapMesh(image, meshColumns, meshRows, mesh, 0, null, 0, bitmapPaint)
        bitmapPaint.alpha = 255
        if (animated && name != PLAYER) {
            val eyes = if (name == KING) floatArrayOf(.301f, .266f, .392f, .256f) else floatArrayOf(.349f, .298f, .465f, .288f)
            val color = if (name == KING) 0xffff9a20.toInt() else 0xffff1a28.toInt()
            val glow = (.22f + .20f * sin(s * 2.2f)) * alpha
            for (e in 0..1) {
                val ex = left + eyes[e * 2] * width; val ey = top + eyes[e * 2 + 1] * height - .003f * breath * width
                p.style = Paint.Style.FILL
                p.alpha = 255; p.shader = RadialGradient(ex, ey, width * .042f, withAlpha(color, glow), withAlpha(color, 0f), Shader.TileMode.CLAMP)
                c.drawCircle(ex, ey, width * .042f, p)
                p.shader = null
            }
        }
        c.restore()
    }

    /** Free-standing painted king piece, [width] wide, with its base on [bottom]. */
    fun kingPiece(c: Canvas, x: Float, bottom: Float, width: Float) {
        val image = painting(R.drawable.char_king_piece) ?: return
        val height = width * image.height / image.width
        target.set(x - width / 2f, bottom - height, x + width / 2f, bottom)
        bitmapPaint.isFilterBitmap = true
        c.drawBitmap(image, null, target, bitmapPaint)
    }

    private val portraits = HashMap<String, Bitmap>()

    /** An engine's sign: its own piece on its own colour. The projects' logos are not used. */
    private fun emblem(engine: EngineInfo): Bitmap = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888).also { bitmap ->
        val canvas = Canvas(bitmap)
        p.style = Paint.Style.FILL
        p.alpha = 255; p.shader = RadialGradient(180f, 130f, 230f, intArrayOf(engine.color, engine.color, 0xff0d0607.toInt()), floatArrayOf(0f, .30f, 1f), Shader.TileMode.CLAMP)
        canvas.drawCircle(180f, 180f, 176f, p)
        p.shader = null
        p.color = withAlpha(IVORY, .10f)
        for (i in 0 until 12) {
            val a = i * .5236f; val b = a + .20f
            canvas.drawPath(Path().apply { moveTo(180f, 180f); lineTo(180f + cos(a) * 176f, 180f + sin(a) * 176f); lineTo(180f + cos(b) * 176f, 180f + sin(b) * 176f); close() }, p)
        }
        renderPiece(canvas, 180f, 176f, 122f, engine.piece.uppercaseChar())
        portraits[engine.id] = bitmap
    }

    /** Round head-and-shoulders crop, prepared once and scaled as needed. */
    private fun portrait(name: String): Bitmap? = portraits[name] ?: Engines.find(name)?.let { emblem(it) } ?: painting(figureImage(name))?.let { image ->
        Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            canvas.clipPath(Path().apply { addCircle(180f, 180f, 176f, Path.Direction.CW) })
            p.style = Paint.Style.FILL
            p.alpha = 255; p.shader = RadialGradient(180f, 130f, 210f, if (name == PLAYER) 0xff6b5236.toInt() else 0xff7c1222.toInt(), 0xff12060a.toInt(), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, 360f, 360f, p)
            p.shader = null
            val cx = when (name) { KING -> .385f; PLAYER -> .46f; else -> .42f }; val cy = when (name) { KING -> .275f; PLAYER -> .295f; else -> .255f }
            val half = image.width * .335f
            source.set((image.width * cx - half).toInt(), (image.height * cy - half).toInt(), (image.width * cx + half).toInt(), (image.height * cy + half).toInt())
            bitmapPaint.isFilterBitmap = true
            // Destination matches the source rectangle, so a crop reaching above the picture stays in proportion.
            val scale = 360f / source.width()
            target.set(-source.left * scale, -source.top * scale, (image.width - source.left) * scale, (image.height - source.top) * scale)
            canvas.drawBitmap(image, null, target, bitmapPaint)
            portraits[name] = bitmap
        }
    }

    /** Portrait in a gold laurel ring. */
    fun guardian(c: Canvas, name: String, x: Float, y: Float, r: Float, now: Long, animated: Boolean = true) {
        p.style = Paint.Style.FILL
        portrait(name)?.let {
            target.set(x - r, y - r, x + r, y + r)
            bitmapPaint.isFilterBitmap = true
            c.drawBitmap(it, null, target, bitmapPaint)
        }
        if (animated) {
            p.style = Paint.Style.STROKE; p.strokeWidth = r * .10f
            p.color = withAlpha(FLAME, .22f + .18f * sin(now / 380f))
            c.drawCircle(x, y, r * 1.10f, p)
            p.style = Paint.Style.FILL
        }
        val edge = goldEdge(RectF(x - r, y - r, x + r, y + r))
        p.alpha = 255; p.shader = edge; p.style = Paint.Style.STROKE; p.strokeWidth = r * .09f
        c.drawCircle(x, y, r * 1.02f, p)
        p.style = Paint.Style.FILL
        for (side in floatArrayOf(-1f, 1f)) for (i in 0..8) {
            val angle = Math.toRadians(90.0 - side * (16 + i * 16.5)).toFloat()
            val lx = x + cos(angle) * r * 1.12f; val ly = y + sin(angle) * r * 1.12f
            val tx = -sin(angle) * -side; val ty = cos(angle) * -side; val nx = cos(angle); val ny = sin(angle)
            c.drawPath(Path().apply {
                moveTo(lx - tx * r * .08f, ly - ty * r * .08f)
                lineTo(lx + nx * r * .10f + tx * r * .04f, ly + ny * r * .10f + ty * r * .04f)
                lineTo(lx + nx * r * .07f + tx * r * .22f, ly + ny * r * .07f + ty * r * .22f)
                lineTo(lx - nx * r * .02f + tx * r * .08f, ly - ny * r * .02f + ty * r * .08f); close()
            }, p)
        }
        p.shader = null
        gem(c, x, y - r * 1.12f, r * .12f); gem(c, x, y + r * 1.12f, r * .12f)
    }

    // ---------------------------------------------------------------- pieces

    /** Pieces are rendered once per size and then drawn as bitmaps. */
    fun piece(c: Canvas, x: Float, y: Float, r: Float, piece: Char, alpha: Float = 1f) {
        val half = (r * 1.35f).toInt() + 2
        val key = "$piece$half"
        val bitmap = pieces.getOrPut(key) {
            if (pieces.size > 72) pieces.clear()
            Bitmap.createBitmap(half * 2, half * 2, Bitmap.Config.ARGB_8888).also { renderPiece(Canvas(it), half.toFloat(), half.toFloat(), r, piece) }
        }
        bitmapPaint.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        c.drawBitmap(bitmap, x - half, y - half, bitmapPaint)
        bitmapPaint.alpha = 255
    }

    private fun renderPiece(c: Canvas, cx: Float, cy: Float, r: Float, piece: Char) {
        val lightSide = piece.isUpperCase()
        val metal = if (lightSide) intArrayOf(0xffdcbc8a.toInt(), 0xfffff6e0.toInt(), 0xffe6c593.toInt(), 0xff8f6236.toInt())
            else intArrayOf(0xff3d3535.toInt(), 0xff857a78.toInt(), 0xff2a2222.toInt(), 0xff0d0909.toInt())
        val edge = if (lightSide) 0xff5a3216.toInt() else 0xffd29a4c.toInt()
        val outline = maxOf(1.2f, r * .06f)
        fun x(v: Float) = cx + v * r
        fun y(v: Float) = cy + v * r
        val volume = LinearGradient(x(-.62f), cy, x(.62f), cy, metal, floatArrayOf(0f, .3f, .62f, 1f), Shader.TileMode.CLAMP)
        fun shape(path: Path) {
            p.style = Paint.Style.FILL; p.shader = volume; p.color = INK; c.drawPath(path, p); p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = outline; p.color = edge; c.drawPath(path, p)
            p.style = Paint.Style.FILL
        }
        fun ball(bx: Float, by: Float, size: Float) {
            p.color = edge; c.drawCircle(x(bx), y(by), size * r + outline / 2f, p)
            p.color = INK
            p.alpha = 255; p.shader = RadialGradient(x(bx - size * .35f), y(by - size * .35f), size * r * 1.5f, intArrayOf(metal[1], metal[2], metal[3]), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(x(bx), y(by), size * r - outline / 2f, p)
            p.shader = null
        }
        fun rounded(half: Float, top: Float, bottom: Float) = Path().apply {
            val k = .05f
            moveTo(x(-half + k), y(top)); lineTo(x(half - k), y(top)); lineTo(x(half), y(top + k)); lineTo(x(half), y(bottom - k))
            lineTo(x(half - k), y(bottom)); lineTo(x(-half + k), y(bottom)); lineTo(x(-half), y(bottom - k)); lineTo(x(-half), y(top + k)); close()
        }
        fun column(topHalf: Float, top: Float, bottomHalf: Float) = shape(Path().apply {
            moveTo(x(-topHalf), y(top))
            cubicTo(x(-topHalf), y(.25f), x(-bottomHalf), y(.35f), x(-bottomHalf), y(.62f))
            lineTo(x(bottomHalf), y(.62f))
            cubicTo(x(bottomHalf), y(.35f), x(topHalf), y(.25f), x(topHalf), y(top)); close()
        })
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, y(.90f), r * .92f,
            intArrayOf(0x70000000, 0x39000000, 0x00000000),
            floatArrayOf(0f, .62f, 1f), Shader.TileMode.CLAMP)
        c.drawOval(x(-.86f), y(.72f), x(.88f), y(1.10f), p)
        p.shader = null
        when (piece.uppercaseChar()) {
            'P' -> { column(.16f, -.08f, .42f); shape(rounded(.30f, -.12f, .02f)); ball(0f, -.38f, .30f) }
            'R' -> {
                column(.34f, -.30f, .48f)
                shape(Path().apply {
                    moveTo(x(-.54f), y(-.84f)); lineTo(x(-.28f), y(-.84f)); lineTo(x(-.28f), y(-.64f)); lineTo(x(-.13f), y(-.64f))
                    lineTo(x(-.13f), y(-.84f)); lineTo(x(.13f), y(-.84f)); lineTo(x(.13f), y(-.64f)); lineTo(x(.28f), y(-.64f))
                    lineTo(x(.28f), y(-.84f)); lineTo(x(.54f), y(-.84f)); lineTo(x(.54f), y(-.42f)); lineTo(x(.38f), y(-.26f))
                    lineTo(x(-.38f), y(-.26f)); lineTo(x(-.54f), y(-.42f)); close()
                })
                p.color = if (lightSide) edge else GLOW
                c.drawRoundRect(x(-.08f), y(.02f), x(.08f), y(.28f), r * .08f, r * .08f, p)
                // Recessed merlons and a bright cap line make the rook read like a tower.
                p.style = Paint.Style.STROKE; p.strokeWidth = r * .025f
                p.color = withAlpha(if (lightSide) 0xfffff0c8.toInt() else 0xffffc36d.toInt(), .82f)
                c.drawLine(x(-.50f), y(-.80f), x(.50f), y(-.80f), p)
                p.color = withAlpha(edge, .9f)
                c.drawLine(x(-.42f), y(-.48f), x(.42f), y(-.48f), p)
                p.style = Paint.Style.FILL
            }
            'N' -> {
                shape(Path().apply {
                    moveTo(x(-.50f), y(.62f))
                    cubicTo(x(-.62f), y(.10f), x(-.60f), y(-.55f), x(-.12f), y(-.74f))
                    lineTo(x(-.10f), y(-1.02f)); lineTo(x(.12f), y(-.76f))
                    cubicTo(x(.36f), y(-.66f), x(.48f), y(-.38f), x(.72f), y(-.10f))
                    lineTo(x(.62f), y(.10f)); lineTo(x(.42f), y(.12f))
                    cubicTo(x(.28f), y(-.02f), x(.18f), y(-.02f), x(.06f), y(.02f))
                    cubicTo(x(.12f), y(.28f), x(.46f), y(.36f), x(.50f), y(.62f)); close()
                })
                p.color = edge; c.drawCircle(x(.17f), y(-.40f), r * .07f, p)
                // A tiny muzzle glint and three layered mane strokes give the knight a sculpted profile.
                p.color = withAlpha(if (lightSide) 0xffffffff.toInt() else 0xffffd9a0.toInt(), .78f)
                c.drawCircle(x(.31f), y(-.31f), r * .025f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = outline
                for (i in 0..2) c.drawLine(x(-.44f + i * .05f), y(.16f - i * .24f), x(-.20f + i * .06f), y(.04f - i * .22f), p)
                p.strokeWidth = r * .018f
                p.color = withAlpha(if (lightSide) 0xfffff4d8.toInt() else 0xffffc16c.toInt(), .58f)
                c.drawLine(x(-.38f), y(.12f), x(-.24f), y(-.16f), p)
                c.drawLine(x(-.30f), y(.20f), x(-.12f), y(-.06f), p)
                p.style = Paint.Style.FILL
            }
            'B' -> {
                column(.16f, .02f, .44f)
                shape(rounded(.32f, -.02f, .12f))
                shape(Path().apply {
                    moveTo(x(0f), y(-.84f)); cubicTo(x(.44f), y(-.52f), x(.44f), y(-.18f), x(.20f), y(-.02f)); lineTo(x(-.20f), y(-.02f))
                    cubicTo(x(-.44f), y(-.18f), x(-.44f), y(-.52f), x(0f), y(-.84f)); close()
                })
                ball(0f, -.90f, .12f)
                p.color = edge; p.style = Paint.Style.STROKE; p.strokeWidth = r * .09f
                c.drawLine(x(.02f), y(-.28f), x(.22f), y(-.54f), p)
                // Fine engraved mitre seam and a warm tip highlight.
                p.strokeWidth = r * .018f
                p.color = withAlpha(if (lightSide) 0xffffffff.toInt() else 0xffffd58c.toInt(), .72f)
                c.drawLine(x(-.10f), y(-.56f), x(.02f), y(-.73f), p)
                p.style = Paint.Style.FILL
            }
            'Q' -> {
                column(.24f, -.06f, .50f)
                shape(Path().apply {
                    moveTo(x(-.36f), y(-.06f)); lineTo(x(-.70f), y(-.66f)); lineTo(x(-.32f), y(-.38f)); lineTo(x(0f), y(-.84f))
                    lineTo(x(.32f), y(-.38f)); lineTo(x(.70f), y(-.66f)); lineTo(x(.36f), y(-.06f)); close()
                })
                shape(rounded(.40f, -.08f, .06f))
                ball(-.70f, -.70f, .12f); ball(0f, -.90f, .13f); ball(.70f, -.70f, .12f)
                // Raised crown band and a ruby-like centre setting.
                p.style = Paint.Style.STROKE; p.strokeWidth = r * .025f
                p.color = withAlpha(if (lightSide) 0xfffff0c8.toInt() else 0xffffc36d.toInt(), .82f)
                c.drawArc(x(-.34f), y(-.34f), x(.34f), y(-.02f), 190f, 160f, false, p)
                p.style = Paint.Style.FILL
                gem(c, x(0f), y(-.30f), r * .12f)
            }
            'K' -> {
                column(.24f, -.06f, .50f)
                shape(Path().apply {
                    moveTo(x(-.32f), y(-.06f)); lineTo(x(-.54f), y(-.48f)); cubicTo(x(-.34f), y(-.70f), x(.34f), y(-.70f), x(.54f), y(-.48f))
                    lineTo(x(.32f), y(-.06f)); close()
                })
                shape(rounded(.40f, -.08f, .06f))
                gem(c, x(0f), y(-.34f), r * .12f)
                shape(Path().apply {
                    moveTo(x(-.08f), y(-.60f)); lineTo(x(-.08f), y(-.76f)); lineTo(x(-.24f), y(-.76f)); lineTo(x(-.24f), y(-.92f))
                    lineTo(x(-.08f), y(-.92f)); lineTo(x(-.08f), y(-1.10f)); lineTo(x(.08f), y(-1.10f)); lineTo(x(.08f), y(-.92f))
                    lineTo(x(.24f), y(-.92f)); lineTo(x(.24f), y(-.76f)); lineTo(x(.08f), y(-.76f)); lineTo(x(.08f), y(-.60f)); close()
                })
                // Cross arm catches a narrow ivory highlight on its upper edge.
                p.style = Paint.Style.STROKE; p.strokeWidth = r * .022f
                p.color = withAlpha(if (lightSide) 0xffffffff.toInt() else 0xffffd38a.toInt(), .82f)
                c.drawLine(x(-.18f), y(-.88f), x(.18f), y(-.88f), p)
                p.style = Paint.Style.FILL
            }
        }
        shape(rounded(.60f, .56f, .74f))
        shape(rounded(.72f, .72f, .94f))
        // Two concentric foot bands create a polished, weighted pedestal.
        p.style = Paint.Style.STROKE
        p.strokeWidth = r * .025f
        p.color = withAlpha(if (lightSide) 0xffffedc0.toInt() else 0xffffbd65.toInt(), .86f)
        c.drawArc(x(-.68f), y(.70f), x(.68f), y(.91f), 5f, 170f, false, p)
        p.strokeWidth = r * .016f
        p.color = withAlpha(edge, .88f)
        c.drawArc(x(-.70f), y(.76f), x(.70f), y(.96f), 8f, 164f, false, p)
        p.style = Paint.Style.FILL
        // A slim reflected strip gives the body a consistent studio-light source.
        p.shader = LinearGradient(x(-.30f), y(-.35f), x(-.18f), y(.52f),
            intArrayOf(0x00ffffff, withAlpha(if (lightSide) 0xffffffff.toInt() else 0xffffd9a0.toInt(), .34f), 0x00ffffff),
            null, Shader.TileMode.CLAMP)
        c.drawRoundRect(x(-.27f), y(-.30f), x(-.20f), y(.48f), r * .035f, r * .035f, p)
        p.shader = null
        // Small shoulder glints add a readable highlight at game-board scale.
        p.color = withAlpha(if (lightSide) 0xffffffff.toInt() else 0xffffdca1.toInt(), .42f)
        c.drawCircle(x(-.31f), y(.04f), r * .025f, p)
        c.drawCircle(x(.31f), y(.04f), r * .025f, p)
    }

    // ---------------------------------------------------------------- board

    fun boardFrame(c: Canvas, r: RectF, w: Float) {
        val m = w * .026f
        val outer = RectF(r.left - m, r.top - m, r.right + m, r.bottom + m)
        for (i in 3 downTo 1) { p.color = withAlpha(0xffff2018.toInt(), .07f); val g = m * i * .7f; c.drawRoundRect(outer.left - g, outer.top - g, outer.right + g, outer.bottom + g, m, m, p) }
        p.color = 0xff120809.toInt(); c.drawRect(outer.left, outer.top, outer.right, outer.bottom, p)
        p.style = Paint.Style.STROKE
        p.alpha = 255; p.shader = goldEdge(outer); p.strokeWidth = w * .009f
        c.drawRect(outer.left, outer.top, outer.right, outer.bottom, p)
        p.strokeWidth = w * .0035f
        c.drawRect(r.left - w * .004f, r.top - w * .004f, r.right + w * .004f, r.bottom + w * .004f, p)
        // A restrained bevel catches the arena light on the upper/left edges and
        // deepens the lower/right edges, making the timber frame read as raised.
        p.shader = null
        p.strokeWidth = w * .003f
        p.color = withAlpha(0xffffdf9b.toInt(), .48f)
        c.drawLine(outer.left + w * .006f, outer.top + w * .006f, outer.right - w * .006f, outer.top + w * .006f, p)
        c.drawLine(outer.left + w * .006f, outer.top + w * .006f, outer.left + w * .006f, outer.bottom - w * .006f, p)
        p.color = withAlpha(0xff000000.toInt(), .58f)
        c.drawLine(outer.left + w * .006f, outer.bottom - w * .006f, outer.right - w * .006f, outer.bottom - w * .006f, p)
        c.drawLine(outer.right - w * .006f, outer.top + w * .006f, outer.right - w * .006f, outer.bottom - w * .006f, p)
        p.style = Paint.Style.STROKE
        // Two fine inset rails create a machined, layered frame.
        p.strokeWidth = w * .0018f
        p.color = withAlpha(0xffffd98a.toInt(), .58f)
        c.drawRect(outer.left + m * .42f, outer.top + m * .42f, outer.right - m * .42f, outer.bottom - m * .42f, p)
        p.color = withAlpha(0xff4b2815.toInt(), .92f)
        c.drawRect(outer.left + m * .72f, outer.top + m * .72f, outer.right - m * .72f, outer.bottom - m * .72f, p)
        p.style = Paint.Style.FILL
        // Thorned gold corners
        for (sx in floatArrayOf(-1f, 1f)) for (sy in floatArrayOf(-1f, 1f)) {
            val x = if (sx < 0) outer.left else outer.right; val y = if (sy < 0) outer.top else outer.bottom
            c.drawPath(Path().apply {
                moveTo(x + sx * m * .7f, y + sy * m * .7f); lineTo(x - sx * m * 4.4f, y + sy * m * .28f); lineTo(x - sx * m * 2.4f, y - sy * m * .30f)
                lineTo(x - sx * m * .7f, y - sy * m * .7f); lineTo(x - sx * m * .30f, y - sy * m * 2.4f); lineTo(x + sx * m * .28f, y - sy * m * 4.4f); close()
            }, p)
        }
        for (sy in floatArrayOf(-1f, 1f)) { val y = if (sy < 0) outer.top else outer.bottom
            for (sx in floatArrayOf(-1f, 1f)) c.drawPath(Path().apply {
                val x = outer.centerX(); moveTo(x, y + sy * m * .75f); cubicTo(x + sx * m * 2f, y + sy * m * .9f, x + sx * m * 4f, y + sy * m * .3f, x + sx * m * 7f, y); lineTo(x, y - sy * m * .4f); close()
            }, p) }
        p.shader = null
        for (x in floatArrayOf(outer.left, outer.right)) { for (y in floatArrayOf(outer.top, outer.bottom)) gem(c, x, y, m * .62f); gem(c, x, outer.centerY(), m * .72f) }
        gem(c, outer.centerX(), outer.top, m * 1.0f); gem(c, outer.centerX(), outer.bottom, m * .8f)
        // Small brass rivets punctuate the four corners and the middle of each rail.
        p.color = withAlpha(0xffffd98a.toInt(), .82f)
        for (sx in floatArrayOf(-1f, 1f)) for (sy in floatArrayOf(-1f, 1f)) {
            val rx = if (sx < 0f) outer.left + m * .34f else outer.right - m * .34f
            val ry = if (sy < 0f) outer.top + m * .34f else outer.bottom - m * .34f
            c.drawCircle(rx, ry, m * .10f, p)
            p.color = withAlpha(0xff4b2815.toInt(), .8f)
            c.drawCircle(rx + m * .025f, ry + m * .025f, m * .035f, p)
            p.color = withAlpha(0xffffd98a.toInt(), .82f)
        }
    }

    fun square(c: Canvas, x: Float, y: Float, cell: Float, base: Int, light: Boolean) {
        val lift = if (light) 14 else 16
        val top = Color.rgb((Color.red(base) + lift).coerceAtMost(255), (Color.green(base) + lift).coerceAtMost(255), (Color.blue(base) + lift).coerceAtMost(255))
        p.alpha = 255; p.shader = LinearGradient(x, y, x + cell, y + cell, top, base, Shader.TileMode.CLAMP)
        c.drawRect(x, y, x + cell, y + cell, p)
        p.shader = null
        // Fine opposing bevels make every square feel like a finished wood tile.
        p.style = Paint.Style.STROKE
        p.strokeWidth = cell * .009f
        p.color = withAlpha(0xffffe6b8.toInt(), if (light) .20f else .11f)
        c.drawLine(x + cell * .025f, y + cell * .025f, x + cell * .975f, y + cell * .025f, p)
        c.drawLine(x + cell * .025f, y + cell * .025f, x + cell * .025f, y + cell * .975f, p)
        p.color = withAlpha(0xff090403.toInt(), if (light) .12f else .24f)
        c.drawLine(x + cell * .025f, y + cell * .975f, x + cell * .975f, y + cell * .975f, p)
        c.drawLine(x + cell * .975f, y + cell * .025f, x + cell * .975f, y + cell * .975f, p)
        p.style = Paint.Style.FILL
    }

    private var boardBitmap: Bitmap? = null
    private var boardKey = ""

    fun board(c: Canvas, x: Float, y: Float, size: Float, colors: Pair<Int, Int>) {
        val pixels = size.toInt().coerceAtLeast(8)
        val key = "$pixels${colors.first}${colors.second}"
        if (key != boardKey) {
            boardKey = key
            boardBitmap = Bitmap.createBitmap(pixels + 1, pixels + 1, Bitmap.Config.ARGB_8888).also { bitmap ->
                val canvas = Canvas(bitmap)
                val random = Random(11)
                for (i in 0..63) {
                    val light = (i / 8 + i % 8) % 2 == 0
                    val cell = size / 8f
                    square(canvas, i % 8 * cell, i / 8 * cell, cell, if (light) colors.first else colors.second, light)
                    veins(canvas, i % 8 * cell, i / 8 * cell, cell, light, random)
                }
            }
        }
        boardBitmap?.let { c.drawBitmap(it, x, y, bitmapPaint) }
        // Soft amber light falls across the centre of the mahogany playing surface.
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(x + size * .48f, y + size * .43f, size * .72f,
            intArrayOf(withAlpha(0xffffd08a.toInt(), .075f), withAlpha(0xffffa34a.toInt(), .025f), 0x00000000),
            floatArrayOf(0f, .58f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(x, y, x + size, y + size, p)
        p.shader = null
        // A restrained edge vignette gives the board a little more visual depth.
        p.shader = LinearGradient(x, y, x + size, y + size,
            withAlpha(0xff120704.toInt(), .13f), 0x00000000, Shader.TileMode.CLAMP)
        c.drawRect(x, y, x + size, y + size, p)
        p.shader = null
    }

    /** Fine marble cracks and a bevel; kept inside the square. */
    private fun veins(c: Canvas, x: Float, y: Float, cell: Float, light: Boolean, random: Random) {
        p.style = Paint.Style.STROKE
        // Fine flowing grain catches the light like polished timber, rather than noisy stone cracks.
        repeat(5) { line ->
            val start = .10f + random.nextFloat() * .78f
            val drift = (random.nextFloat() - .5f) * .12f
            p.strokeWidth = cell * (.004f + random.nextFloat() * .004f)
            p.color = withAlpha(if (light) 0xffffe0ae.toInt() else 0xffffbd78.toInt(),
                if (light) .055f + random.nextFloat() * .055f else .045f + random.nextFloat() * .055f)
            c.drawPath(Path().apply {
                moveTo(x + start * cell, y + .03f * cell)
                cubicTo(x + (start + drift) * cell, y + .30f * cell,
                    x + (start - drift) * cell, y + .68f * cell,
                    x + (start + drift * .35f) * cell, y + .97f * cell)
            }, p)
        }
        // Short cross-grain glints keep the timber from reading as a flat striped texture.
        repeat(3) {
            val yy = .18f + random.nextFloat() * .66f
            val xx = .10f + random.nextFloat() * .42f
            val length = .12f + random.nextFloat() * .24f
            p.strokeWidth = cell * .003f
            p.color = withAlpha(if (light) 0xffffe6bd.toInt() else 0xffffc17b.toInt(), .07f)
            c.drawLine(x + xx * cell, y + yy * cell,
                x + (xx + length) * cell, y + (yy + .006f) * cell, p)
        }
        // Occasional darker grain gives each square a natural, restrained timber variation.
        repeat(2) {
            val start = .12f + random.nextFloat() * .76f
            p.strokeWidth = cell * .0035f
            p.color = withAlpha(if (light) 0xff70432c.toInt() else 0xff120706.toInt(), .07f)
            c.drawPath(Path().apply {
                moveTo(x + start * cell, y + .08f * cell)
                cubicTo(x + (start + .025f) * cell, y + .36f * cell,
                    x + (start - .018f) * cell, y + .70f * cell,
                    x + start * cell, y + .92f * cell)
            }, p)
        }
        // Tiny paired grain arcs suggest natural knots without cluttering the squares.
        if (random.nextFloat() > .58f) {
            val kx = x + (.25f + random.nextFloat() * .5f) * cell
            val ky = y + (.25f + random.nextFloat() * .5f) * cell
            p.style = Paint.Style.STROKE
            p.strokeWidth = cell * .0025f
            p.color = withAlpha(if (light) 0xff80502f.toInt() else 0xffffc27c.toInt(), .10f)
            c.drawOval(kx - cell * .055f, ky - cell * .025f, kx + cell * .055f, ky + cell * .025f, p)
            c.drawOval(kx - cell * .035f, ky - cell * .014f, kx + cell * .035f, ky + cell * .014f, p)
        }
        p.strokeWidth = cell * .012f; p.color = if (light) 0x40ffc0a0 else 0x33b05a40
        c.drawRect(x + cell * .01f, y + cell * .01f, x + cell * .99f, y + cell * .99f, p)
        p.style = Paint.Style.FILL
    }

    /** Intro wipe: a round opening grows until the board is fully visible. */
    fun iris(c: Canvas, w: Float, h: Float, x: Float, y: Float, radius: Float, alpha: Float) {
        p.color = withAlpha(INK, alpha)
        c.drawPath(Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRect(0f, 0f, w, h, Path.Direction.CW)
            if (radius > 0f) addCircle(x, y, radius, Path.Direction.CW)
        }, p)
        if (radius > 0f) {
            p.style = Paint.Style.STROKE; p.strokeWidth = w * .012f; p.color = withAlpha(IVORY, .8f)
            c.drawCircle(x, y, radius, p)
            p.style = Paint.Style.FILL
        }
    }
}
