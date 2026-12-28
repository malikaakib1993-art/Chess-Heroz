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
    private val session: OnlineSession?, private val onOpening: (String) -> Int,
    /** Called at the end; gives back the new records by id. */
    private val onResult: (ArenaGame) -> Map<String, Record>, private val onLeave: () -> Unit, private val onAgain: () -> Unit
) : View(context) {
    companion object {
        const val TAG = "Arena"
        const val HELPER = "SELENE"
        private const val VS_TIME = 2_600L
        private const val SLIDE = 240L
        private const val BANNER = 1_700L
        private const val OPENING_BANNER = 2_300L
        private const val OPENING_BANNER_FAST = 1_100L
        /** Longest thinking time of a player's engine, whatever its clock says. */
        private const val ENGINE_LIMIT = 30_000L
        private const val FAST = 8
        /** SELENE's entrance, before her first move. */
        private const val SUMMON = 2_600L
        private const val RIPPLE = 520L
        private const val BLUE = 0xff2f6fff.toInt()
        private const val RED = 0xffff1e1e.toInt()
    }

    private class Banner(val title: String, val note: String, val since: Long, val lasts: Long = BANNER, val opening: Boolean = false)

    val game = ArenaGame()
    private val art = GothicArt(resources)
    private val sprites = PieceSprites(resources)
    private val effects = Effects()
    private val show = MatchArt(resources, art, sprites)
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
    private var selectedAt = 0L
    private var targets = emptyList<Move>()
    private var banner: Banner? = null
    private var openingName = ""
    private var info = ""
    private var failure = ""
    private var fast = false
    private var turn = 0
    private val helper = Helper()
    private var calledAt = 0L
    private var releasedAt = 0L
    private var hitAt = -1
    private var records = emptyMap<String, Record>()
    private var told = false
    private var toldEnd = false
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
        worker.execute { Openings.prepare() }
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
            Seat.Kind.REMOTE -> { }
            Seat.Kind.PERSON -> if (helper.active) think(mine, Helper.LEVEL, minOf(Helper.TIME, left / 20, PlayerEngines.openingTime(game.moves.size)), (calledAt + SUMMON - now()).coerceAtLeast(500L))
            Seat.Kind.RULER -> think(mine, player.level, minOf(ChessEngine.timeLimitFor(player.level), left / 20, PlayerEngines.openingTime(game.moves.size)) / speed, 450L / speed)
            Seat.Kind.ENGINE -> {
                val engine = player.engine ?: return
                val since = now()
                val time = (PlayerEngines.moveTime(left, game.moves.size) / speed).coerceAtLeast(20L)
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

    /** The built-in engine looks for a move, for LYRA or for SELENE; it is shown after [atLeast] at the earliest. */
    private fun think(mine: Int, level: Int, limit: Long, atLeast: Long) {
        val position = game.position.copyDeep()
        val played = game.moves.size
        val since = now()
        try {
            worker.execute {
                // Known openings are played from the book at once.
                val move = (if (played < Openings.longest) Openings.continuation(position) else null) ?: ruler.chooseMove(position, level, limit.coerceAtLeast(20L))?.let { ChessRules.uci(it) }
                main.postDelayed({ if (mine == turn && move != null) moved(move) }, (atLeast - (now() - since)).coerceAtLeast(0L))
            }
        } catch (_: RejectedExecutionException) { }
    }

    private fun callHelper() {
        if (person == null || helper.active || !began || game.end != null || !helper.call()) return
        calledAt = now()
        selected = -1; targets = emptyList()
        Log.i(TAG, "help ${helper.left}")
        online?.helped = true; session?.sync()
        sounds.play("unlock")
        if (game.position.white == person) next()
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
        val helped = helper.active && seat(side).kind == Seat.Kind.PERSON
        announce(side, time)
        if (helped && helper.played()) { releasedAt = time; Log.i(TAG, "help over"); online?.helped = false }
        if (game.end != null) ended() else next()
        return true
    }

    private fun announce(side: Boolean, time: Long) {
        val move = game.last ?: return
        val piece = game.position.board[move.to].lowercaseChar()
        val castled = piece == 'k' && kotlin.math.abs(move.to - move.from) == 2
        val check = ChessRules.inCheck(game.position)
        val tactic = ChessTactics.name(move, game.position)
        val opening = if (game.moves.size <= Openings.longest + 4) Openings.at(game.position)?.name.orEmpty() else ""
        val reward = if (person != null && opening.isNotEmpty() && opening != openingName) onOpening(opening) else 0
        val title = when {
            game.end != null -> null
            move.promotion != ' ' -> "PROMOTION"
            opening.isNotEmpty() && opening != openingName -> opening
            castled -> "CASTLING"
            tactic != null -> tactic
            check -> "CHECK"
            else -> null
        }
        val named = opening.isNotEmpty() && title == opening
        if (opening.isNotEmpty()) { if (opening != openingName) Log.i(TAG, "opening $opening"); openingName = opening }
        // The name of an opening is not cut short by the check or tactic of the next move.
        val busy = banner?.let { it.opening && time - it.since < it.lasts } == true
        if (title != null && (named || !fast && !busy))
            banner = Banner(title, if (reward > 0 && named) "+$reward crowns" else "", time, if (!named) BANNER else if (fast) OPENING_BANNER_FAST else OPENING_BANNER, named)
        when {
            check -> sounds.play("check")
            move.promotion != ' ' -> sounds.play("promotion")
            castled -> sounds.play("castle")
            game.captured != ' ' -> sounds.play("capture")
            else -> sounds.play("move")
        }
        hitAt = if (game.captured != ' ') move.to else -1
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
        helper.dismiss()
        val won = game.winner
        sounds.play(if (won == null) "draw" else if (watching || won == bottomWhite) "victory" else "defeat")
        Log.i(TAG, "end ${game.end} winner ${when (won) { true -> white.title; false -> black.title; null -> "none" }} after ${game.moves.size}")
        records = onResult(game)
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
            OnlineMatch.Kind.HELPED -> { banner = Banner(HELPER, "plays for ${seat(!bottomWhite).title}", now()); sounds.play("banner") }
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
            HELPER -> callHelper()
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
                selectedAt = now()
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
        // Shared, testable geometry keeps the board, player bars and controls inside the viewport.
        val layout = ArenaLayout.calculate(w, h) ?: return
        val side = layout.side
        val left = layout.left
        val top = layout.top
        area.set(left, layout.boardTop, left + side, layout.boardBottom)
        val below = RectF(left, layout.boardBottom + layout.bar, left + side, layout.controlsBottom)
        show.hall(c, w, h)
        board(c, side, time)
        show.player(c, RectF(left, top, left + side, area.top), seat(!bottomWhite), game, !bottomWhite, time, blue = true, active = running(!bottomWhite))
        show.player(c, RectF(left, area.bottom, left + side, below.top), seat(bottomWhite), game, bottomWhite, time, blue = false, active = running(bottomWhite))
        controls(c, below, side, time)
        status(c, w, layout.statusBaseline, side)
        // The name of the opening stays in view above the rival, where there is room.
        if (openingName.isNotEmpty() && began && game.end == null && game.moves.size < 40 && top > side * .09f)
            art.label(c, show.name(openingName), w / 2f, top - side * .030f, side * .044f, GothicArt.GLOW, w * .92f, heading = true)
        val shown = banner
        if (shown != null) {
            if (time - shown.since > shown.lasts) banner = null else {
                // Keep the animated opening/tactic scroll inside the board, never over the lower player bar.
                c.save()
                c.clipRect(area)
                show.banner(c, shown.title, shown.note, w, area.centerY() - side * .06f, side, (time - shown.since) / shown.lasts.toFloat())
                c.restore()
            }
        }
        if (calledAt > 0L && time - calledAt < SUMMON) show.summon(c, w, h, (time - calledAt) / SUMMON.toFloat(), time)
        if (releasedAt > 0L && time - releasedAt in SLIDE..SLIDE + 600L) show.flash(c, w, h, .55f * (1f - (time - releasedAt - SLIDE) / 600f))
        if (!began && time - opened < VS_TIME) versus(c, w, h, side, time)
        if (game.end != null) result(c, w, h, side, time)
        music(time)
        if (began && !told || game.end != null && !toldEnd && buttons.isNotEmpty()) { toldEnd = game.end != null; tell() }
        val busy = !began || time - movedAt < RIPPLE + SLIDE + 60 || banner != null || effects.active || helper.active || selected >= 0 ||
            time - calledAt < SUMMON || time - releasedAt < 1_000L || game.end != null
        if (busy) postInvalidateOnAnimation() else if (!hidden) postInvalidateDelayed(if (game.clock.left(game.position.white, time) < 10_000L) 50L else 200L)
    }

    private fun running(side: Boolean) = began && game.end == null && game.position.white == side

    /** Places of the buttons for the emulator check. */
    private fun tell() {
        told = true
        val at = IntArray(2); getLocationOnScreen(at)
        Log.i(TAG, "board ${at[0] + area.left.toInt()} ${at[1] + area.top.toInt()} ${area.width().toInt()}")
        for ((name, r) in buttons) Log.i(TAG, "button $name ${at[0] + r.centerX().toInt()} ${at[1] + r.centerY().toInt()}")
    }

    private fun music(time: Long) {
        val board = game.position.board
        val mine = game.clock.left(bottomWhite, time)
        val low = !watching && game.end == null && mine < 30_000L
        sounds.music(MatchMusicDirector.phase(game.moves.size, openingName.isNotEmpty(), ChessRules.inCheck(game.position), board.count { it != ' ' && it.lowercaseChar() != 'k' }, low, game.end != null))
        sounds.clock(if (person != null && running(person)) mine else null)
    }

    private fun board(c: Canvas, side: Float, time: Long) {
        c.save()
        c.clipRect(area.left, area.top - side * .1f, area.right, area.bottom + side * .02f)
        sprites.board(c, area)
        val cell = side / 8f
        for (i in 0..7) {
            art.label(c, "${if (bottomWhite) 8 - i else i + 1}", area.left + cell * .09f, area.top + (i + .20f) * cell, cell * .17f, 0xffb0402a.toInt())
            art.label(c, "${'a' + if (bottomWhite) i else 7 - i}", area.left + (i + .91f) * cell, area.bottom - cell * .06f, cell * .17f, 0xffb0402a.toInt())
        }
        val spell = when {
            helper.active -> ((time - calledAt) / SUMMON.toFloat() * 2f - .6f).coerceIn(0f, 1f)
            releasedAt > 0L -> 1f - ((time - releasedAt - SLIDE) / 400f).coerceIn(0f, 1f)
            else -> 0f
        }
        if (spell > 0f) show.grid(c, area, spell)
        marks(c, time)
        val age = time - movedAt - SLIDE
        game.last?.let { if (age in 0..RIPPLE) { val (x, y) = centre(it.to); show.ripple(c, x, y, cell, age / RIPPLE.toFloat()) } }
        pieces(c, time)
        if (hitAt >= 0 && age in 0..RIPPLE) { val (x, y) = centre(hitAt); show.hexagons(c, x, y, cell, age / RIPPLE.toFloat(), cold = spell > 0f) }
        c.restore()
        if (spell > 0f) show.rain(c, area, spell, time)
        effects.draw(c, time)
        show.frame(c, area, spell, time)
    }

    private fun square(c: Canvas, square: Int, color: Int, alpha: Float) {
        val (x, y) = centre(square); val r = area.width() / 16f
        paint.style = Paint.Style.FILL
        paint.color = withAlpha(color, alpha)
        c.drawRect(x - r, y - r, x + r, y + r, paint)
    }

    /** Red squares are possible moves; the blue one is where the other side moved last. */
    private fun marks(c: Canvas, time: Long) {
        game.last?.let { square(c, it.to, BLUE, if (!game.position.white == bottomWhite && !watching) .30f else .55f) }
        val grow = easeOut((time - selectedAt) / 180f)
        targets.forEach { square(c, it.to, RED, (.56f + .10f * sin(time / 240f)) * grow) }
        if (ChessRules.inCheck(game.position)) square(c, game.position.board.indexOf(if (game.position.white) 'K' else 'k'), 0xffff2a1a.toInt(), .55f + .2f * sin(time / 200f))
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
            if (piece == ' ' || square == selected || last != null && slide < 1f && square == last.to) continue
            val (x, y) = centre(square)
            sprites.piece(c, piece, x, y, size)
        }
        if (last != null && slide < 1f) {
            val (x0, y0) = centre(last.from); val (x1, y1) = centre(last.to)
            // The taken piece stays until it is hit.
            if (game.captured != ' ') sprites.piece(c, game.captured, x1, y1, size, alpha = 1f - slide * slide)
            sprites.piece(c, game.position.board[last.to], x0 + (x1 - x0) * slide, y0 + (y1 - y0) * slide - size * .18f * sin(slide * 3.14f), size, 1f + .30f * sin(slide * 3.14f))
        }
        if (selected >= 0) {
            // The chosen piece is lifted towards the player.
            val (x, y) = centre(selected); val lift = easeOut((time - selectedAt) / 160f)
            sprites.piece(c, game.position.board[selected], x, y - size * .06f * lift, size, 1f + .42f * lift)
        }
    }

    private fun status(c: Canvas, w: Float, y: Float, unit: Float) {
        val quiet = session?.silence(SystemClock.elapsedRealtime()) ?: 0L
        val text = when {
            game.end != null || !began -> ""
            quiet > OnlineSession.AWAY -> "Rival is not answering: ${(OnlineSession.GONE - quiet).coerceAtLeast(0L) / 1000} s"
            online?.rivalOfferedDraw == true && person != null -> "Your rival offers a draw"
            helper.active -> if (game.position.white == person) "Selene plays for you" else "${seat(game.position.white).title} is thinking"
            online?.peerHelped == true -> "Selene plays for ${seat(!bottomWhite).title}"
            info.isNotEmpty() -> "${seat(game.position.white).title}   $info"
            seat(game.position.white).kind == Seat.Kind.PERSON -> if (ChessRules.inCheck(game.position)) "You are in check" else "Your move"
            else -> "${seat(game.position.white).title} is thinking"
        }
        if (text.isNotEmpty()) art.label(c, text, w / 2f, y, unit * .034f, GothicArt.IVORY, w * .92f)
    }

    private fun controls(c: Canvas, r: RectF, unit: Float, time: Long) {
        show.strip(c, r)
        if (game.end != null || !began) return
        val names = ArrayList<String>()
        if (watching) { names.add(if (fast) "NORMAL SPEED" else "FAST"); names.add("LEAVE") } else {
            if (session != null && person != null) names.add(if (online?.rivalOfferedDraw == true) "ACCEPT DRAW" else "DRAW")
            names.add("RESIGN")
        }
        val h = r.height() * .70f; val y = r.centerY() - h / 2f; val gap = unit * .02f
        var x = r.left + gap
        if (person != null) {
            val call = RectF(x, y, r.left + unit * .56f, y + h)
            buttons[HELPER] = call
            show.helper(c, call, HELPER, helper, pressed == HELPER, time)
            x = call.right + gap
        }
        val each = (r.right - x) / names.size - gap
        for (name in names) {
            val b = RectF(x, y, x + each, y + h)
            buttons[name] = b
            art.button(c, b, name, unit, time, pressed = pressed == name, textSize = .034f, gems = false)
            x += each + gap
        }
    }

    /** Both players, before the first move. */
    private fun versus(c: Canvas, w: Float, h: Float, unit: Float, time: Long) {
        val t = (time - opened) / VS_TIME.toFloat()
        val out = ((t - .88f) / .12f).coerceIn(0f, 1f)
        show.stage(c, w, h, unit, 1f - out, time, blue = 1f)
        val come = (1f - easeOut(t / .22f)) * unit * .3f
        for (up in listOf(true, false)) {
            val side = if (up) !bottomWhite else bottomWhite; val player = seat(side)
            show.card(c, w, h, unit, up, side, player, player.rating, "", listOf("Streak" to "${player.streak}", "Wins against this rival" to "${player.beaten}"), if (up) -come else come, 1f - out, time)
        }
        val pop = easeOut((t - .12f) / .16f) * (1f - out)
        if (pop > 0f) art.label(c, "VS", w / 2f, h / 2f + unit * .055f, unit * .16f * (1.8f - .8f * pop), withAlpha(0xffe8f2ff.toInt(), pop), heading = true)
    }

    private fun result(c: Canvas, w: Float, h: Float, unit: Float, time: Long) {
        val age = time - endedAt
        val mate = game.end == ArenaGame.End.CHECKMATE
        if (mate && age < 2_300L) {
            val (x, y) = centre(game.position.board.indexOf(if (game.position.white) 'K' else 'k'))
            show.checkmate(c, w, area, unit, x, y, age / 2_300f)
        }
        val since = age - if (mate) 1_900L else 500L
        if (since < 0L) return
        val won = game.winner
        val good = won != null && (watching || won == bottomWhite)
        val open = easeOut(since / 500f)
        show.stage(c, w, h, unit, open, time, blue = (1f - (since - 900f) / 500f).coerceIn(0f, 1f))
        for (up in listOf(true, false)) {
            val side = if (up) !bottomWhite else bottomWhite; val player = seat(side)
            val now = records[player.id]
            // The rating counts up to its new value.
            val change = (now?.rating ?: player.rating) - player.rating
            val value = player.rating + (change * ((since - 900f) / 700f).coerceIn(0f, 1f)).toInt()
            val rows = listOf("Win streak" to "${now?.streak ?: if (won == side) player.streak + 1 else 0}")
            show.card(c, w, h, unit, up, side, player, value, if (now != null) "%+d".format(change) else "", rows, 0f, open, time)
        }
        if (good && since in 700L..3_200L && !effects.active)
            effects.burst(w * (.25f + .5f * ((since / 260L) % 4) / 3f), h * .5f, unit * .10f, intArrayOf(GothicArt.GLOW, GothicArt.IVORY, 0xffffe9a8.toInt()), 46, Effects.Kind.STAR, speed = 6f, gravity = 2f)
        effects.draw(c, time)
        val title = when { won == null -> "DRAW"; watching -> "${seat(won).title} WINS"; good -> "YOU WIN"; else -> "YOU LOSE" }
        show.verdict(c, w, h, unit, title, easeOut((since - 900f) / 300f), good)
        art.label(c, failure.ifEmpty { "${game.end?.text}, ${game.moves.size} half-moves" }, w / 2f, h / 2f + unit * .66f, unit * .034f, withAlpha(GothicArt.IVORY, open), w * .92f)
        if (online?.peerWantsRematch == true) art.label(c, "Your rival wants a rematch", w / 2f, h / 2f + unit * .71f, unit * .036f, GothicArt.GLOW)
        if (since < 900L) return
        val each = unit * .43f; val y = h / 2f + unit * .74f
        listOf(if (session != null) "REMATCH" else "PLAY AGAIN", "LEAVE").forEachIndexed { i, name ->
            val r = RectF(w / 2f - each - unit * .01f + i * (each + unit * .02f), y, w / 2f - unit * .01f + i * (each + unit * .02f), y + unit * .13f)
            buttons[name] = r
            art.button(c, r, name, unit, time, active = i == 0, pressed = pressed == name, textSize = .038f, gems = false)
        }
    }
}
