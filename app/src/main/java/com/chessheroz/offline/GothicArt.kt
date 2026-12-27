package com.chessheroz.offline

import android.graphics.*
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Original dark gothic artwork. Everything is drawn in code; no image files are used. */
internal class GothicArt {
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

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val t = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val serif = Typeface.create("serif", Typeface.BOLD)
    private val sans = Typeface.create("sans-serif", Typeface.NORMAL)
    private val sansBold = Typeface.create("sans-serif", Typeface.BOLD)

    private var sky: Bitmap? = null
    private var land: Bitmap? = null
    private var sceneSize = 0L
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

    /** Static layers are rendered once into bitmaps, so each frame only draws the moving parts. */
    private fun prepareScene(w: Int, h: Int) {
        val size = w.toLong() * 100_000 + h
        if (size == sceneSize) return
        sceneSize = size
        val fw = w.toFloat(); val fh = h.toFloat()
        val random = Random(42)
        p.style = Paint.Style.FILL
        sky = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bitmap ->
            val c = Canvas(bitmap)
            p.shader = LinearGradient(0f, 0f, 0f, fh, intArrayOf(0xff14060c.toInt(), 0xff4a0f22.toInt(), 0xff2a0710.toInt(), 0xff080405.toInt()),
                floatArrayOf(0f, .24f, .46f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, fw, fh, p)
            val mx = fw * .5f; val my = fh * .215f; val mr = fw * .25f
            p.shader = RadialGradient(mx, my, mr * 2.6f, intArrayOf(0x99ff4a4a.toInt(), 0x44d01f30, 0x00d01f30), floatArrayOf(.25f, .55f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(mx, my, mr * 2.6f, p)
            p.shader = RadialGradient(mx - mr * .3f, my - mr * .35f, mr * 1.7f, intArrayOf(0xffffa58f.toInt(), 0xffd8434a.toInt(), 0xff6d1226.toInt()), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(mx, my, mr, p)
            p.shader = null
            for (crater in listOf(floatArrayOf(-.55f, -.25f, .15f), floatArrayOf(.5f, -.45f, .12f), floatArrayOf(.3f, .3f, .2f), floatArrayOf(-.35f, .5f, .14f), floatArrayOf(-.1f, -.6f, .08f))) {
                p.color = 0x265a0a18
                c.drawCircle(mx + crater[0] * mr, my + crater[1] * mr, crater[2] * mr, p)
            }
            // Long thin clouds across the moon
            for (i in 0..13) {
                val y = fh * (.05f + random.nextFloat() * .36f); val x = random.nextFloat() * fw; val half = fw * (.14f + random.nextFloat() * .22f)
                p.color = withAlpha(0xff1a060c.toInt(), .22f + random.nextFloat() * .2f)
                c.drawOval(x - half, y, x + half, y + fh * (.006f + random.nextFloat() * .010f), p)
            }
        }
        land = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bitmap ->
            val c = Canvas(bitmap)
            spires(c, fw * .5f, fh * .46f, fw * .068f, 0xff2b0a15.toInt(), 5.2f, random)
            spires(c, fw * .17f, fh * .47f, fw * .062f, 0xff180609.toInt(), 3.7f, random)
            spires(c, fw * .84f, fh * .47f, fw * .062f, 0xff180609.toInt(), 3.9f, random)
            p.shader = LinearGradient(0f, fh * .40f, 0f, fh, intArrayOf(0x0014060a, 0xff150609.toInt(), 0xff060304.toInt()), floatArrayOf(0f, .16f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, fh * .40f, fw, fh, p)
            p.shader = null
            // Faint chequered floor running to the horizon
            for (row in 0..6) {
                val y0 = fh * (.52f + row * row * .0095f); val y1 = fh * (.52f + (row + 1) * (row + 1) * .0095f)
                val k0 = .30f + row * .30f; val k1 = .30f + (row + 1) * .30f
                for (column in -7..6) if ((row + column) and 1 == 0) {
                    p.color = withAlpha(0xffa01822.toInt(), .05f + row * .012f)
                    c.drawPath(Path().apply {
                        moveTo(fw * (.5f + column * .16f * k0), y0); lineTo(fw * (.5f + (column + 1) * .16f * k0), y0)
                        lineTo(fw * (.5f + (column + 1) * .16f * k1), y1); lineTo(fw * (.5f + column * .16f * k1), y1); close()
                    }, p)
                }
            }
            for (side in floatArrayOf(0f, 1f)) hall(c, fw, fh, side)
        }
    }

    /** Cluster of narrow gothic towers with lit arched windows. */
    private fun spires(c: Canvas, x: Float, ground: Float, u: Float, color: Int, tallest: Float, random: Random) {
        val heights = floatArrayOf(.42f, .66f, 1f, .74f, .5f)
        heights.forEachIndexed { i, share ->
            val height = share * tallest; val left = x + (i - 2.5f) * u
            p.color = color
            c.drawRect(left, ground - height * u, left + u * .92f, ground + u * 2f, p)
            c.drawPath(Path().apply {
                moveTo(left - u * .1f, ground - height * u); lineTo(left + u * .46f, ground - (height + 2.3f) * u); lineTo(left + u * 1.02f, ground - height * u); close()
            }, p)
            for (edge in floatArrayOf(0f, .92f)) c.drawPath(Path().apply {
                moveTo(left + (edge - .1f) * u, ground - height * u); lineTo(left + edge * u, ground - (height + .8f) * u); lineTo(left + (edge + .1f) * u, ground - height * u); close()
            }, p)
            for (row in 0 until height.toInt()) if (random.nextFloat() < .7f) {
                p.color = withAlpha(0xffff5a30.toInt(), .45f + random.nextFloat() * .45f)
                val wx = left + u * .46f; val wy = ground - (row + .55f) * u
                c.drawPath(Path().apply {
                    moveTo(wx - u * .1f, wy + u * .2f); lineTo(wx - u * .1f, wy - u * .08f); lineTo(wx, wy - u * .28f)
                    lineTo(wx + u * .1f, wy - u * .08f); lineTo(wx + u * .1f, wy + u * .2f); close()
                }, p)
            }
        }
    }

    /** Stone column with gilded bands and a hanging banner; [side] 0 is left, 1 is right. */
    private fun hall(c: Canvas, w: Float, h: Float, side: Float) {
        val s = if (side == 0f) 1f else -1f
        fun x(v: Float) = side * w + s * v * w
        fun slab(from: Float, to: Float, top: Float, bottom: Float) = c.drawRect(minOf(x(from), x(to)), top, maxOf(x(from), x(to)), bottom, p)
        p.shader = LinearGradient(x(0f), 0f, x(.075f), 0f, intArrayOf(0xff0a0506.toInt(), 0xff3a1d1c.toInt(), 0xff120809.toInt()), floatArrayOf(0f, .6f, 1f), Shader.TileMode.CLAMP)
        slab(0f, .07f, 0f, h)
        p.shader = null
        for (y in floatArrayOf(.045f, .43f)) {
            p.shader = LinearGradient(0f, h * y, 0f, h * y + w * .035f, intArrayOf(0xffffdf95.toInt(), 0xff7a4316.toInt()), null, Shader.TileMode.CLAMP)
            slab(0f, .082f, h * y, h * y + w * .03f)
            p.shader = null
        }
        val top = h * .062f + w * .01f; val bottom = h * .30f
        p.shader = LinearGradient(x(.085f), 0f, x(.205f), 0f, intArrayOf(0xff3a050b.toInt(), 0xff760c16.toInt(), 0xff30040a.toInt()), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
        val cloth = Path().apply { moveTo(x(.085f), top); lineTo(x(.205f), top); lineTo(x(.205f), bottom); lineTo(x(.145f), bottom - w * .06f); lineTo(x(.085f), bottom); close() }
        c.drawPath(cloth, p)
        p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = w * .004f; p.color = 0xffb97f35.toInt()
        c.drawPath(cloth, p)
        p.style = Paint.Style.FILL
        crownShape(c, x(.145f), h * .13f, w * .036f, 0xffd09a45.toInt())
        p.color = 0xff1a0508.toInt()
        c.drawPath(Effects.polygon(x(.145f), h * .19f, w * .034f, w * .012f, 4, 0f), p)
        p.color = 0xffd09a45.toInt()
        c.drawPath(Effects.polygon(x(.145f), h * .19f, w * .018f, w * .006f, 4, 0f), p)
    }

    private fun crownShape(c: Canvas, x: Float, y: Float, s: Float, color: Int) {
        p.color = color
        c.drawPath(Path().apply {
            moveTo(x - s * .8f, y + s * .6f); lineTo(x - s, y - s * .4f); lineTo(x - s * .45f, y + s * .05f); lineTo(x, y - s * .8f)
            lineTo(x + s * .45f, y + s * .05f); lineTo(x + s, y - s * .4f); lineTo(x + s * .8f, y + s * .6f); close()
        }, p)
    }

    fun background(c: Canvas, w: Int, h: Int, now: Long, dim: Float, animated: Boolean) {
        prepareScene(w, h)
        val fw = w.toFloat(); val fh = h.toFloat(); val s = now / 1000f
        sky?.let { c.drawBitmap(it, 0f, 0f, bitmapPaint) }
        land?.let { c.drawBitmap(it, 0f, 0f, bitmapPaint) }
        if (animated) {
            for (side in floatArrayOf(.035f, .965f)) flame(c, fw * side, fh * .425f, fw * .032f, s + side * 7f)
            for (band in 0..2) smoke(c, fw, fh, s, band)
            for (i in 0..25) {
                val phase = (s * (.05f + i % 5 * .013f) + i * .137f) % 1f
                val x = fw * ((i * .291f + .05f) % 1f) + sin(s * 1.3f + i) * fw * .03f
                val y = fh * (1.02f - phase * .95f)
                val alpha = sin(phase * 3.1416f) * (.65f + .35f * sin(s * 7f + i * 2f))
                p.color = withAlpha(0xffff5a28.toInt(), alpha * .22f); c.drawCircle(x, y, fw * .012f, p)
                p.color = withAlpha(if (i % 3 == 0) GLOW else 0xffff7a38.toInt(), alpha)
                c.drawPath(Effects.polygon(x, y, fw * (.004f + i % 4 * .0012f), fw * .002f, 2, s * 60f + i * 40f), p)
            }
        }
        if (dim > 0f) { p.color = withAlpha(INK, dim); c.drawRect(0f, 0f, fw, fh, p) }
    }

    private fun flame(c: Canvas, x: Float, y: Float, r: Float, s: Float) {
        p.shader = RadialGradient(x, y - r * .4f, r * 4.5f, intArrayOf(withAlpha(0xffff6a20.toInt(), .42f + .1f * sin(s * 9f)), 0x00ff6a20), null, Shader.TileMode.CLAMP)
        c.drawCircle(x, y - r * .4f, r * 4.5f, p)
        p.shader = null
        val colors = intArrayOf(0xffd8301a.toInt(), 0xffff8a2a.toInt(), 0xffffe08a.toInt())
        for (layer in 0..2) {
            val k = 1f - layer * .3f; val sway = sin(s * (6f + layer * 2f)) * r * .18f; val tall = r * (2.1f + .35f * sin(s * 8f + layer)) * k
            p.color = colors[layer]
            c.drawPath(Path().apply {
                moveTo(x - r * .6f * k, y); cubicTo(x - r * .9f * k, y - tall * .4f, x + sway - r * .1f, y - tall * .5f, x + sway, y - tall)
                cubicTo(x + sway + r * .15f, y - tall * .5f, x + r * .9f * k, y - tall * .4f, x + r * .6f * k, y); close()
            }, p)
        }
        p.shader = LinearGradient(x - r, y, x + r, y, intArrayOf(0xff6b3a12.toInt(), 0xffffd98a.toInt(), 0xff6b3a12.toInt()), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(Path().apply { moveTo(x - r * 1.1f, y - r * .1f); lineTo(x + r * 1.1f, y - r * .1f); lineTo(x + r * .4f, y + r * .9f); lineTo(x - r * .4f, y + r * .9f); close() }, p)
        p.shader = null
    }

    /** Slow red silk of smoke near the bottom of the screen. */
    private fun smoke(c: Canvas, w: Float, h: Float, s: Float, band: Int) {
        val base = h * (.80f + band * .075f)
        fun wave(x: Float) = sin(x * 4f + s * (.3f + band * .1f) + band * 2f) * h * .026f + sin(x * 9f - s * .4f) * h * .008f
        p.shader = LinearGradient(0f, base - h * .03f, 0f, base + h * .10f, intArrayOf(0x00c0151f, withAlpha(CRIMSON, .24f + .05f * sin(s + band)), 0x00c0151f), floatArrayOf(0f, .3f, 1f), Shader.TileMode.CLAMP)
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
        p.shader = LinearGradient(r.left, r.top, r.left, r.bottom, fill, floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(shape, p)
        p.shader = goldEdge(r)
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
        p.shader = LinearGradient(x - s, y - s, x + s, y + s, intArrayOf(0xffffe6a0.toInt(), 0xff8a4d18.toInt()), null, Shader.TileMode.CLAMP)
        c.drawPath(diamond(1f), p)
        p.shader = LinearGradient(x, y - s, x, y + s, intArrayOf(0xffff6a5e.toInt(), 0xffc20f1c.toInt(), 0xff5c040c.toInt()), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(diamond(.72f), p)
        p.shader = null
        p.color = 0xaaffd0c4.toInt()
        c.drawPath(Path().apply { moveTo(x, y - s * .75f); lineTo(x - s * .5f, y - s * .05f); lineTo(x - s * .12f, y - s * .2f); close() }, p)
    }

    /** The large pointed PLAY button. */
    fun playButton(c: Canvas, r: RectF, value: String, w: Float, now: Long, pressed: Boolean) {
        c.save()
        if (pressed) c.scale(.95f, .95f, r.centerX(), r.centerY())
        val cy = r.centerY(); val glow = .5f + .5f * sin(now / 420f)
        p.shader = RadialGradient(r.centerX(), cy, r.width() * .62f, intArrayOf(withAlpha(0xffff2a20.toInt(), .30f + .18f * glow), 0x00ff2a20), null, Shader.TileMode.CLAMP)
        c.drawCircle(r.centerX(), cy, r.width() * .62f, p)
        p.shader = goldEdge(r)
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
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(0xffe0202c.toInt(), 0xff8a0a14.toInt(), 0xff4e050b.toInt(), 0xffa3101a.toInt()), floatArrayOf(0f, .45f, .7f, 1f), Shader.TileMode.CLAMP)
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
        p.shader = LinearGradient(0f, cy - size * .5f, 0f, cy + size * .5f, intArrayOf(0xfffff0b8.toInt(), 0xffd98f35.toInt()), null, Shader.TileMode.CLAMP)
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
        p.shader = goldEdge(RectF(x - s, y - s, x + s, y + s)); c.drawPath(hexagon(1f), p)
        p.shader = LinearGradient(0f, y - s, 0f, y + s, if (lit) intArrayOf(0xffc41822.toInt(), 0xff4e050b.toInt()) else intArrayOf(0xff2f2022.toInt(), 0xff0d0607.toInt()), null, Shader.TileMode.CLAMP)
        c.drawPath(hexagon(.90f), p)
        p.shader = null
        icon(c, icon, x, y, s * .46f)
        label(c, caption, x, r.bottom - r.height() * .03f, r.height() * .15f, IVORY, r.width() * 1.08f, bold = true)
        c.restore()
    }

    private fun icon(c: Canvas, name: String, x: Float, y: Float, s: Float) {
        val gold = LinearGradient(0f, y - s, 0f, y + s, intArrayOf(0xffffecb0.toInt(), 0xffe0a048.toInt(), 0xffa86524.toInt()), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        p.color = GOLD; p.shader = gold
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
            "HOME" -> { poly(0f, -.95f, 1f, .02f, .7f, .02f, .7f, .85f, .2f, .85f, .2f, .3f, -.2f, .3f, -.2f, .85f, -.7f, .85f, -.7f, .02f, -1f, .02f) }
            "SETTINGS" -> {
                for (i in 0..7) { val a = i * .7854f; val ax = cos(a); val ay = sin(a); poly(ax * 1f - ay * .17f, ay * 1f + ax * .17f, ax * 1f + ay * .17f, ay * 1f - ax * .17f, ax * .5f + ay * .26f, ay * .5f - ax * .26f, ax * .5f - ay * .26f, ay * .5f + ax * .26f) }
                c.drawCircle(x, y, s * .72f, p); p.shader = null; p.color = 0xff1b0e0f.toInt(); c.drawCircle(x, y, s * .32f, p)
            }
            "COLLECTION" -> { for (i in -1..1) { val o = i * .42f; p.shader = gold; poly(o - .42f, -.7f + kotlin.math.abs(i) * .16f, o + .42f, -.7f + kotlin.math.abs(i) * .16f, o + .42f, .7f + kotlin.math.abs(i) * .16f, o - .42f, .7f + kotlin.math.abs(i) * .16f)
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

    /** Portrait in a gold laurel ring. */
    fun guardian(c: Canvas, name: String, x: Float, y: Float, r: Float, now: Long, animated: Boolean = true) {
        val s = if (animated) now / 1000f else 0f
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(x, y - r * .2f, r * 1.1f, intArrayOf(if (name == PLAYER) 0xff5a4a3c.toInt() else 0xff7c1222.toInt(), 0xff12060a.toInt()), null, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, p)
        p.shader = null
        c.save()
        c.clipPath(Path().apply { addCircle(x, y, r * .97f, Path.Direction.CW) })
        bust(c, name, x, y + r * .10f, r * .86f, s)
        c.restore()
        val edge = goldEdge(RectF(x - r, y - r, x + r, y + r))
        p.shader = edge; p.style = Paint.Style.STROKE; p.strokeWidth = r * .09f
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

    /**
     * Crowned head and shoulders. [s] is animation time in seconds (0 for a still portrait).
     * The face spans about 0.9 r in height and the shoulders reach roughly 1.2 r to each side.
     */
    fun bust(c: Canvas, name: String, x: Float, y: Float, r: Float, s: Float) {
        val king = name == KING; val player = name == PLAYER
        fun px(v: Float) = x + v * r
        fun py(v: Float) = y + v * r
        val sway = sin(s * 1.1f) * .035f
        val hair = if (king) intArrayOf(0xff3a2a2c.toInt(), 0xff120b0d.toInt()) else if (player) intArrayOf(0xfff6d58c.toInt(), 0xff8a5520.toInt()) else intArrayOf(0xfff0eaf0.toInt(), 0xff6f6272.toInt())
        val armour = if (player) intArrayOf(0xfff4ead8.toInt(), 0xff8d7a66.toInt()) else intArrayOf(0xff3b2c30.toInt(), 0xff0c0608.toInt())
        val skin = intArrayOf(0xfff7cfb4.toInt(), 0xffc98a70.toInt(), 0xff4a1e20.toInt())
        val iris = if (player) 0xff5ab4f0.toInt() else 0xffff2a2a.toInt()
        val gold = LinearGradient(px(-.5f), py(-1.1f), px(.5f), py(-.4f), intArrayOf(0xffffeaa8.toInt(), 0xffc07a2c.toInt(), 0xffffd374.toInt(), 0xff7c4314.toInt()), floatArrayOf(0f, .4f, .65f, 1f), Shader.TileMode.CLAMP)
        fun fill(shader: Shader?, color: Int, path: Path) { p.style = Paint.Style.FILL; p.color = color; p.shader = shader; c.drawPath(path, p); p.shader = null }
        fun line(width: Float, color: Int, path: Path, shader: Shader? = null) { p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = r * width; p.color = color; p.shader = shader; c.drawPath(path, p); p.shader = null; p.strokeCap = Paint.Cap.BUTT; p.style = Paint.Style.FILL }
        val hairShade = LinearGradient(px(-.6f), py(-.6f), px(.7f), py(.9f), hair, null, Shader.TileMode.CLAMP)

        // Hair behind the shoulders, drifting to the right
        val long = if (king) .42f else 1.05f
        fill(hairShade, 0, Path().apply {
            moveTo(px(-.10f), py(-.80f))
            cubicTo(px(-.62f), py(-.82f), px(-.66f), py(-.20f), px(-.60f), py(.10f))
            cubicTo(px(-.56f), py(.4f), px(-.86f + sway), py(long * .7f), px(-.66f + sway), py(long))
            cubicTo(px(-.3f), py(long * .8f), px(.3f), py(long * .8f), px(.70f + sway * 2f), py(long))
            cubicTo(px(1.02f + sway * 3f), py(long * .62f), px(.60f), py(.35f), px(.62f), py(.02f))
            cubicTo(px(.66f), py(-.45f), px(.50f), py(-.84f), px(-.10f), py(-.80f)); close()
        })
        if (!king) for (i in 0..4) line(.028f, hair[0], Path().apply {
            val k = i * .09f
            moveTo(px(.50f), py(-.30f + k)); cubicTo(px(.72f), py(.05f + k), px(.62f + sway * 2f), py(.35f + k), px(.98f + k * .6f + sway * 5f), py(.42f + k * 1.4f + sway))
        }, hairShade)

        // Shoulders and neck
        fill(LinearGradient(px(-.2f), py(.2f), px(.25f), py(.75f), skin, floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP), 0, Path().apply {
            moveTo(px(-.19f), py(.10f)); lineTo(px(.19f), py(.10f)); cubicTo(px(.20f), py(.45f), px(.35f), py(.55f), px(.62f), py(.62f)); lineTo(px(.40f), py(1.1f)); lineTo(px(-.40f), py(1.1f)); lineTo(px(-.62f), py(.62f))
            cubicTo(px(-.35f), py(.55f), px(-.20f), py(.45f), px(-.19f), py(.10f)); close()
        })
        val armourShade = LinearGradient(px(-1f), py(.5f), px(1f), py(1.3f), armour, null, Shader.TileMode.CLAMP)
        for (side in floatArrayOf(-1f, 1f)) {
            fill(armourShade, 0, Path().apply {
                moveTo(px(side * .26f), py(.50f)); cubicTo(px(side * .5f), py(.52f), px(side * .9f), py(.50f), px(side * 1.15f), py(.86f))
                lineTo(px(side * 1.20f), py(2.3f)); lineTo(px(0f), py(2.3f)); lineTo(px(0f), py(.98f)); cubicTo(px(side * .2f), py(.95f), px(side * .28f), py(.72f), px(side * .26f), py(.50f)); close()
            })
            line(.035f, 0, Path().apply { moveTo(px(side * .26f), py(.50f)); cubicTo(px(side * .28f), py(.72f), px(side * .2f), py(.95f), px(0f), py(.98f)) }, gold)
            for (plate in 0..1) {
                val o = plate * .20f
                val path = Path().apply { moveTo(px(side * (.42f + o)), py(.60f + o * .5f)); cubicTo(px(side * (.62f + o)), py(.42f + o), px(side * (.86f + o)), py(.50f + o), px(side * (1.12f + o * .6f)), py(.62f + o)); cubicTo(px(side * (1.0f + o * .4f)), py(.80f + o), px(side * (.70f + o)), py(.86f + o), px(side * (.42f + o)), py(.60f + o * .5f)); close() }
                fill(armourShade, 0, path); line(.026f, 0, path, gold)
            }
            if (king) for (row in 0..3) for (i in 0..15) {
                val k = i / 15f; val jitter = sin(i * 2.7f + row * 1.9f) * .03f
                val fx = side * (.20f + k * .86f); val fy = .40f + k * .20f + row * .085f + jitter
                fill(null, (if ((i + row) % 3 == 0) 0xff6a5656 else if ((i + row) % 3 == 1) 0xff3a2c2e else 0xff211719).toInt(), Path().apply {
                    moveTo(px(fx - .055f), py(fy)); lineTo(px(fx + .055f), py(fy)); lineTo(px(fx + side * .07f + jitter), py(fy + .19f)); close()
                })
            }
        }
        gem(c, px(0f), py(.98f), r * .085f)

        // Face with one side in shadow
        val jaw = if (king) .36f else .29f
        val face = Path().apply {
            moveTo(px(-.36f), py(-.42f)); cubicTo(px(-.42f), py(-.10f), px(-jaw - .04f), py(.10f), px(-jaw * .52f), py(.26f))
            cubicTo(px(-.08f), py(.36f), px(.08f), py(.36f), px(jaw * .52f), py(.26f))
            cubicTo(px(jaw + .04f), py(.10f), px(.42f), py(-.10f), px(.36f), py(-.42f)); cubicTo(px(.2f), py(-.62f), px(-.2f), py(-.62f), px(-.36f), py(-.42f)); close()
        }
        fill(LinearGradient(px(-.38f), py(-.3f), px(.42f), py(.1f), skin, floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP), 0, face)
        // Hard shadow falling from the brow and nose across the far cheek
        fill(LinearGradient(px(0f), 0f, px(.40f), 0f, intArrayOf(0x443a0c14, 0xaa2a0810.toInt()), null, Shader.TileMode.CLAMP), 0, Path().apply {
            moveTo(px(.03f), py(-.52f)); lineTo(px(.05f), py(-.20f)); lineTo(px(.085f), py(.02f)); lineTo(px(.02f), py(.07f)); cubicTo(px(.05f), py(.14f), px(.04f), py(.24f), px(.02f), py(.335f))
            cubicTo(px(.10f), py(.33f), px(jaw * .4f), py(.29f), px(jaw * .52f), py(.26f)); cubicTo(px(jaw + .04f), py(.10f), px(.42f), py(-.10f), px(.36f), py(-.42f)); cubicTo(px(.25f), py(-.56f), px(.12f), py(-.57f), px(.03f), py(-.52f)); close()
        })
        fill(LinearGradient(0f, py(.26f), 0f, py(.62f), intArrayOf(0xcc2a0a10.toInt(), 0x002a0a10), null, Shader.TileMode.CLAMP), 0, Path().apply {
            moveTo(px(-jaw * .52f), py(.26f)); cubicTo(px(-.08f), py(.36f), px(.08f), py(.36f), px(jaw * .52f), py(.26f)); lineTo(px(.20f), py(.30f)); cubicTo(px(.21f), py(.48f), px(.34f), py(.55f), px(.5f), py(.60f)); lineTo(px(-.12f), py(.62f)); lineTo(px(-.19f), py(.30f)); close()
        })
        val blink = s > 0f && s % 4.6f > 4.45f
        for (side in floatArrayOf(-1f, 1f)) {
            val ex = side * .165f; val tilt = side * .03f
            fill(null, 0x66401018, Path().apply { moveTo(px(ex - .13f), py(-.13f)); cubicTo(px(ex - .06f), py(-.25f), px(ex + .06f), py(-.25f), px(ex + .13f), py(-.13f)); cubicTo(px(ex + .05f), py(-.07f), px(ex - .05f), py(-.07f), px(ex - .13f), py(-.13f)); close() })
            if (!blink) {
                fill(null, (if (side < 0) 0xfff4e4d8 else 0xffb89a94).toInt(), Path().apply { moveTo(px(ex - side * .095f), py(-.12f)); cubicTo(px(ex - .03f), py(-.19f), px(ex + .03f), py(-.19f), px(ex + side * .105f), py(-.155f)); cubicTo(px(ex + .03f), py(-.09f), px(ex - .03f), py(-.085f), px(ex - side * .095f), py(-.12f)); close() })
                if (!player) {
                    p.shader = RadialGradient(px(ex), py(-.142f), r * .13f, intArrayOf(0x88ff2a1a.toInt(), 0x00ff2a1a), null, Shader.TileMode.CLAMP)
                    c.drawCircle(px(ex), py(-.142f), r * .13f, p); p.shader = null
                }
                p.color = iris; c.drawCircle(px(ex), py(-.142f), r * .040f, p)
                p.color = 0xff160507.toInt(); c.drawCircle(px(ex), py(-.142f), r * .019f, p)
                p.color = 0xffffffff.toInt(); c.drawCircle(px(ex - .014f), py(-.158f), r * .010f, p)
            }
            line(if (king) .020f else .030f, 0xff1c0a0c.toInt(), Path().apply { moveTo(px(ex - side * .10f), py(-.115f)); cubicTo(px(ex - .03f), py(if (blink) -.10f else -.20f), px(ex + .03f), py(if (blink) -.10f else -.20f), px(ex + side * (if (king) .11f else .135f)), py(-.165f)) })
            line(if (king) .050f else .026f, if (king) 0xff1c1012.toInt() else if (player) 0xff8a5a28.toInt() else 0xff6c5a62.toInt(), Path().apply { moveTo(px(ex - side * .09f), py(-.235f + side * tilt)); cubicTo(px(ex), py(-.30f), px(ex + side * .06f), py(-.30f), px(ex + side * .15f), py(-.255f)) })
        }
        line(.016f, 0x885a2420.toInt(), Path().apply { moveTo(px(.035f), py(-.16f)); cubicTo(px(.05f), py(-.05f), px(.065f), py(0f), px(.045f), py(.035f)); lineTo(px(-.02f), py(.045f)) })
        fill(null, if (king) 0xffa8584e.toInt() else 0xffc01828.toInt(), Path().apply {
            moveTo(px(-.10f), py(.135f)); cubicTo(px(-.05f), py(.105f), px(-.02f), py(.105f), px(0f), py(.12f)); cubicTo(px(.02f), py(.105f), px(.05f), py(.105f), px(.10f), py(.135f))
            cubicTo(px(.05f), py(if (king) .165f else .195f), px(-.05f), py(if (king) .165f else .195f), px(-.10f), py(.135f)); close()
        })
        line(.010f, 0xff4a0a10.toInt(), Path().apply { moveTo(px(-.10f), py(.135f)); cubicTo(px(-.03f), py(.148f), px(.03f), py(.148f), px(.10f), py(.135f)) })
        if (king) fill(null, 0x55201014, Path().apply {
            moveTo(px(-.36f), py(-.02f)); cubicTo(px(-.3f), py(.12f), px(-.2f), py(.08f), px(-.12f), py(.09f)); lineTo(px(.12f), py(.09f)); cubicTo(px(.2f), py(.08f), px(.3f), py(.12f), px(.36f), py(-.02f))
            cubicTo(px(.36f), py(.2f), px(.16f), py(.36f), px(0f), py(.35f)); cubicTo(px(-.16f), py(.36f), px(-.36f), py(.2f), px(-.36f), py(-.02f)); close()
        })

        // Front hair: two curtains from a centre parting
        for (side in floatArrayOf(-1f, 1f)) {
            val end = if (king) .10f else .62f
            fill(hairShade, 0, Path().apply {
                moveTo(px(side * -.02f), py(-.66f)); cubicTo(px(side * .30f), py(-.70f), px(side * .52f), py(-.50f), px(side * .53f), py(-.12f))
                cubicTo(px(side * .55f), py(end * .4f), px(side * .48f), py(end * .7f), px(side * (.60f) + sway), py(end)); cubicTo(px(side * .40f), py(end * .8f), px(side * .36f), py(end * .4f), px(side * .36f), py(-.05f))
                cubicTo(px(side * .36f), py(-.28f), px(side * .22f), py(-.42f), px(side * -.02f), py(-.66f)); close()
            })
            for (i in 0..2) line(.012f, withAlpha(if (i == 1) 0xffffffff.toInt() else hair[1], .35f), Path().apply {
                val k = i * .045f; moveTo(px(side * (.10f + k)), py(-.62f)); cubicTo(px(side * (.34f + k)), py(-.50f), px(side * (.38f + k)), py(-.20f), px(side * (.40f + k)), py(end * .45f))
            })
            if (!king) { gem(c, px(side * .37f), py(.12f), r * .036f); gem(c, px(side * .37f), py(.21f), r * .05f) }
        }

        // Crown
        c.save()
        c.translate(0f, r * .07f)
        val crown = Path().apply {
            moveTo(px(-.46f), py(-.52f)); lineTo(px(-.60f), py(-.88f)); lineTo(px(-.38f), py(-.74f)); lineTo(px(-.28f), py(-1.02f)); lineTo(px(-.14f), py(-.80f))
            lineTo(px(0f), py(-1.20f)); lineTo(px(.14f), py(-.80f)); lineTo(px(.28f), py(-1.02f)); lineTo(px(.38f), py(-.74f)); lineTo(px(.60f), py(-.88f)); lineTo(px(.46f), py(-.52f))
            cubicTo(px(.2f), py(-.64f), px(-.2f), py(-.64f), px(-.46f), py(-.52f)); close()
        }
        fill(gold, 0, crown); line(.018f, 0xff4a240c.toInt(), crown)
        line(.03f, 0, Path().apply { moveTo(px(-.47f), py(-.57f)); cubicTo(px(-.2f), py(-.69f), px(.2f), py(-.69f), px(.47f), py(-.57f)) }, LinearGradient(px(-.4f), 0f, px(.4f), 0f, intArrayOf(0xfffff0b8.toInt(), 0xffb06a22.toInt()), null, Shader.TileMode.CLAMP))
        gem(c, px(0f), py(-.84f), r * .085f)
        for (side in floatArrayOf(-1f, 1f)) { gem(c, px(side * .27f), py(-.77f), r * .055f); gem(c, px(side * .45f), py(-.69f), r * .04f) }
        c.restore()
        // Red rim light on the hair
        line(.016f, 0xaaff4a30.toInt(), Path().apply { moveTo(px(.50f), py(-.44f)); cubicTo(px(.60f), py(-.25f), px(.60f), py(-.05f), px(.61f), py(.05f)) })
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
            p.shader = RadialGradient(x(bx - size * .35f), y(by - size * .35f), size * r * 1.5f, intArrayOf(metal[1], metal[2], metal[3]), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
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
        p.color = 0x4d000000
        c.drawOval(x(-.80f), y(.74f), x(.86f), y(1.08f), p)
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
                p.style = Paint.Style.STROKE; p.strokeWidth = outline
                for (i in 0..2) c.drawLine(x(-.44f + i * .05f), y(.16f - i * .24f), x(-.20f + i * .06f), y(.04f - i * .22f), p)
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
            }
        }
        shape(rounded(.60f, .56f, .74f))
        shape(rounded(.72f, .72f, .94f))
    }

    // ---------------------------------------------------------------- board

    fun boardFrame(c: Canvas, r: RectF, w: Float) {
        val m = w * .026f
        val outer = RectF(r.left - m, r.top - m, r.right + m, r.bottom + m)
        for (i in 3 downTo 1) { p.color = withAlpha(0xffff2018.toInt(), .07f); val g = m * i * .7f; c.drawRoundRect(outer.left - g, outer.top - g, outer.right + g, outer.bottom + g, m, m, p) }
        p.color = 0xff120809.toInt(); c.drawRect(outer.left, outer.top, outer.right, outer.bottom, p)
        p.style = Paint.Style.STROKE
        p.shader = goldEdge(outer); p.strokeWidth = w * .009f
        c.drawRect(outer.left, outer.top, outer.right, outer.bottom, p)
        p.strokeWidth = w * .0035f
        c.drawRect(r.left - w * .004f, r.top - w * .004f, r.right + w * .004f, r.bottom + w * .004f, p)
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
    }

    fun square(c: Canvas, x: Float, y: Float, cell: Float, base: Int, light: Boolean) {
        val lift = if (light) 14 else 16
        val top = Color.rgb((Color.red(base) + lift).coerceAtMost(255), (Color.green(base) + lift).coerceAtMost(255), (Color.blue(base) + lift).coerceAtMost(255))
        p.shader = LinearGradient(x, y, x + cell, y + cell, top, base, Shader.TileMode.CLAMP)
        c.drawRect(x, y, x + cell, y + cell, p)
        p.shader = null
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
    }

    /** Fine marble cracks and a bevel; kept inside the square. */
    private fun veins(c: Canvas, x: Float, y: Float, cell: Float, light: Boolean, random: Random) {
        p.style = Paint.Style.STROKE
        repeat(4) {
            var vx = random.nextFloat(); var vy = random.nextFloat()
            p.strokeWidth = cell * (.005f + random.nextFloat() * .010f)
            p.color = withAlpha(if (light) 0xffff9a80.toInt() else 0xffd8c0a8.toInt(), if (light) .10f + random.nextFloat() * .22f else .04f + random.nextFloat() * .08f)
            c.drawPath(Path().apply {
                moveTo(x + vx * cell, y + vy * cell)
                repeat(5) { vx = (vx + random.nextFloat() * .36f - .18f).coerceIn(.02f, .98f); vy = (vy + random.nextFloat() * .36f - .18f).coerceIn(.02f, .98f); lineTo(x + vx * cell, y + vy * cell) }
            }, p)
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
