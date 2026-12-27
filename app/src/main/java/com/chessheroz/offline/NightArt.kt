package com.chessheroz.offline

import android.graphics.*
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Original moonlit-kingdom artwork. Everything is drawn in code; no image files are used. */
internal class NightArt {
    companion object {
        val NIGHT = 0xff070b1a.toInt()
        val SILVER = 0xffe6ebff.toInt()
        val MUTED = 0xff9aa6d6.toInt()
        val TEAL = 0xff6fe3d6.toInt()
        val VIOLET = 0xff8f7bff.toInt()
        val ROSE = 0xffff6b8a.toInt()
        val LAMP = 0xffffcf87.toInt()
        const val OWL = "LYRA"
        const val STAG = "ORION"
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
              heading: Boolean = false, bold: Boolean = false, left: Boolean = false) {
        t.textAlign = if (left) Paint.Align.LEFT else Paint.Align.CENTER
        t.typeface = if (heading) serif else if (bold) sansBold else sans
        t.textSize = size
        val width = t.measureText(value)
        if (width > maxWidth) t.textSize = size * maxWidth / width
        t.color = color
        c.drawText(value, x, y, t)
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
        sky = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bitmap ->
            val c = Canvas(bitmap)
            p.style = Paint.Style.FILL
            p.shader = LinearGradient(0f, 0f, 0f, fh, intArrayOf(0xff0a0f2b.toInt(), 0xff232462.toInt(), 0xff3b2f74.toInt(), 0xff0b0f24.toInt()),
                floatArrayOf(0f, .26f, .44f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, fw, fh, p)
            p.shader = null
            repeat(150) {
                p.color = withAlpha(NightArt.SILVER, .15f + random.nextFloat() * .65f)
                c.drawCircle(random.nextFloat() * fw, random.nextFloat() * fh * .46f, fw * (.0008f + random.nextFloat() * .0018f), p)
            }
            val mx = fw * .5f; val my = fh * .275f; val mr = fw * .27f
            p.shader = RadialGradient(mx, my, mr * 2.1f, intArrayOf(0x66a9b8ff, 0x22a9b8ff, 0x00a9b8ff), floatArrayOf(.3f, .6f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(mx, my, mr * 2.1f, p)
            p.shader = RadialGradient(mx - mr * .3f, my - mr * .35f, mr * 1.7f,
                intArrayOf(0xfff3f5ff.toInt(), 0xffc6cff5.toInt(), 0xff8d97d2.toInt()), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(mx, my, mr, p)
            p.shader = null
            for (crater in listOf(floatArrayOf(-.62f, -.2f, .13f), floatArrayOf(.55f, -.5f, .1f), floatArrayOf(.68f, .18f, .15f),
                floatArrayOf(-.45f, .6f, .12f), floatArrayOf(-.3f, -.72f, .08f), floatArrayOf(.35f, .74f, .09f))) {
                p.color = 0x2a5a66a8
                c.drawCircle(mx + crater[0] * mr, my + crater[1] * mr, crater[2] * mr, p)
                p.color = 0x22ffffff
                c.drawCircle(mx + (crater[0] + .015f) * mr, my + (crater[1] + .02f) * mr, crater[2] * mr * .82f, p)
            }
        }
        land = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bitmap ->
            val c = Canvas(bitmap)
            ridge(c, fw, fh, .425f, .035f, 0xff2c2b66.toInt(), 1.3f)
            ridge(c, fw, fh, .445f, .022f, 0xff1c1e4c.toInt(), 3.1f)
            castle(c, fw * .13f, fh * .47f, fw * .055f, 0xff11143a.toInt(), random)
            castle(c, fw * .88f, fh * .475f, fw * .047f, 0xff11143a.toInt(), random)
            p.shader = LinearGradient(0f, fh * .44f, 0f, fh, intArrayOf(0xff11143a.toInt(), 0xff0a0d24.toInt(), 0xff060817.toInt()),
                floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP)
            val ground = Path().apply {
                moveTo(0f, fh * .465f)
                cubicTo(fw * .3f, fh * .445f, fw * .7f, fh * .475f, fw, fh * .462f)
                lineTo(fw, fh); lineTo(0f, fh); close()
            }
            c.drawPath(ground, p)
            p.shader = null
        }
    }

    private fun ridge(c: Canvas, w: Float, h: Float, base: Float, height: Float, color: Int, seed: Float) {
        p.color = color
        c.drawPath(Path().apply {
            moveTo(0f, h * .5f)
            for (i in 0..28) {
                val wave = sin(i * .9f + seed) * .5f + sin(i * 2.3f + seed * 2f) * .35f
                lineTo(w * i / 28f, h * (base - height * wave))
            }
            lineTo(w, h * .5f); close()
        }, p)
    }

    /** Silhouette of five towers with pointed roofs; [u] is one tower width. */
    private fun castle(c: Canvas, x: Float, ground: Float, u: Float, color: Int, random: Random) {
        val heights = floatArrayOf(2.2f, 3.6f, 5.2f, 3.1f, 1.9f)
        heights.forEachIndexed { i, height ->
            val left = x + (i - 2.5f) * u
            p.color = color
            c.drawRect(left, ground - height * u, left + u * .86f, ground + u, p)
            c.drawPath(Path().apply {
                moveTo(left - u * .14f, ground - height * u)
                lineTo(left + u * .43f, ground - (height + 1.5f) * u)
                lineTo(left + u, ground - height * u); close()
            }, p)
            for (row in 0 until height.toInt()) if (random.nextFloat() < .75f) {
                p.color = withAlpha(LAMP, .55f + random.nextFloat() * .4f)
                c.drawRoundRect(left + u * .33f, ground - (row + .85f) * u, left + u * .53f, ground - (row + .5f) * u, u * .1f, u * .1f, p)
            }
        }
    }

    fun background(c: Canvas, w: Int, h: Int, now: Long, dim: Float, animated: Boolean) {
        prepareScene(w, h)
        val fw = w.toFloat(); val fh = h.toFloat()
        sky?.let { c.drawBitmap(it, 0f, 0f, bitmapPaint) }
        if (animated) {
            val s = now / 1000f
            for (band in 0..2) aurora(c, fw, fh, s, band)
            for (i in 0..13) {
                val glow = .5f + .5f * sin(s * (1.1f + i % 4 * .4f) + i * 1.7f)
                val x = fw * ((i * .377f + .06f) % 1f); val y = fh * (.02f + (i * .213f) % .36f)
                p.color = withAlpha(SILVER, glow * .9f)
                c.drawPath(Effects.polygon(x, y, fw * (.006f + .007f * glow), fw * .0016f, 4, 0f), p)
            }
        }
        land?.let { c.drawBitmap(it, 0f, 0f, bitmapPaint) }
        if (animated) {
            val s = now / 1000f
            for (i in 0..15) {
                val phase = (s * (.035f + i % 5 * .008f) + i * .137f) % 1f
                val x = fw * ((i * .291f + .05f) % 1f) + sin(s * .8f + i) * fw * .025f
                val alpha = sin(phase * 3.1416f) * .75f
                p.color = withAlpha(if (i % 3 == 0) LAMP else TEAL, alpha * .25f)
                c.drawCircle(x, fh * (1f - phase * .62f), fw * .011f, p)
                p.color = withAlpha(if (i % 3 == 0) LAMP else TEAL, alpha)
                c.drawCircle(x, fh * (1f - phase * .62f), fw * .0035f, p)
            }
        }
        if (dim > 0f) { p.color = withAlpha(NIGHT, dim); c.drawRect(0f, 0f, fw, fh, p) }
    }

    private fun aurora(c: Canvas, w: Float, h: Float, s: Float, band: Int) {
        val top = h * (.05f + band * .055f)
        val color = if (band == 1) VIOLET else TEAL
        fun wave(x: Float) = sin(x * 5f + s * (.35f + band * .12f) + band * 2f) * h * .018f + sin(x * 11f - s * .5f) * h * .006f
        p.shader = LinearGradient(0f, top - h * .02f, 0f, top + h * .12f,
            intArrayOf(withAlpha(color, 0f), withAlpha(color, .20f + .06f * sin(s * .7f + band)), withAlpha(color, 0f)), floatArrayOf(0f, .3f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(Path().apply {
            moveTo(0f, top + wave(0f))
            for (i in 1..20) lineTo(w * i / 20f, top + wave(i / 20f))
            for (i in 20 downTo 0) lineTo(w * i / 20f, top + h * .10f + wave(i / 20f + .3f))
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

    fun panel(c: Canvas, r: RectF, w: Float, active: Boolean = false, solid: Boolean = false) {
        val shape = cut(r, minOf(r.height() * .24f, w * .035f))
        p.style = Paint.Style.FILL
        val top = if (active) 0xf0355a8c.toInt() else if (solid) 0xff20265a.toInt() else 0xd8232a5c.toInt()
        val bottom = if (active) 0xf02a2f72.toInt() else if (solid) 0xff0d1130.toInt() else 0xd80f1434.toInt()
        p.shader = LinearGradient(r.left, r.top, r.left, r.bottom, intArrayOf(top, bottom), null, Shader.TileMode.CLAMP)
        c.drawPath(shape, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = w * (if (active) .004f else .0024f)
        p.color = if (active) TEAL else 0xff5d6bb0.toInt()
        c.drawPath(shape, p)
        p.style = Paint.Style.FILL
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
                p.color = withAlpha(SILVER, .22f * sin(sweep * 3.1416f))
                c.drawPath(Path().apply {
                    moveTo(x + r.height() * .35f, r.top); lineTo(x + r.height() * .7f, r.top)
                    lineTo(x + r.height() * .35f, r.bottom); lineTo(x, r.bottom); close()
                }, p)
            }
        }
        if (gems) for (x in floatArrayOf(r.left + r.height() * .42f, r.right - r.height() * .42f)) {
            p.color = if (active) TEAL else 0xff7f8bd0.toInt()
            c.drawPath(Effects.polygon(x, r.centerY(), w * .014f, w * .0055f, 4, 0f), p)
        }
        label(c, value, r.centerX(), r.centerY() + w * textSize * .35f, w * textSize, SILVER, r.width() * (if (gems) .72f else .88f), bold = true)
        c.restore()
    }

    // ---------------------------------------------------------------- guardians

    fun guardian(c: Canvas, name: String, x: Float, y: Float, r: Float, now: Long, animated: Boolean = true) {
        val s = if (animated) now / 1000f else 0f
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(x, y, r, intArrayOf(0xff31408a.toInt(), 0xff161b48.toInt()), null, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.color = SILVER; p.strokeWidth = r * .03f
        c.drawCircle(x, y, r, p)
        p.color = withAlpha(TEAL, .8f); p.strokeWidth = r * .02f
        for (i in 0 until 24) {
            val angle = i * .2618f + s * .15f
            val length = if (i % 6 == 0) 1.20f else 1.12f
            c.drawLine(x + cos(angle) * r * 1.06f, y + sin(angle) * r * 1.06f, x + cos(angle) * r * length, y + sin(angle) * r * length, p)
        }
        p.style = Paint.Style.FILL
        for (i in 0..2) {
            val angle = -s * .5f + i * 2.0944f
            p.color = if (i == 0) LAMP else SILVER
            c.drawPath(Effects.polygon(x + cos(angle) * r * 1.2f, y + sin(angle) * r * 1.2f, r * .07f, r * .02f, 4, 0f), p)
        }
        if (name == STAG) stag(c, x, y, r, s) else owl(c, x, y, r, s)
    }

    private fun owl(c: Canvas, x: Float, y: Float, r: Float, s: Float) {
        fun px(v: Float) = x + v * r
        fun py(v: Float) = y + v * r
        fun fill(color: Int, path: Path) { p.color = color; c.drawPath(path, p) }
        for (side in floatArrayOf(-1f, 1f)) fill(0xff4b5cab.toInt(), Path().apply {
            moveTo(px(side * .30f), py(-.10f))
            cubicTo(px(side * .72f), py(.02f), px(side * .68f), py(.50f), px(side * .30f), py(.76f))
            cubicTo(px(side * .36f), py(.4f), px(side * .28f), py(.15f), px(side * .30f), py(-.10f)); close()
        })
        fill(0xff7d8fd8.toInt(), Path().apply {
            moveTo(px(0f), py(-.35f))
            cubicTo(px(.62f), py(-.35f), px(.50f), py(.62f), px(0f), py(.80f))
            cubicTo(px(-.50f), py(.62f), px(-.62f), py(-.35f), px(0f), py(-.35f)); close()
        })
        p.style = Paint.Style.STROKE; p.strokeWidth = r * .035f; p.color = 0xffd7defc.toInt()
        for (row in 0..2) for (column in -1..1) {
            if (row == 2 && column != 0) continue
            val fx = px(column * .19f); val fy = py(.16f + row * .16f)
            c.drawPath(Path().apply { moveTo(fx - r * .07f, fy); lineTo(fx, fy + r * .06f); lineTo(fx + r * .07f, fy) }, p)
        }
        p.style = Paint.Style.FILL
        fill(0xff93a4ea.toInt(), Path().apply {
            moveTo(px(-.52f), py(-.72f)); lineTo(px(-.16f), py(-.54f)); lineTo(px(.16f), py(-.54f)); lineTo(px(.52f), py(-.72f))
            cubicTo(px(.58f), py(-.30f), px(.44f), py(.02f), px(0f), py(.08f))
            cubicTo(px(-.44f), py(.02f), px(-.58f), py(-.30f), px(-.52f), py(-.72f)); close()
        })
        val blink = if (s % 4.2f > 4.02f) .12f else 1f
        for (side in floatArrayOf(-1f, 1f)) {
            p.color = 0xffeef1ff.toInt(); c.drawCircle(px(side * .22f), py(-.27f), r * .2f, p)
            p.color = TEAL
            c.drawOval(px(side * .22f) - r * .145f, py(-.27f) - r * .145f * blink, px(side * .22f) + r * .145f, py(-.27f) + r * .145f * blink, p)
            if (blink == 1f) {
                p.color = 0xff0c1030.toInt(); c.drawCircle(px(side * .22f), py(-.27f), r * .08f, p)
                p.color = SILVER; c.drawCircle(px(side * .22f + .035f), py(-.31f), r * .028f, p)
            }
        }
        fill(LAMP, Path().apply { moveTo(px(-.06f), py(-.18f)); lineTo(px(.06f), py(-.18f)); lineTo(px(0f), py(-.03f)); close() })
    }

    private fun stag(c: Canvas, x: Float, y: Float, r: Float, s: Float) {
        fun px(v: Float) = x + v * r
        fun py(v: Float) = y + v * r
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = r * .055f; p.color = 0xffd7defc.toInt()
        for (side in floatArrayOf(-1f, 1f)) {
            c.drawPath(Path().apply {
                moveTo(px(side * .12f), py(-.20f))
                cubicTo(px(side * .20f), py(-.42f), px(side * .66f), py(-.34f), px(side * .52f), py(-.76f))
                moveTo(px(side * .30f), py(-.37f)); lineTo(px(side * .26f), py(-.70f))
                moveTo(px(side * .50f), py(-.44f)); lineTo(px(side * .74f), py(-.52f))
            }, p)
        }
        p.style = Paint.Style.FILL; p.strokeCap = Paint.Cap.BUTT
        for (side in floatArrayOf(-1f, 1f)) {
            p.color = 0xff4b5cab.toInt()
            c.drawPath(Path().apply {
                moveTo(px(side * .20f), py(-.10f)); cubicTo(px(side * .4f), py(-.26f), px(side * .56f), py(-.2f), px(side * .60f), py(-.10f))
                cubicTo(px(side * .48f), py(.04f), px(side * .3f), py(.04f), px(side * .20f), py(-.10f)); close()
            }, p)
            listOf(.52f to -.76f, .26f to -.70f, .74f to -.52f).forEachIndexed { i, tip ->
                val glow = .5f + .5f * sin(s * 2f + i * 1.9f + side)
                p.color = withAlpha(TEAL, .45f + .55f * glow)
                c.drawPath(Effects.polygon(px(side * tip.first), py(tip.second), r * (.06f + .04f * glow), r * .02f, 4, 0f), p)
            }
        }
        p.color = 0xff7d8fd8.toInt()
        c.drawPath(Path().apply {
            moveTo(px(-.24f), py(-.22f)); lineTo(px(.24f), py(-.22f))
            cubicTo(px(.30f), py(.10f), px(.20f), py(.34f), px(.15f), py(.60f))
            cubicTo(px(.10f), py(.76f), px(-.10f), py(.76f), px(-.15f), py(.60f))
            cubicTo(px(-.20f), py(.34f), px(-.30f), py(.10f), px(-.24f), py(-.22f)); close()
        }, p)
        p.color = 0xffa9b7f2.toInt()
        c.drawPath(Path().apply { moveTo(px(-.08f), py(-.22f)); lineTo(px(.08f), py(-.22f)); lineTo(px(.06f), py(.5f)); lineTo(px(-.06f), py(.5f)); close() }, p)
        p.color = 0xff161b48.toInt()
        c.drawOval(px(-.10f), py(.54f), px(.10f), py(.66f), p)
        for (side in floatArrayOf(-1f, 1f)) { p.color = TEAL; c.drawCircle(px(side * .17f), py(.04f), r * .045f, p) }
        p.color = LAMP
        c.drawPath(Effects.polygon(px(0f), py(-.08f), r * .1f, r * .03f, 4, 0f), p)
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
        val metal = if (lightSide) intArrayOf(0xffc9d2f4.toInt(), 0xffffffff.toInt(), 0xffb9c4ee.toInt(), 0xff7f8bc4.toInt())
            else intArrayOf(0xff343b72.toInt(), 0xff5a63a8.toInt(), 0xff1c2150.toInt(), 0xff0b0e28.toInt())
        val edge = if (lightSide) 0xff27306b.toInt() else TEAL
        val outline = maxOf(1.2f, r * .06f)
        fun x(v: Float) = cx + v * r
        fun y(v: Float) = cy + v * r
        val volume = LinearGradient(x(-.62f), cy, x(.62f), cy, metal, floatArrayOf(0f, .3f, .62f, 1f), Shader.TileMode.CLAMP)
        fun shape(path: Path) {
            p.style = Paint.Style.FILL; p.shader = volume; p.color = NIGHT; c.drawPath(path, p); p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = outline; p.color = edge; c.drawPath(path, p)
            p.style = Paint.Style.FILL
        }
        fun ball(bx: Float, by: Float, size: Float) {
            p.color = edge; c.drawCircle(x(bx), y(by), size * r + outline / 2f, p)
            p.color = NIGHT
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
                p.color = if (lightSide) edge else LAMP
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
                p.color = if (lightSide) VIOLET else LAMP; c.drawCircle(x(0f), y(-.30f), r * .08f, p)
            }
            'K' -> {
                column(.24f, -.06f, .50f)
                shape(Path().apply {
                    moveTo(x(-.32f), y(-.06f)); lineTo(x(-.54f), y(-.48f)); cubicTo(x(-.34f), y(-.70f), x(.34f), y(-.70f), x(.54f), y(-.48f))
                    lineTo(x(.32f), y(-.06f)); close()
                })
                shape(rounded(.40f, -.08f, .06f))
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
        val m = w * .018f
        val outer = RectF(r.left - m, r.top - m, r.right + m, r.bottom + m)
        p.color = 0x66000000
        c.drawRoundRect(outer.left, outer.top + m * .8f, outer.right, outer.bottom + m * .9f, m, m, p)
        p.shader = LinearGradient(outer.left, outer.top, outer.right, outer.bottom,
            intArrayOf(0xff6673bd.toInt(), 0xff2a3172.toInt(), 0xff141a45.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(outer, m * .5f, m * .5f, p)
        p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = w * .002f; p.color = TEAL
        c.drawRoundRect(outer, m * .5f, m * .5f, p)
        p.style = Paint.Style.FILL
        for (x in floatArrayOf(outer.left, outer.right)) for (y in floatArrayOf(outer.top, outer.bottom)) {
            p.color = NIGHT; c.drawPath(Effects.polygon(x, y, w * .024f, w * .015f, 4, 0f), p)
            p.color = TEAL; c.drawPath(Effects.polygon(x, y, w * .016f, w * .009f, 4, 0f), p)
        }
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
                for (i in 0..63) {
                    val light = (i / 8 + i % 8) % 2 == 0
                    square(canvas, i % 8 * size / 8f, i / 8 * size / 8f, size / 8f, if (light) colors.first else colors.second, light)
                }
            }
        }
        boardBitmap?.let { c.drawBitmap(it, x, y, bitmapPaint) }
    }

    /** Intro wipe: a moon-shaped opening grows until the board is fully visible. */
    fun iris(c: Canvas, w: Float, h: Float, x: Float, y: Float, radius: Float, alpha: Float) {
        p.color = withAlpha(NIGHT, alpha)
        c.drawPath(Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRect(0f, 0f, w, h, Path.Direction.CW)
            if (radius > 0f) addCircle(x, y, radius, Path.Direction.CW)
        }, p)
        if (radius > 0f) {
            p.style = Paint.Style.STROKE; p.strokeWidth = w * .012f; p.color = withAlpha(SILVER, .8f)
            c.drawCircle(x, y, radius, p)
            p.style = Paint.Style.FILL
        }
    }
}
