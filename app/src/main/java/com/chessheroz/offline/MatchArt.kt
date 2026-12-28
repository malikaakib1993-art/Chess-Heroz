package com.chessheroz.offline

import android.content.res.Resources
import android.graphics.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/** Everything around the board of a match: player bars, SELENE and her spell, cards and the end of the game. */
internal class MatchArt(private val resources: Resources, private val art: GothicArt, private val sprites: PieceSprites) {
    private companion object {
        const val WHITE = 0xffffffff.toInt()
        const val GOLD_LINE = 0xffe8b53c.toInt()
        val COLD = intArrayOf(0xffd8fbff.toInt(), 0xff7fe9f5.toInt(), 0xff39b9d6.toInt())
        val WARM = intArrayOf(0xfffff3c4.toInt(), 0xffffc65a.toInt(), 0xffe88a1e.toInt())
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()
    private val avatars = Avatars(resources)
    private val path = Path()
    private fun picture(id: Int, half: Boolean = false) = BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { if (half) { inPreferredConfig = Bitmap.Config.RGB_565 } })
    private val hall by lazy { picture(R.drawable.bg_match, true) }
    private val scroll by lazy { picture(R.drawable.banner_frame) }
    private val oracle by lazy { picture(R.drawable.char_selene) }
    /** Her face for the button. */
    private val face by lazy {
        val size = 200
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { target ->
            val c = Canvas(target)
            c.clipPath(Path().apply { addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW) })
            c.drawColor(0xff101a3a.toInt())
            val w = oracle.width / 864f
            c.drawBitmap(oracle, Rect((282 * w).toInt(), (70 * w).toInt(), (562 * w).toInt(), (350 * w).toInt()), Rect(0, 0, size, size), p)
        }
    }

    /** A number from 0 to 1 that is always the same for [i]; it spreads the drops, petals and sparks. */
    private fun chance(i: Int, salt: Int): Float { val v = sin(i * 127.1f + salt * 311.7f) * 43758.547f; return v - floor(v) }

    private fun fill(color: Int, alpha: Float = 1f) { p.shader = null; p.style = Paint.Style.FILL; p.color = withAlpha(color, alpha) }
    private fun line(color: Int, width: Float, alpha: Float = 1f) { p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = width; p.color = withAlpha(color, alpha) }
    /** Android multiplies a gradient by the alpha of the paint, so that is reset first. */
    private fun blend(shader: Shader) { p.style = Paint.Style.FILL; p.alpha = 255; p.shader = shader }

    fun hall(c: Canvas, w: Float, h: Float) {
        c.drawColor(GothicArt.INK)
        val zoom = maxOf(w / hall.width, h / hall.height)
        fill(WHITE)
        box.set(w / 2f - hall.width * zoom / 2f, 0f, w / 2f + hall.width * zoom / 2f, hall.height * zoom)
        c.drawBitmap(hall, null, box, p)
    }

    // ---------------------------------------------------------------- players

    private fun face(c: Canvas, player: Seat, white: Boolean, x: Float, y: Float, r: Float, time: Long) {
        avatars.picture(player.photo, player.avatar)?.let { avatars.draw(c, it, x, y, r); return }
        if (player.portrait.isNotEmpty()) { art.guardian(c, player.portrait, x, y, r * .92f, time, false); return }
        fill(player.color); c.drawCircle(x, y, r, p)
        line(GOLD_LINE, r * .08f); c.drawCircle(x, y, r, p)
        sprites.piece(c, if (white) 'K' else 'k', x, y, r * 1.8f)
    }

    /** Name, rating, clock and taken pieces of one player; the rival is blue, the player red. */
    fun player(c: Canvas, r: RectF, player: Seat, game: ArenaGame, white: Boolean, time: Long, blue: Boolean, active: Boolean) {
        val h = r.height(); val w = r.width()
        // Player names, ratings and clock remain confined to their own animated bar.
        c.save()
        c.clipRect(r)
        val strong = if (blue) 0xff1257b8.toInt() else 0xffb0141c.toInt(); val dark = if (blue) 0xff071327.toInt() else 0xff270708.toInt()
        val bright = if (blue) 0xff6fc0ff.toInt() else 0xffff7a70.toInt()
        blend(LinearGradient(r.left, r.top, r.left, r.bottom, 0xff17130f.toInt(), 0xff060505.toInt(), Shader.TileMode.CLAMP))
        c.drawRect(r, p)
        // A slanted coloured field holds the clock.
        val from = r.right - w * .43f
        path.rewind(); path.moveTo(from, r.top); path.lineTo(r.right, r.top); path.lineTo(r.right, r.top + h * .47f); path.lineTo(from + h * .30f, r.top + h * .47f); path.close()
        blend(LinearGradient(from, 0f, r.right, 0f, dark, strong, Shader.TileMode.CLAMP)); c.drawPath(path, p)
        val edge = if (blue) r.top else r.bottom - h * .05f
        blend(LinearGradient(r.left, 0f, r.right, 0f, intArrayOf(dark, strong, dark), null, Shader.TileMode.CLAMP)); c.drawRect(r.left, edge, r.right, edge + h * .05f, p)
        face(c, player, white, r.left + h * .55f, r.centerY(), h * .38f, time)
        val x = r.left + h * 1.12f
        art.label(c, player.title, x, r.top + h * .43f, h * .27f, GothicArt.IVORY, from - x - h * .05f, left = true, bold = true)
        art.label(c, "R ${player.rating}", x, r.top + h * .80f, h * .30f, WHITE, from - x - h * .05f, left = true)
        val left = game.clock.left(white, time)
        art.label(c, ChessClock.text(left), r.right - w * .15f, r.top + h * .39f, h * .37f, if (left < 30_000L && (time / 300) % 2 == 0L) WHITE else if (active) 0xffffffff.toInt() else bright, bold = true)
        if (active) {
            val px = from + h * .52f + h * .10f * sin(time / 160f); val py = r.top + h * .25f
            fill(0xffffd93b.toInt()); path.rewind(); path.moveTo(px - h * .16f, py - h * .12f); path.lineTo(px + h * .16f, py); path.lineTo(px - h * .16f, py + h * .12f); path.lineTo(px - h * .06f, py); path.close(); c.drawPath(path, p)
        }
        // Pieces this player has taken, with their value at the end.
        val taken = game.taken(!white); val step = w * .43f * .165f
        var at = from + step * .55f; val y = r.top + h * .72f
        for ((kind, count) in taken) {
            sprites.piece(c, if (white) kind else kind.uppercaseChar(), at, y, h * .36f, alpha = if (count > 0) 1f else .35f)
            art.label(c, "$count", at + step * .38f, y + h * .17f, h * .18f, if (count > 0) bright else GothicArt.MUTED, bold = true)
            at += step
        }
        box.set(r.right - step * .98f, y - h * .17f, r.right - step * .14f, y + h * .19f); fill(strong); c.drawRoundRect(box, h * .04f, h * .04f, p)
        art.label(c, "${game.points(!white)}", box.centerX(), y + h * .10f, h * .25f, WHITE, box.width() * .9f, bold = true)
        c.restore()
    }

    fun strip(c: Canvas, r: RectF) {
        blend(LinearGradient(0f, r.top, 0f, r.bottom, 0xff4a0a0c.toInt(), 0xff140304.toInt(), Shader.TileMode.CLAMP)); c.drawRect(r, p)
        line(0xffb0141c.toInt(), r.height() * .025f); c.drawLine(r.left, r.top, r.right, r.top, p); c.drawLine(r.left, r.bottom, r.right, r.bottom, p)
    }

    /** SELENE's button: her face while she waits, the moves she still has while she plays. */
    fun helper(c: Canvas, r: RectF, name: String, helper: Helper, pressed: Boolean, time: Long) {
        val h = r.height(); val ready = helper.calls > 0 || helper.active
        c.save()
        if (pressed) c.scale(.96f, .96f, r.centerX(), r.centerY())
        if (ready) for (i in 3 downTo 1) {
            fill(0xff3f7bff.toInt(), .07f + .03f * sin(time / 300f)); box.set(r.left - h * .05f * i, r.top - h * .05f * i, r.right + h * .05f * i, r.bottom + h * .05f * i); c.drawRoundRect(box, h * .3f, h * .3f, p)
        }
        blend(LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(0xff3a5ea8.toInt(), 0xff14285c.toInt(), 0xff0a1230.toInt()), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)); c.drawRoundRect(r, h * .22f, h * .22f, p)
        line(0xffc9d8f2.toInt(), h * .035f, if (ready) 1f else .4f); c.drawRoundRect(r, h * .22f, h * .22f, p)
        art.label(c, name, r.left + r.width() * .36f, r.centerY() + h * .13f, h * .38f, withAlpha(0xffe9f1ff.toInt(), if (ready) 1f else .45f), r.width() * .60f, heading = true)
        val x = r.right - h * .55f; val y = r.centerY(); val size = h * .42f
        if (helper.active) {
            val pulse = 1f + .08f * sin(time / 130f)
            blend(RadialGradient(x, y, size * 1.4f * pulse, intArrayOf(WHITE, 0xffa9d4ff.toInt(), 0x00508cff), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)); c.drawCircle(x, y, size * 1.4f * pulse, p)
            art.label(c, "${helper.left}", x, y + h * .19f, h * .55f, 0xff16306e.toInt(), heading = true)
        } else {
            fill(WHITE, if (ready) 1f else .4f); box.set(x - size, y - size, x + size, y + size); c.drawBitmap(face, null, box, p)
            line(0xffc9d8f2.toInt(), h * .03f, if (ready) 1f else .4f); c.drawCircle(x, y, size, p)
            art.label(c, "${helper.calls}", r.right - h * .13f, r.bottom - h * .08f, h * .24f, WHITE, bold = true)
        }
        c.restore()
    }

    // ---------------------------------------------------------------- the spell

    fun flash(c: Canvas, w: Float, h: Float, alpha: Float) { fill(WHITE, alpha.coerceIn(0f, 1f)); c.drawRect(0f, 0f, w, h, p) }

    /** White light, SELENE in it, then silver petals while she fades; [t] runs from 0 to 1. */
    fun summon(c: Canvas, w: Float, h: Float, t: Float, time: Long) {
        val light = if (t < .14f) t / .14f else 1f - ((t - .34f) / .26f).coerceIn(0f, 1f)
        flash(c, w, h, light * .97f)
        val seen = easeOut((t - .12f) / .16f) * (1f - ((t - .66f) / .28f).coerceIn(0f, 1f))
        if (seen > 0f) {
            val fh = min(h * .86f, w * 1.62f) * (1f + .06f * t); val fw = fh * oracle.width / oracle.height
            val y = h * .47f - h * .02f * t
            blend(RadialGradient(w / 2f, y - fh * .1f, fw * .9f, withAlpha(0xffbcd4ff.toInt(), .55f * seen), 0x00bcd4ff, Shader.TileMode.CLAMP)); c.drawCircle(w / 2f, y - fh * .1f, fw * .9f, p)
            fill(WHITE, seen); box.set(w / 2f - fw / 2f, y - fh / 2f, w / 2f + fw / 2f, y + fh / 2f); c.drawBitmap(oracle, null, box, p)
        }
        val fly = ((t - .24f) / .76f).coerceIn(0f, 1f)
        if (fly > 0f) for (i in 0 until 34) {
            val size = w * (.030f + .050f * chance(i, 1)); val turn = chance(i, 2) * 2f * PI.toFloat()
            val x = w / 2f + cos(turn) * w * (.16f + .28f * chance(i, 7) + .55f * fly * (.4f + .6f * chance(i, 3))) + sin(time / 500f + i) * w * .02f
            val y = h * .45f + sin(turn) * h * (.10f + .20f * chance(i, 8) + .25f * fly * (.4f + .6f * chance(i, 4))) + h * .16f * fly * fly
            petal(c, x, y, size, chance(i, 5) * 360f + fly * 260f * (chance(i, 6) - .5f) * 2f, min(1f, fly * 6f) * (1f - fly) * .95f)
        }
    }

    private fun petal(c: Canvas, x: Float, y: Float, s: Float, angle: Float, alpha: Float) {
        c.save(); c.translate(x, y); c.rotate(angle)
        path.rewind(); path.moveTo(-s, 0f); path.quadTo(-s * .2f, -s * .52f, s, 0f); path.quadTo(-s * .1f, s * .30f, -s, 0f); path.close()
        fill(0xffeaf2ff.toInt(), alpha); c.drawPath(path, p)
        line(0xff8fb2ea.toInt(), s * .03f, alpha * .8f); c.drawLine(-s * .8f, 0f, s * .8f, 0f, p)
        c.restore()
    }

    /** The board turns dark and gold lines appear between the squares. */
    fun grid(c: Canvas, r: RectF, show: Float) {
        fill(0xff120204.toInt(), .62f * show); c.drawRect(r, p)
        line(GOLD_LINE, r.width() * .0035f, .75f * show)
        for (i in 1..7) {
            val at = r.width() * i / 8f * 1f
            c.drawLine(r.left + at, r.top, r.left + at, r.top + r.height() * show, p); c.drawLine(r.left, r.top + at, r.left + r.width() * show, r.top + at, p)
        }
    }

    /** Fine threads of light fall over the board. */
    fun rain(c: Canvas, r: RectF, show: Float, time: Long) {
        for (i in 0 until 54) {
            val long = r.height() * (.10f + .26f * chance(i, 11)); val speed = .25f + .75f * chance(i, 12)
            val way = (time / 1000f * speed + chance(i, 13)) % 1f
            val x = r.left + r.width() * chance(i, 14); val y = r.top - long + (r.height() + long) * way
            line(if (i % 5 == 0) 0xffffa6c8.toInt() else if (i % 3 == 0) 0xffffe9a8.toInt() else 0xffdfeaff.toInt(), r.width() * (.0015f + .0025f * chance(i, 15)), show * (.25f + .40f * chance(i, 16)))
            c.drawLine(x, maxOf(y, r.top), x, min(y + long, r.bottom), p)
        }
    }

    fun frame(c: Canvas, r: RectF, spell: Float, time: Long) {
        val m = r.width() * .006f
        line(0xff7a4a1c.toInt(), m); box.set(r.left + m / 2f, r.top + m / 2f, r.right - m / 2f, r.bottom - m / 2f); c.drawRect(box, p)
        if (spell > 0f) for (i in 3 downTo 1) { line(0xffffd23a.toInt(), m * i * 1.1f, spell * (.30f + .08f * sin(time / 200f)) / (i * .55f)); c.drawRect(box, p) }
    }

    // ---------------------------------------------------------------- moves

    fun ripple(c: Canvas, x: Float, y: Float, cell: Float, t: Float) {
        for (i in 0..1) { val at = (t - i * .22f).coerceIn(0f, 1f); if (at > 0f) { line(0xffcfe0ff.toInt(), cell * .035f, (1f - at) * .8f); c.drawCircle(x, y, cell * (.25f + .85f * at), p) } }
    }

    /** A taken piece breaks into glowing hexagons. */
    fun hexagons(c: Canvas, x: Float, y: Float, cell: Float, t: Float, cold: Boolean) {
        val colors = if (cold) COLD else WARM
        val fade = 1f - t
        blend(RadialGradient(x, y, cell * (.5f + .8f * t), withAlpha(colors[0], .9f * fade), withAlpha(colors[1], 0f), Shader.TileMode.CLAMP)); c.drawCircle(x, y, cell * (.5f + .8f * t), p)
        for (i in 0 until 13) {
            val turn = chance(i, 21) * 2f * PI.toFloat(); val far = cell * easeOut(t) * (.25f + 1.05f * chance(i, 22)) * (if (i == 0) 0f else 1f)
            val s = cell * (.14f + .24f * chance(i, 23)) * (1f - .45f * t)
            hexagon(x + cos(turn) * far, y + sin(turn) * far - cell * .25f * t, s, chance(i, 24) * 60f)
            fill(colors[i % 3], fade * .72f); c.drawPath(path, p)
            line(colors[0], cell * .015f, fade); c.drawPath(path, p)
        }
    }

    private fun hexagon(x: Float, y: Float, s: Float, degrees: Float) {
        path.rewind()
        for (i in 0..5) { val a = Math.toRadians((i * 60 + degrees).toDouble()).toFloat(); val px = x + cos(a) * s; val py = y + sin(a) * s; if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
        path.close()
    }

    /** "CARO-KANN DEFENCE" as "Caro-Kann Defence". */
    fun name(title: String): String = if (title != title.uppercase()) title else title.lowercase().replace(Regex("(^|[ -])[a-z]")) { it.value.uppercase() }

    /** Gold frame with the name of an opening, a tactic or a special move. */
    fun banner(c: Canvas, title: String, note: String, w: Float, y: Float, size: Float, t: Float) {
        val show = easeOut(t / .16f) * (1f - ((t - .84f) / .16f).coerceIn(0f, 1f))
        val fw = min(size * .94f, w) * (.72f + .28f * easeOut(t / .16f)); val fh = fw * .56f
        fill(WHITE, show); box.set(w / 2f - fw / 2f, y - fh * .625f, w / 2f + fw / 2f, y + fh * .375f); c.drawBitmap(scroll, null, box, p)
        art.label(c, name(title), w / 2f, y + fw * (if (note.isEmpty()) .028f else .012f), fw * .070f, withAlpha(WHITE, show), fw * .74f, bold = true)
        if (note.isNotEmpty()) art.label(c, note, w / 2f, y + fw * .076f, fw * .042f, withAlpha(GothicArt.GLOW, show), fw * .7f)
    }

    /** Fireworks over the beaten king and a red streak across the board; [t] runs from 0 to 1. */
    fun checkmate(c: Canvas, w: Float, area: RectF, unit: Float, x: Float, y: Float, t: Float) {
        val go = easeOut(t / .55f); val fade = 1f - ((t - .30f) / .45f).coerceIn(0f, 1f)
        if (fade > 0f) for (i in 0 until 90) {
            val turn = chance(i, 31) * 2f * PI.toFloat(); val far = unit * .34f * go * (.55f + .45f * chance(i, 32)); val tail = far * (.72f - .25f * chance(i, 33))
            val drop = unit * .10f * t * t
            line(WARM[i % 3], unit * (.003f + .003f * chance(i, 34)), fade); c.drawLine(x + cos(turn) * tail, y + sin(turn) * tail + drop * .7f, x + cos(turn) * far, y + sin(turn) * far + drop, p)
        }
        val run = easeOut((t - .10f) / .20f); val out = 1f - ((t - .85f) / .15f).coerceIn(0f, 1f)
        if (run <= 0f) return
        val cy = area.centerY() + unit * .02f; val half = unit * .075f
        for (layer in 0..2) {
            val hh = half * (1f - layer * .28f)
            blend(LinearGradient(0f, 0f, w, 0f, intArrayOf(0x00d0101a, withAlpha(0xffd0101a.toInt(), .75f * out), withAlpha(0xffff3b30.toInt(), .95f * out), withAlpha(0xffd0101a.toInt(), .75f * out), 0x00d0101a), null, Shader.TileMode.CLAMP))
            box.set(w / 2f - w * (.30f + .32f * run), cy - hh * run, w / 2f + w * (.30f + .32f * run), cy + hh * run); c.drawOval(box, p)
        }
        art.label(c, "CHECKMATE", w / 2f, cy + unit * .030f, unit * (.12f - .035f * run), withAlpha(WHITE, run * out), w * .9f, heading = true)
    }

    // ---------------------------------------------------------------- cards before and after the match

    /** Black stage with a band of light in the middle: blue while [blue] is 1. */
    fun stage(c: Canvas, w: Float, h: Float, unit: Float, show: Float, time: Long, blue: Float) {
        fill(0xff020203.toInt(), .97f * show); c.drawRect(0f, 0f, w, h, p)
        val a = show * blue; if (a <= 0f) return
        val y = h / 2f
        for (i in 0..6) {
            val x = w * ((i / 6f) + .05f * sin(time / 900f + i * 1.7f)); val r = unit * (.17f + .07f * sin(time / 700f + i * 2.3f))
            blend(RadialGradient(x, y + r * .18f * sin(time / 500f + i), r, withAlpha(if (i % 2 == 0) 0xff1c6dff.toInt() else 0xff0a3fae.toInt(), .60f * a), 0x000a3fae, Shader.TileMode.CLAMP)); c.drawCircle(x, y, r * 1.2f, p)
        }
        blend(LinearGradient(0f, y - unit * .09f, 0f, y + unit * .09f, intArrayOf(0x002a86ff, withAlpha(0xff2a86ff.toInt(), .55f * a), 0x002a86ff), null, Shader.TileMode.CLAMP)); c.drawRect(0f, y - unit * .09f, w, y + unit * .09f, p)
        for (i in 0 until 40) {
            val life = (time / 1000f * (.25f + .5f * chance(i, 41)) + chance(i, 42)) % 1f
            fill(if (i % 4 == 0) 0xffd9a8ff.toInt() else 0xffbfe0ff.toInt(), a * (1f - life)); c.drawCircle(w * chance(i, 43), y + (chance(i, 44) - .5f) * unit * (.25f + 1.0f * life), unit * (.002f + .005f * chance(i, 45)), p)
        }
    }

    /** One player above or below the middle: colour, portrait, rating and some [rows]. */
    fun card(c: Canvas, w: Float, h: Float, unit: Float, up: Boolean, white: Boolean, player: Seat, rating: Int, change: String, rows: List<Pair<String, String>>, shift: Float, show: Float, time: Long) {
        if (show <= 0f) return
        val cw = unit * .78f; val ch = unit * .42f; val gap = unit * .10f
        val r = RectF(w / 2f - cw / 2f, 0f, w / 2f + cw / 2f, 0f)
        r.top = (if (up) h / 2f - gap - ch else h / 2f + gap) + shift; r.bottom = r.top + ch
        val layer = if (show < 1f) c.saveLayerAlpha(RectF(0f, 0f, w, h), (show * 255).toInt()) else c.save()
        fill(0xff0a0708.toInt()); c.drawRect(r, p)
        blend(LinearGradient(r.left, 0f, r.right, 0f, intArrayOf(0x00b0141c, 0xffb0141c.toInt(), 0x00b0141c), null, Shader.TileMode.CLAMP)); c.drawRect(r.left, r.top, r.right, r.top + unit * .004f, p); c.drawRect(r.left, r.bottom - unit * .004f, r.right, r.bottom, p)
        // The colour is shown on a small plate at the outer edge.
        val py = if (up) r.top - unit * .035f else r.bottom + unit * .035f
        path.rewind(); path.moveTo(w / 2f - unit * .15f, py); path.lineTo(w / 2f - unit * .11f, py - unit * .032f); path.lineTo(w / 2f + unit * .11f, py - unit * .032f); path.lineTo(w / 2f + unit * .15f, py); path.lineTo(w / 2f + unit * .11f, py + unit * .032f); path.lineTo(w / 2f - unit * .11f, py + unit * .032f); path.close()
        fill(if (white) 0xffeee9e2.toInt() else 0xff1b1b20.toInt()); c.drawPath(path, p); line(0xff8f8f98.toInt(), unit * .004f); c.drawPath(path, p)
        art.label(c, if (white) "WHITE" else "BLACK", w / 2f, py + unit * .013f, unit * .036f, if (white) 0xff17110e.toInt() else WHITE, bold = true)
        face(c, player, white, r.left + unit * .14f, r.top + unit * .14f, unit * .095f, time)
        art.label(c, player.title, r.left + unit * .27f, r.top + unit * .09f, unit * .056f, GothicArt.IVORY, cw - unit * .30f, left = true, bold = true)
        art.label(c, "Rating", r.left + unit * .27f, r.top + unit * .19f, unit * .034f, 0xffff5a4a.toInt(), left = true)
        art.label(c, "$rating", r.right - unit * .11f, r.top + unit * .20f, unit * .088f, WHITE, bold = true)
        if (change.isNotEmpty()) art.label(c, change, r.left + unit * .44f, r.top + unit * .165f, unit * .042f, GothicArt.GLOW, bold = true)
        rows.forEachIndexed { i, (name, value) ->
            val y = r.top + unit * (.295f + i * .07f)
            art.label(c, name, r.left + unit * .05f, y, unit * .034f, 0xffff5a4a.toInt(), left = true)
            art.label(c, value, r.right - unit * .07f, y, unit * .042f, WHITE, bold = true)
            line(0xff5a2a24.toInt(), unit * .002f); c.drawLine(r.left + unit * .04f, y + unit * .018f, r.right - unit * .04f, y + unit * .018f, p)
        }
        c.restoreToCount(layer)
    }

    fun verdict(c: Canvas, w: Float, h: Float, unit: Float, title: String, show: Float, good: Boolean) {
        if (show <= 0f) return
        val half = unit * .072f * show; val y = h / 2f
        blend(LinearGradient(0f, 0f, w, 0f, if (good) intArrayOf(0xff4a0508.toInt(), 0xffc81a1a.toInt(), 0xff4a0508.toInt()) else intArrayOf(0xff0c0d14.toInt(), 0xff39405a.toInt(), 0xff0c0d14.toInt()), null, Shader.TileMode.CLAMP)); c.drawRect(0f, y - half, w, y + half, p)
        line(GOLD_LINE, unit * .005f, show); c.drawLine(0f, y - half, w, y - half, p); c.drawLine(0f, y + half, w, y + half, p)
        art.label(c, title, w / 2f, y + unit * .036f, unit * .105f, withAlpha(GothicArt.GLOW, show), w * .88f, heading = true, metal = show > .95f && good)
    }
}
