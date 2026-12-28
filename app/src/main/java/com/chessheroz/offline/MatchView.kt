package com.chessheroz.offline

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.View
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.math.min
import kotlin.math.sin

/**
 * One arena match on the screen: people, players' engines, LYRA as a yardstick, or a rival on another phone.
 * With a [session] the other side is remote and every move goes through it.
 */
@SuppressLint("ViewConstructor")
internal class MatchView(
    context: Context, private val white: Seat, private val black: Seat, private val js: JsEngines, private val sounds: Sounds,
    private val session: OnlineSession?, private val onResult: (ArenaGame) -> Unit, private val onLeave: () -> Unit, private val onAgain: () -> Unit
) : View(context) {
    companion object {
        const val TAG = "Arena"
        private const val VS_TIME = 2_200L
        private const val SLIDE = 240L
        private const val BANNER = 1_700L
        /** Longest thinking time of a player's engine, whatever its clock says. */
        private const val ENGINE_LIMIT = 30_000L
        private const val FAST = 8
    }

    private class Banner(val title: String, val note: String, val since: Long)

    val game = ArenaGame()
    private val art = GothicArt(resources)
    private val sprites = PieceSprites(resources)
    private val effects = Effects()
    private val frame = BitmapFactory.decodeResource(resources, R.drawable.banner_frame)
    private val hall = BitmapFactory.decodeResource(resources, R.drawable.bg_match, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 })
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val ruler = ChessEngine()

    private val opened = SystemClock.uptimeMillis()
    private var began = false
    private var closed = false
    private var hidden = false
    private var movedAt = 0L
    private var endedAt = 0L
    private var selected = -1
    private var targets = emptyList<Move>()
    private var banner: Banner? = null
    private var openingName = ""
    private var info = ""
    private var failure = ""
    private var fast = false
    private var turn = 0
    private var pressed = ""
    private val buttons = LinkedHashMap<String, RectF>()
    private val area = RectF()

    private val person = when { white.kind == Seat.Kind.PERSON -> true; black.kind == Seat.Kind.PERSON -> false; else -> null }
    private val online get() = session?.match
    /** The side at the bottom: the person, or this phone's side of an online match. */
    private val bottomWhite = person ?: (white.kind != Seat.Kind.REMOTE)
    private val watching = person == null && session == null
    private val speed get() = if (fast && watching) FAST else 1
    private fun seat(side: Boolean) = if (side) white else black
    private fun now() = SystemClock.uptimeMillis()

    init {
        contentDescription = "Chess board"
        session?.myClock = { game.clock.left(bottomWhite, now()) }
        main.postDelayed({ begin() }, VS_TIME)
        Log.i(TAG, "start ${white.title} - ${black.title}")
    }

    private fun begin() {
        if (closed || began) return
        began = true
        game.clock.run(true, now())
        next()
    }

    // ---------------------------------------------------------------- turns

    /** Lets the side to move think, if it is not a person. */
    private fun next() {
        invalidate()
        if (closed || hidden || !began || game.end != null) return
        val mine = ++turn
        val side = game.position.white
        val player = seat(side)
        val left = game.clock.left(side, now())
        when (player.kind) {
            Seat.Kind.PERSON, Seat.Kind.REMOTE -> { }
            Seat.Kind.RULER -> {
                val position = game.position.copyDeep()
                val limit = min(ChessEngine.timeLimitFor(player.level), left / 20) / speed
                val since = now()
                try {
                    worker.execute {
                        val move = ruler.chooseMove(position, player.level, limit.coerceAtLeast(20L))
                        main.postDelayed({ if (mine == turn && move != null) moved(ChessRules.uci(move)) }, (450L / speed - (now() - since)).coerceAtLeast(0L))
                    }
                } catch (_: RejectedExecutionException) { }
            }
            Seat.Kind.ENGINE -> {
                val engine = player.engine ?: return
                val since = now()
                val time = (PlayerEngines.moveTime(left) / speed).coerceAtLeast(20L)
                val question = PlayerEngines.question(game.position, game.moves, time, left, game.clock.left(!side, since))
                js.ask(if (side) "W" else "B", engine, question, min(left / speed + 200L, ENGINE_LIMIT), { depth, score -> if (mine == turn) { info = "Depth $depth   ${"%+.2f".format(score / 100f)}"; invalidate() } }) { answer ->
                    if (mine != turn || closed) return@ask
                    when (answer) {
                        is JsEngines.Answer.Failed -> failed(side, answer.reason)
                        is JsEngines.Answer.Played -> main.postDelayed({ if (mine == turn && !moved(answer.move)) failed(side, "Not a legal move: ${answer.move.take(12)}") }, (400L / speed - (now() - since)).coerceAtLeast(0L))
                    }
                }
            }
        }
    }

    private fun failed(side: Boolean, reason: String) {
        if (closed || game.end != null) return
        failure = "${seat(side).title}: $reason"
        Log.i(TAG, "failed $failure")
        if (session != null) { online?.resign(); session.sync() }
        game.finish(ArenaGame.End.FAILED, !side, now())
        ended()
    }

    /** Plays a move of either side and shows it. */
    private fun moved(name: String): Boolean {
        if (closed || game.end != null) return false
        val side = game.position.white
        val mine = seat(side).kind != Seat.Kind.REMOTE
        val time = now()
        if (game.clock.left(side, time) <= 0L && mine) { flag(side); return true }
        if (!game.play(name, time)) return false
        if (session != null) {
            if (mine) { online?.play(name); session.sync() }
            else { online?.let { game.clock.settle(side, it.peerClock); if (game.end == null) game.clock.run(!side, time) } }
        }
        Log.i(TAG, "move ${game.moves.size} $name")
        movedAt = time
        selected = -1; targets = emptyList(); info = ""
        announce(side, time)
        if (game.end != null) ended() else next()
        return true
    }

    private fun announce(side: Boolean, time: Long) {
        val move = game.last ?: return
        val piece = game.position.board[move.to].lowercaseChar()
        val castled = piece == 'k' && kotlin.math.abs(move.to - move.from) == 2
        val check = ChessRules.inCheck(game.position)
        val tactic = ChessTactics.name(move, game.position)
        val opening = Openings.find(game.moves)?.name.orEmpty()
        val title = when {
            game.end != null -> null
            move.promotion != ' ' -> "PROMOTION"
            castled -> "CASTLING"
            tactic != null -> tactic
            check -> "CHECK"
            opening.isNotEmpty() && opening != openingName -> opening
            else -> null
        }
        if (opening.isNotEmpty()) openingName = opening
        if (title != null && !fast) banner = Banner(title, seat(side).title, time)
        when {
            check -> sounds.play("check")
            move.promotion != ' ' -> sounds.play("promotion")
            castled -> sounds.play("castle")
            game.captured != ' ' -> sounds.play("capture")
            else -> sounds.play("move")
        }
        if (game.captured != ' ' && area.width() > 0) {
            val (x, y) = centre(move.to)
            effects.burst(x, y, area.width() / 8f, intArrayOf(GothicArt.GLOW, GothicArt.FLAME, GothicArt.IVORY), 16, Effects.Kind.SHARD)
        }
    }

    private fun flag(side: Boolean) {
        if (session != null && seat(side).kind != Seat.Kind.REMOTE) { online?.flag(); session.sync() }
        game.timeOver(side, now())
        ended()
    }

    private fun ended() {
        endedAt = now()
        turn++
        js.stopAll()
        ruler.cancel()
        banner = null
        val won = game.winner
        sounds.play(if (won == null) "draw" else if (watching || won == bottomWhite) "victory" else "defeat")
        Log.i(TAG, "end ${game.end} winner ${when (won) { true -> white.title; false -> black.title; null -> "none" }} after ${game.moves.size}")
        onResult(game)
        invalidate()
    }

    // ---------------------------------------------------------------- online

    /** What the other phone did; called on the main thread. */
    fun remote(event: OnlineMatch.Event) {
        if (game.end == null) when (event.kind) {
            OnlineMatch.Kind.MOVE -> { if (!began) begin(); moved(event.move) }
            OnlineMatch.Kind.RESIGNED -> { game.finish(ArenaGame.End.RESIGNED, bottomWhite, now()); ended() }
            OnlineMatch.Kind.FLAGGED -> { game.timeOver(!bottomWhite, now()); ended() }
            OnlineMatch.Kind.DRAWN -> { game.finish(ArenaGame.End.AGREED, null, now()); ended() }
            OnlineMatch.Kind.DRAW_OFFER -> if (person != null) banner = Banner("DRAW OFFERED", seat(!bottomWhite).title, now())
            else -> { }
        }
        invalidate()
    }

    private fun checkClock(time: Long) {
        if (game.end != null || !began || hidden && session == null) return
        val side = game.clock.fallen(time)
        // The other phone decides about its own clock; this one only ends its own.
        if (side != null && seat(side).kind != Seat.Kind.REMOTE) { flag(side); return }
        val rival = session ?: return
        if (rival.silence(SystemClock.elapsedRealtime()) > OnlineSession.GONE) { game.finish(ArenaGame.End.GONE, bottomWhite, time); ended() }
    }

    // ---------------------------------------------------------------- life

    fun pause() {
        if (session != null || hidden) return // an online match goes on
        hidden = true
        turn++
        game.clock.stop(now())
        js.stopAll(); ruler.cancel()
    }

    fun resume() {
        if (!hidden) return
        hidden = false
        if (began && game.end == null) { game.clock.run(game.position.white, now()); next() }
        invalidate()
    }

    fun close() {
        if (closed) return
        closed = true
        turn++
        main.removeCallbacksAndMessages(null)
        js.stopAll(); ruler.cancel(); worker.shutdownNow()
    }

    /** Back key: a running match of a person or an online match asks first. */
    fun askToLeave() {
        if (game.end != null || watching) { onLeave(); return }
        AlertDialog.Builder(context).setTitle("Resign this match?").setPositiveButton("Resign") { _, _ -> resign() }.setNegativeButton("Keep playing", null).show()
    }

    private fun resign() {
        if (game.end != null) return
        if (session != null) { online?.resign(); session.sync() }
        game.finish(ArenaGame.End.RESIGNED, !bottomWhite, now())
        ended()
    }

    private fun offerDraw() {
        val match = online ?: return
        val agreed = match.draw()
        session?.sync()
        if (agreed) { game.finish(ArenaGame.End.AGREED, null, now()); ended() } else { banner = Banner("DRAW OFFERED", seat(bottomWhite).title, now()); invalidate() }
    }

    // ---------------------------------------------------------------- touch

    private fun centre(square: Int): Pair<Float, Float> {
        val s = if (bottomWhite) square else 63 - square
        val size = area.width() / 8f
        return area.left + (s % 8 + .5f) * size to area.top + (s / 8 + .5f) * size
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val hit = buttons.entries.lastOrNull { it.value.contains(e.x, e.y) }?.key.orEmpty()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { pressed = hit; if (hit.isEmpty()) touch(e.x, e.y); invalidate() }
            MotionEvent.ACTION_CANCEL -> { pressed = ""; invalidate() }
            MotionEvent.ACTION_UP -> {
                val chosen = pressed; pressed = ""; invalidate()
                if (chosen.isNotEmpty() && chosen == hit) press(chosen)
            }
        }
        return true
    }

    private fun press(name: String) {
        sounds.play("click")
        when (name) {
            "RESIGN" -> askToLeave()
            "LEAVE" -> onLeave()
            "DRAW", "ACCEPT DRAW" -> offerDraw()
            "FAST", "NORMAL SPEED" -> { fast = !fast; game.clock.setSpeed(speed, now()) }
            "REMATCH", "PLAY AGAIN" -> onAgain()
        }
        invalidate()
    }

    private fun touch(x: Float, y: Float) {
        if (person == null || !began || game.end != null || game.position.white != person || !area.contains(x, y)) return
        val size = area.width() / 8f
        val shown = ((y - area.top) / size).toInt().coerceIn(0, 7) * 8 + ((x - area.left) / size).toInt().coerceIn(0, 7)
        val square = if (bottomWhite) shown else 63 - shown
        val ways = targets.filter { it.to == square }
        when {
            ways.size > 1 -> {
                val names = arrayOf("Queen", "Rook", "Bishop", "Knight")
                AlertDialog.Builder(context).setTitle("Promote to").setItems(names) { _, i ->
                    ways.firstOrNull { it.promotion.lowercaseChar() == "qrbn"[i] }?.let { moved(ChessRules.uci(it)) }
                }.show()
            }
            ways.size == 1 -> moved(ChessRules.uci(ways[0]))
            else -> {
                val piece = game.position.board[square]
                val own = piece != ' ' && piece.isUpperCase() == person
                selected = if (own && square != selected) square else -1
                targets = if (selected >= 0) ChessRules.legal(game.position).filter { it.from == selected } else emptyList()
            }
        }
    }

    // ---------------------------------------------------------------- drawing

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val time = now()
        checkClock(time)
        buttons.clear()
        c.drawColor(GothicArt.INK)
        val zoom = maxOf(w / hall.width, h / hall.height)
        paint.alpha = 255
        c.drawBitmap(hall, null, RectF(w / 2f - hall.width * zoom / 2f, 0f, w / 2f + hall.width * zoom / 2f, hall.height * zoom), paint)
        val unit = min(w, h * .56f)
        val side = min(w * .95f, h * .60f)
        val bar = unit * .15f
        val top = (h - side - bar * 2 - unit * .30f) * .45f + bar + unit * .03f
        area.set((w - side) / 2f, top, (w + side) / 2f, top + side)
        paint.style = Paint.Style.FILL
        paint.color = 0xff2a0d08.toInt()
        c.drawRoundRect(RectF(area.left - unit * .015f, area.top - unit * .015f, area.right + unit * .015f, area.bottom + unit * .015f), unit * .012f, unit * .012f, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = unit * .005f; paint.color = GothicArt.GOLD
        c.drawRoundRect(RectF(area.left - unit * .013f, area.top - unit * .013f, area.right + unit * .013f, area.bottom + unit * .013f), unit * .012f, unit * .012f, paint)
        paint.style = Paint.Style.FILL
        sprites.board(c, area)
        marks(c, time)
        pieces(c, time)
        effects.draw(c, time)
        playerBar(c, !bottomWhite, RectF(area.left, area.top - bar - unit * .03f, area.right, area.top - unit * .03f), time)
        playerBar(c, bottomWhite, RectF(area.left, area.bottom + unit * .03f, area.right, area.bottom + unit * .03f + bar), time)
        val low = area.bottom + unit * .03f + bar
        status(c, w, low + unit * .06f, unit)
        controls(c, w, min(low + unit * .09f, h - unit * .16f), unit, time)
        val shown = banner
        if (shown != null) if (time - shown.since > BANNER) banner = null else drawBanner(c, shown.title, shown.note, w, area.centerY(), side, (time - shown.since) / BANNER.toFloat())
        if (!began && time - opened < VS_TIME) versus(c, w, h, unit, (time - opened) / VS_TIME.toFloat())
        if (game.end != null) result(c, w, h, unit, time)
        music(time)
        val busy = !began || time - movedAt < SLIDE + 60 || banner != null || effects.active || game.end != null && time - endedAt < 5_000L
        if (busy) postInvalidateOnAnimation() else if (game.end == null && !hidden) postInvalidateDelayed(if (game.clock.left(game.position.white, time) < 10_000L) 50L else 200L)
    }

    private fun music(time: Long) {
        val board = game.position.board
        val mine = game.clock.left(bottomWhite, time)
        val low = !watching && game.end == null && mine < 30_000L
        sounds.music(MatchMusicDirector.phase(game.moves.size, openingName.isNotEmpty(), ChessRules.inCheck(game.position), board.count { it != ' ' && it.lowercaseChar() != 'k' }, low, game.end != null))
        sounds.clock(if (person != null && began && game.end == null && game.position.white == person) mine else null)
    }

    private fun square(c: Canvas, square: Int, color: Int, alpha: Float) {
        val (x, y) = centre(square); val r = area.width() / 16f
        paint.color = withAlpha(color, alpha)
        c.drawRect(x - r, y - r, x + r, y + r, paint)
    }

    /** Red squares are possible moves, blue ones the last move. */
    private fun marks(c: Canvas, time: Long) {
        game.last?.let { square(c, it.from, 0xff2f6fff.toInt(), .38f); square(c, it.to, 0xff2f6fff.toInt(), .55f) }
        if (selected >= 0) square(c, selected, GothicArt.GLOW, .55f)
        val glow = .50f + .12f * sin(time / 220f)
        targets.forEach { square(c, it.to, 0xffff1e1e.toInt(), glow) }
        if (targets.isNotEmpty()) postInvalidateDelayed(40L)
        if (ChessRules.inCheck(game.position)) square(c, game.position.board.indexOf(if (game.position.white) 'K' else 'k'), 0xffff2a1a.toInt(), .7f)
    }

    private fun pieces(c: Canvas, time: Long) {
        val size = area.width() / 8f
        val last = game.last
        val slide = if (last == null) 1f else easeOut((time - movedAt) / SLIDE.toFloat())
        // From the back row to the front one, so that tall pieces cover those behind them.
        for (row in 0..7) for (file in 0..7) {
            val shown = row * 8 + file
            val square = if (bottomWhite) shown else 63 - shown
            val piece = game.position.board[square]
            if (piece == ' ' || last != null && slide < 1f && square == last.to) continue
            val (x, y) = centre(square)
            sprites.piece(c, piece, x, y, size)
        }
        if (last != null && slide < 1f) {
            val (x0, y0) = centre(last.from); val (x1, y1) = centre(last.to)
            sprites.piece(c, game.position.board[last.to], x0 + (x1 - x0) * slide, y0 + (y1 - y0) * slide - size * .18f * sin(slide * 3.14f), size, 1.08f)
        }
    }

    private fun playerBar(c: Canvas, side: Boolean, r: RectF, time: Long) {
        val player = seat(side)
        val blue = side == bottomWhite
        val active = began && game.end == null && game.position.white == side
        val h = r.height()
        paint.shader = LinearGradient(r.left, r.top, r.right, r.top, if (blue) intArrayOf(0xff0e2f63.toInt(), 0xff081631.toInt()) else intArrayOf(0xff64120f.toInt(), 0xff2c0808.toInt()), null, Shader.TileMode.CLAMP)
        paint.alpha = 255
        c.drawRoundRect(r, h * .16f, h * .16f, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE; paint.strokeWidth = h * if (active) .045f else .02f
        paint.color = if (active) GothicArt.GLOW else 0xff7a5a30.toInt()
        c.drawRoundRect(r, h * .16f, h * .16f, paint)
        paint.style = Paint.Style.FILL
        paint.color = player.color
        c.drawCircle(r.left + h * .55f, r.centerY(), h * .36f, paint)
        sprites.piece(c, if (side) 'K' else 'k', r.left + h * .55f, r.centerY() - h * .02f, h * .70f)
        val x = r.left + h * 1.05f
        art.label(c, player.title, x, r.top + h * .46f, h * .34f, GothicArt.IVORY, r.width() - h * 3.3f, heading = true, left = true)
        val captured = game.lost(!side)
        art.label(c, "${player.rating}   \u2694 $captured", x, r.top + h * .82f, h * .25f, GothicArt.MUTED, r.width() - h * 3.3f, left = true)
        val left = game.clock.left(side, time)
        val box = RectF(r.right - h * 2.0f, r.top + h * .2f, r.right - h * .2f, r.bottom - h * .2f)
        paint.color = if (left < 30_000L) 0xff8c1010.toInt() else 0xff0a0706.toInt()
        c.drawRoundRect(box, h * .1f, h * .1f, paint)
        art.label(c, ChessClock.text(left), box.centerX(), box.centerY() + h * .14f, h * .40f, if (active) GothicArt.GLOW else GothicArt.IVORY, box.width() * .9f, bold = true)
    }

    private fun status(c: Canvas, w: Float, y: Float, unit: Float) {
        val quiet = session?.silence(SystemClock.elapsedRealtime()) ?: 0L
        val text = when {
            game.end != null || !began -> ""
            quiet > OnlineSession.AWAY -> "Rival is not answering: ${(OnlineSession.GONE - quiet).coerceAtLeast(0L) / 1000} s"
            online?.rivalOfferedDraw == true && person != null -> "Your rival offers a draw"
            info.isNotEmpty() -> "${seat(game.position.white).title}   $info"
            seat(game.position.white).kind == Seat.Kind.PERSON -> if (ChessRules.inCheck(game.position)) "You are in check" else "Your move"
            else -> "${seat(game.position.white).title} is thinking"
        }
        art.label(c, text, w / 2f, y, unit * .034f, GothicArt.IVORY, w * .92f)
    }

    private fun controls(c: Canvas, w: Float, y: Float, unit: Float, time: Long) {
        if (game.end != null || !began) return
        val names = ArrayList<String>()
        if (watching) { names.add(if (fast) "NORMAL SPEED" else "FAST"); names.add("LEAVE") } else {
            if (session != null && person != null) names.add(if (online?.rivalOfferedDraw == true) "ACCEPT DRAW" else "DRAW")
            names.add("RESIGN")
        }
        row(c, names, w, y, unit, time)
    }

    private fun row(c: Canvas, names: List<String>, w: Float, y: Float, unit: Float, time: Long) {
        val each = min(unit * .44f, w * .94f / names.size - unit * .02f)
        var x = w / 2f - (each * names.size + unit * .02f * (names.size - 1)) / 2f
        for (name in names) {
            val r = RectF(x, y, x + each, y + unit * .12f)
            buttons[name] = r
            art.button(c, r, name, unit, time, pressed = pressed == name, textSize = .034f, gems = false)
            x += each + unit * .02f
        }
    }

    private fun drawBanner(c: Canvas, title: String, note: String, w: Float, y: Float, size: Float, t: Float) {
        val show = easeOut(t / .16f) * (1f - ((t - .84f) / .16f).coerceIn(0f, 1f))
        val fw = min(size * .96f, w) * (.72f + .28f * easeOut(t / .16f)); val fh = fw * .56f
        paint.alpha = (show * 255).toInt()
        c.drawBitmap(frame, null, RectF(w / 2f - fw / 2f, y - fh * .625f, w / 2f + fw / 2f, y + fh * .375f), paint)
        paint.alpha = 255
        art.label(c, title, w / 2f, y + fw * .012f, fw * .085f, withAlpha(GothicArt.GLOW, show), fw * .76f, heading = true, metal = show > .95f)
        if (note.isNotEmpty()) art.label(c, note, w / 2f, y + fw * .078f, fw * .040f, withAlpha(GothicArt.IVORY, show), fw * .7f)
    }

    private fun shade(c: Canvas, w: Float, h: Float, alpha: Float) { paint.color = withAlpha(GothicArt.INK, alpha); c.drawRect(0f, 0f, w, h, paint) }

    /** Both players slide in from the sides before the first move. */
    private fun versus(c: Canvas, w: Float, h: Float, unit: Float, t: Float) {
        val out = ((t - .86f) / .14f).coerceIn(0f, 1f)
        shade(c, w, h, .88f * (1f - out))
        val slide = (1f - easeOut(t / .28f) + out) * w
        fun card(side: Boolean, y: Float, direction: Float) {
            val player = seat(side); val r = RectF(w * .08f + slide * direction, y, w * .92f + slide * direction, y + unit * .30f)
            paint.color = if (side == bottomWhite) 0xff0e2f63.toInt() else 0xff64120f.toInt()
            c.drawRoundRect(r, unit * .03f, unit * .03f, paint)
            sprites.piece(c, if (side) 'K' else 'k', r.left + unit * .15f, r.centerY(), unit * .24f)
            art.label(c, player.title, r.left + unit * .30f, r.centerY(), unit * .066f, GothicArt.IVORY, r.width() - unit * .34f, heading = true, left = true)
            art.label(c, "${player.rating}   ${if (side) "White" else "Black"}", r.left + unit * .30f, r.centerY() + unit * .07f, unit * .036f, GothicArt.MUTED, left = true)
        }
        card(!bottomWhite, h / 2f - unit * .42f, -1f)
        card(bottomWhite, h / 2f + unit * .12f, 1f)
        val pop = easeOut((t - .2f) / .2f) * (1f - out)
        if (pop > 0f) art.label(c, "VS", w / 2f, h / 2f + unit * .045f, unit * .13f * (1.6f - .6f * pop), withAlpha(GothicArt.GLOW, pop), heading = true, metal = pop > .95f)
    }

    private fun result(c: Canvas, w: Float, h: Float, unit: Float, time: Long) {
        val age = time - endedAt
        val won = game.winner
        if (game.end == ArenaGame.End.CHECKMATE && age < 1_500L) {
            // A red streak runs across the board.
            val t = age / 1_500f; val go = easeOut(t / .35f)
            paint.shader = LinearGradient(0f, 0f, w, 0f, intArrayOf(0x00c0151f, 0xf0c0151f.toInt(), 0xf0ff4a3d.toInt(), 0x00c0151f), null, Shader.TileMode.CLAMP)
            paint.alpha = 255
            val y = area.centerY()
            c.drawRect(-w * (1f - go), y - unit * .09f, w * go, y + unit * .09f, paint)
            paint.shader = null
            art.label(c, "CHECKMATE", w / 2f + w * (1f - go), y + unit * .04f, unit * .115f, GothicArt.IVORY, w * .92f, heading = true)
            return
        }
        val good = watching || won == bottomWhite
        if (won != null && good && age < 4_000L && !effects.active) {
            val x = w * (.2f + .6f * ((age / 300L) % 5) / 4f); val y = h * (.18f + .1f * ((age / 170L) % 3))
            effects.burst(x, y, unit * .09f, intArrayOf(GothicArt.GLOW, GothicArt.FLAME, 0xff5aa0ff.toInt(), GothicArt.IVORY), 60, Effects.Kind.STAR, speed = 6f, gravity = 3f)
        }
        shade(c, w, h, .66f * easeOut(age / 600f))
        val title = when { won == null -> "DRAW"; watching -> "${seat(won).title} WINS"; good -> "VICTORY"; else -> "DEFEAT" }
        drawBanner(c, title, game.end?.text.orEmpty(), w, h * .40f, unit * 1.02f, .3f)
        effects.draw(c, time)
        if (failure.isNotEmpty()) art.label(c, failure, w / 2f, h * .58f, unit * .034f, GothicArt.IVORY, w * .92f)
        else art.label(c, "${game.moves.size} half-moves", w / 2f, h * .58f, unit * .034f, GothicArt.MUTED)
        if (online?.peerWantsRematch == true) art.label(c, "Your rival wants a rematch", w / 2f, h * .615f, unit * .036f, GothicArt.GLOW)
        row(c, listOf(if (session != null) "REMATCH" else "PLAY AGAIN", "LEAVE"), w, h * .65f, unit, time)
    }
}
