package com.chessheroz.offline

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import android.speech.tts.TextToSpeech
import android.media.AudioManager
import android.media.ToneGenerator
import java.util.Locale
import kotlin.math.min
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var chessView: ChessView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = NightArt.NIGHT
        window.navigationBarColor = NightArt.NIGHT
        AppContextHolder.context = this
        chessView = ChessView()
        // Android 15 draws apps edge to edge; keep the canvas clear of the system bars.
        val root = FrameLayout(this)
        root.setBackgroundColor(NightArt.NIGHT)
        root.addView(chessView)
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            } else {
                @Suppress("DEPRECATION")
                view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }
        setContentView(root)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!chessView.handleBack()) {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }
}


private class ChessView : View(AppContextHolder.context) {
    companion object { private const val TITLE = "OBSIDIAN GAMBIT" }
    private val art = NightArt()
    private val fx = Effects()
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val history = mutableListOf<Position>()
    private val preferences = context.getSharedPreferences("chess_heroz_preferences", android.content.Context.MODE_PRIVATE)
    private lateinit var speech: TextToSpeech
    private var speechReady = false
    private var announcedOpening = ""
    private val playedMoves = mutableListOf<String>()
    private var pos = ChessRules.initial()
    private var selected = -1
    private var targets = emptyList<Move>()
    private var message = "YOUR MOVE  •  WHITE"
    private var difficulty = 1 // 0 Easy, 1 Normal, 2 Hard
    private var gameFinished = false
    private var lastMove: Move? = null
    private var lastCapture = false
    private var screen = "HOME"
    private var homeRects = emptyMap<String, RectF>()
    private var boardTheme = 0
    private var voiceAnnouncements = true
    private var soundEffects = true
    private var toneGenerator: ToneGenerator? = null
    private var collectionTab = "BOARDS"
    private var selectedAvatar = NightArt.OWL
    private val boardPalettes = listOf(
        0xffe5cfaa.toInt() to 0xff654638.toInt(),
        0xffd7dce5.toInt() to 0xff53657a.toInt(),
        0xffd8c8a0.toInt() to 0xff42634e.toInt(),
        0xffb9c3ee.toInt() to 0xff4a559c.toInt()
    )
    private val boardNames = listOf("CLASSIC", "SLATE", "FOREST", "MOONLIGHT")
    private var boardRect = RectF()
    private var buttonRects = emptyMap<String, RectF>()
    private var resultRects = emptyMap<String, RectF>()
    private var animatedMove: Move? = null
    private var animatedPiece: Char = ' '
    private var moveProgress = 1f
    private var animatedRook: Move? = null
    private var capturedPiece = ' '
    private var capturedSquare = -1
    private var shakeStart = -10_000L
    private var shakePower = 0f
    private var selectedAt = 0L
    private var shownScreen = ""
    private var screenSince = 0L
    private var resultSince = 0L
    private var lastShower = 0L
    private var pressX = -1f
    private var pressY = -1f
    private val frameTick = Runnable { invalidate() }
    private var moveAnimator: ValueAnimator? = null
    private var impactProgress = 1f
    private var impactAnimator: ValueAnimator? = null
    private var impactMove: Move? = null
    private var impactKind = ""
    private var avatarIntroScale = 1f
    private var avatarIntroAnimator: ValueAnimator? = null
    private var gameIntroProgress = 1f
    private var gameIntroAnimator: ValueAnimator? = null
    private var resultProgress = 1f
    private var resultAnimator: ValueAnimator? = null
    private var aiTurnRunnable: Runnable? = null
    private val searchExecutor = Executors.newSingleThreadExecutor()
    private var activeSearch: ChessEngine? = null
    init {
        boardTheme = preferences.getInt("board_theme", boardPalettes.lastIndex).coerceIn(0, boardPalettes.lastIndex)
        difficulty = preferences.getInt("difficulty", 1).coerceIn(0, 2)
        voiceAnnouncements = preferences.getBoolean("voice_announcements", true)
        soundEffects = preferences.getBoolean("sound_effects", true)
        toneGenerator = try { ToneGenerator(AudioManager.STREAM_MUSIC, 55) } catch (_: Exception) { null }
        selectedAvatar = if (preferences.getString("selected_avatar", "") in listOf(NightArt.STAG, "NATALIA")) NightArt.STAG else NightArt.OWL
        history.add(pos.copyDeep())
        restoreSavedGame()
        speech = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                speech.language = Locale.US
                val offlineEnglish = speech.voices?.firstOrNull {
                    it.locale.language == "en" && !it.isNetworkConnectionRequired
                }
                if (offlineEnglish != null) {
                    speech.voice = offlineEnglish
                    speechReady = true
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(frameTick)
        cancelPendingAiTurn()
        searchExecutor.shutdownNow()
        moveAnimator?.cancel()
        impactAnimator?.cancel()
        avatarIntroAnimator?.cancel()
        gameIntroAnimator?.cancel()
        resultAnimator?.cancel()
        toneGenerator?.release()
        toneGenerator = null
        if (::speech.isInitialized) {
            speech.stop()
            speech.shutdown()
        }
        super.onDetachedFromWindow()
    }

    private fun startAvatarIntro() {
        avatarIntroAnimator?.cancel()
        avatarIntroScale = .72f
        avatarIntroAnimator = ValueAnimator.ofFloat(.72f, 1f).apply {
            duration = 520L
            addUpdateListener { avatarIntroScale = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    private fun startGameIntro() {
        gameIntroAnimator?.cancel()
        gameIntroProgress = 0f
        gameIntroAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1700L
            addUpdateListener { gameIntroProgress = it.animatedValue as Float; invalidate() }
            start()
        }
    }
    private fun startResultAnimation() {
        resultAnimator?.cancel()
        // Let the final move and its capture effect finish before the panel appears.
        resultSince = SystemClock.uptimeMillis() + 1000L
        lastShower = 0L
        resultProgress = 0f
        resultAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 900L
            startDelay = 1000L
            addUpdateListener { resultProgress = it.animatedValue as Float; invalidate() }
            start()
        }
    }
    private fun playMoveSound(capture: Boolean, check: Boolean = false) {
        if (!soundEffects) return
        val tone = when {
            check -> ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD
            capture -> ToneGenerator.TONE_PROP_ACK
            else -> ToneGenerator.TONE_PROP_BEEP
        }
        try { toneGenerator?.startTone(tone, if (capture || check) 150 else 65) } catch (_: Exception) { }
    }

    private fun savePreferences() {
        preferences.edit()
            .putInt("board_theme", boardTheme)
            .putInt("difficulty", difficulty)
            .putBoolean("voice_announcements", voiceAnnouncements)
            .putBoolean("sound_effects", soundEffects)
            .putString("selected_avatar", selectedAvatar)
            .apply()
    }

    private fun announceOpeningIfNew() {
        val name = openingName()
        if (name.isNotEmpty() && name != announcedOpening) {
            announcedOpening = name
            if (voiceAnnouncements && speechReady) speech.speak(name.lowercase().replaceFirstChar { it.uppercase() }, TextToSpeech.QUEUE_FLUSH, null, "opening-$name")
        }
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val now = SystemClock.uptimeMillis()
        if (screen != shownScreen) { shownScreen = screen; screenSince = now }
        if (screen == "BOARD") drawBoardScreen(c, w, h, now) else drawMenuScreen(c, w, h, now)
        val fade = (now - screenSince) / 260f
        if (fade < 1f) {
            bg.style = Paint.Style.FILL
            bg.color = withAlpha(NightArt.NIGHT, 1f - fade)
            c.drawRect(0f, 0f, w, h, bg)
        }
        // Keep drawing only while something moves, so a quiet board costs no battery.
        removeCallbacks(frameTick)
        val delay = when {
            fade < 1f || fx.active -> 16L
            screen != "BOARD" -> 33L
            gameFinished || isThinking() || inCheckNow() || now - selectedAt < 250L || now - shakeStart < 350L -> 33L
            else -> 0L
        }
        if (delay > 0L) postDelayed(frameTick, delay)
    }

    private fun isThinking() = activeSearch != null || aiTurnRunnable != null
    private fun inCheckNow() = message.startsWith("CHECK")
    private fun isPressed(r: RectF) = r.contains(pressX, pressY)

    private fun drawBoardScreen(c: Canvas, w: Float, h: Float, now: Long) {
        art.background(c, width, height, now, .55f, false)
        val size = min(w * .92f, h - w * .74f).coerceAtLeast(w * .5f)
        val offset = ((h - size - w * .74f) / 2f).coerceAtLeast(0f)

        // Opponent card
        val card = RectF(w * .04f, offset + w * .03f, w * .96f, offset + w * .20f)
        art.panel(c, card, w, solid = true)
        art.guardian(c, selectedAvatar, card.left + w * .10f, card.centerY(), w * .056f, now, isThinking())
        val textLeft = card.left + w * .20f
        val textWidth = card.right - textLeft - w * .13f
        art.label(c, selectedAvatar + "  •  " + listOf("EASY", "NORMAL", "HARD")[difficulty], textLeft, card.top + w * .058f, w * .040f, NightArt.SILVER, textWidth, heading = true, left = true)
        art.label(c, message, textLeft, card.top + w * .102f, w * .030f, if (inCheckNow()) NightArt.ROSE else NightArt.TEAL, textWidth, bold = true, left = true)
        val opening = openingName()
        if (opening.isNotEmpty()) art.label(c, opening, textLeft, card.top + w * .143f, w * .026f, NightArt.MUTED, textWidth, left = true)
        if (isThinking()) for (dot in 0..2) {
            val lift = kotlin.math.sin(now / 160.0 - dot * .9).toFloat()
            bg.color = withAlpha(NightArt.TEAL, .55f + .45f * lift)
            c.drawCircle(card.right - w * .095f + dot * w * .026f, card.centerY() - lift * w * .010f, w * .008f, bg)
        }

        val left = (w - size) / 2f
        val boardTop = card.bottom + w * .10f
        boardRect = RectF(left, boardTop, left + size, boardTop + size)
        val cell = size / 8f
        drawCaptured(c, true, left, card.bottom + w * .046f, w)
        drawCaptured(c, false, left, boardRect.bottom + w * .056f, w)

        c.save()
        val shake = 1f - (now - shakeStart) / 320f
        if (shake > 0f) c.translate(kotlin.math.sin(now / 14.0).toFloat() * shakePower * shake, kotlin.math.cos(now / 11.0).toFloat() * shakePower * shake)
        art.boardFrame(c, boardRect, w)
        fun squareX(i: Int) = left + (i % 8 + .5f) * cell
        fun squareY(i: Int) = boardTop + (i / 8 + .5f) * cell
        val moving = if (moveProgress < 1f) animatedMove else null
        val rook = if (moving != null) animatedRook else null
        art.board(c, left, boardTop, size, boardPalettes[boardTheme])
        for (i in 0..63) {
            val x = left + i % 8 * cell; val y = boardTop + i / 8 * cell
            if (lastMove?.from == i || lastMove?.to == i) { bg.color = withAlpha(NightArt.TEAL, .34f); c.drawRect(x, y, x + cell, y + cell, bg) }
            if (selected == i) { bg.color = withAlpha(NightArt.LAMP, .60f); c.drawRect(x, y, x + cell, y + cell, bg) }
        }
        for (i in 0..7) {
            // The left column starts on a light square, the bottom row on a dark one.
            fun shade(light: Boolean) = withAlpha(if (light) boardPalettes[boardTheme].second else boardPalettes[boardTheme].first, .95f)
            art.label(c, ('a' + i).toString(), left + (i + .90f) * cell, boardRect.bottom - cell * .06f, cell * .18f, shade(i % 2 == 1), bold = true)
            art.label(c, (8 - i).toString(), left + cell * .10f, boardTop + (i + .20f) * cell, cell * .18f, shade(i % 2 == 0), bold = true)
        }
        val king = if (inCheckNow()) pos.board.indexOf(if (pos.white) 'K' else 'k') else -1
        if (king >= 0) {
            val pulse = .5f + .5f * kotlin.math.sin(now / 170.0).toFloat()
            bg.shader = RadialGradient(squareX(king), squareY(king), cell * .72f,
                intArrayOf(withAlpha(NightArt.ROSE, .55f + .4f * pulse), withAlpha(NightArt.ROSE, 0f)), null, Shader.TileMode.CLAMP)
            c.drawCircle(squareX(king), squareY(king), cell * .72f, bg)
            bg.shader = null
        }
        for (i in 0..63) {
            val p = pos.board[i]
            if (p == ' ' || i == moving?.to || i == rook?.to) continue
            val lift = if (i == selected) easeOut((now - selectedAt) / 160f) * cell * .07f else 0f
            art.piece(c, squareX(i), squareY(i) - lift, cell * .42f, p)
        }
        // Move markers sit above the pieces so capture rings stay visible.
        val pop = easeOut((now - selectedAt) / 200f)
        for (i in targets.map { it.to }.distinct()) {
            if (pos.board[i] == ' ') {
                bg.color = withAlpha(NightArt.NIGHT, .45f); c.drawCircle(squareX(i), squareY(i), cell * .17f * pop, bg)
                bg.color = NightArt.TEAL; c.drawCircle(squareX(i), squareY(i), cell * .12f * pop, bg)
            } else {
                bg.style = Paint.Style.STROKE; bg.strokeWidth = cell * .06f; bg.color = NightArt.ROSE
                c.drawCircle(squareX(i), squareY(i), cell * .46f * pop, bg); bg.style = Paint.Style.FILL
            }
        }
        if (moving != null) {
            val t = easeOut(moveProgress)
            if (capturedPiece != ' ') art.piece(c, squareX(capturedSquare), squareY(capturedSquare), cell * .42f, capturedPiece)
            rook?.let { art.piece(c, squareX(it.from) + (squareX(it.to) - squareX(it.from)) * t, squareY(it.to), cell * .42f, pos.board[it.to]) }
            for (ghost in 3 downTo 0) {
                val g = (t - ghost * .10f).coerceAtLeast(0f)
                val hop = kotlin.math.sin(g * Math.PI).toFloat() * cell * .28f
                art.piece(c, squareX(moving.from) + (squareX(moving.to) - squareX(moving.from)) * g,
                    squareY(moving.from) + (squareY(moving.to) - squareY(moving.from)) * g - hop, cell * .42f, animatedPiece, if (ghost == 0) 1f else .26f - ghost * .06f)
            }
        }
        drawImpact(c, cell, ::squareX, ::squareY)
        val showResult = gameFinished && now >= resultSince
        if (!showResult) fx.draw(c, now)
        c.restore()

        // Controls: two rows of three
        val labels = listOf("UNDO", "HINT", "CLAIM", "NEW GAME", "LEVEL", "HOME")
        val gap = w * .022f
        val bw = (size - gap * 2) / 3f; val bh = w * .108f
        val rects = mutableMapOf<String, RectF>()
        labels.forEachIndexed { index, name ->
            val x = left + (index % 3) * (bw + gap); val y = boardRect.bottom + w * .10f + (index / 3) * (bh + gap)
            val r = RectF(x, y, x + bw, y + bh); rects[name] = r
            val shown = when (name) { "LEVEL" -> listOf("EASY", "NORMAL", "HARD")[difficulty]; "CLAIM" -> "CLAIM DRAW"; else -> name }
            art.button(c, r, shown, w, now, pressed = !gameFinished && isPressed(r), textSize = .031f, gems = false)
        }
        buttonRects = rects
        resultRects = emptyMap()
        if (showResult) drawResult(c, w, h, now)
        if (gameIntroProgress < 1f) drawGameIntro(c, w, h, now)
    }

    /** Pieces missing from the board; promotions are discounted so pawns are not counted twice. */
    private fun drawCaptured(c: Canvas, white: Boolean, left: Float, y: Float, w: Float) {
        val start = mapOf('q' to 1, 'r' to 2, 'b' to 2, 'n' to 2, 'p' to 8)
        val present = start.keys.associateWith { kind -> pos.board.count { it == if (white) kind.uppercaseChar() else kind } }
        val promoted = start.entries.sumOf { (kind, count) -> if (kind == 'p') 0 else (present.getValue(kind) - count).coerceAtLeast(0) }
        var x = left + w * .022f
        for ((kind, count) in start) {
            val missing = count - present.getValue(kind) - if (kind == 'p') promoted else 0
            repeat(missing.coerceAtLeast(0)) { art.piece(c, x, y, w * .024f, if (white) kind.uppercaseChar() else kind); x += w * .040f }
            if (missing > 0) x += w * .016f
        }
    }

    private fun drawImpact(c: Canvas, cell: Float, squareX: (Int) -> Float, squareY: (Int) -> Float) {
        val move = impactMove ?: return
        if (impactProgress >= 1f) return
        val x = squareX(move.to); val y = squareY(move.to)
        val fade = 1f - impactProgress
        val color = when (impactKind) { "CAPTURE" -> NightArt.ROSE; "PROMOTION" -> NightArt.LAMP; else -> NightArt.TEAL }
        if (impactKind == "PROMOTION") {
            val half = cell * .42f * fade
            bg.shader = LinearGradient(x, y - cell * 3f, x, y + cell * .4f, intArrayOf(withAlpha(color, 0f), withAlpha(color, .75f * fade)), null, Shader.TileMode.CLAMP)
            c.drawRect(x - half, y - cell * 3f, x + half, y + cell * .4f, bg)
            bg.shader = null
        }
        bg.style = Paint.Style.STROKE
        for (ring in 0..1) {
            bg.color = withAlpha(color, fade * (1f - ring * .4f))
            bg.strokeWidth = cell * .10f * fade + 1f
            c.drawCircle(x, y, cell * (.25f + easeOut(impactProgress) * (.75f - ring * .3f)), bg)
        }
        bg.style = Paint.Style.FILL
    }

    private fun drawResult(c: Canvas, w: Float, h: Float, now: Long) {
        val won = message.contains("YOU WIN")
        val draw = message.contains("DRAW")
        val accent = if (won) NightArt.LAMP else if (draw) NightArt.TEAL else NightArt.ROSE
        bg.color = withAlpha(NightArt.NIGHT, .82f * resultProgress)
        c.drawRect(0f, 0f, w, h, bg)
        val cy = h * .5f
        for (ray in 0 until 12) {
            val angle = Math.toRadians(ray * 30.0 + now / 60.0)
            fun px(a: Double, d: Float) = w / 2f + kotlin.math.cos(a).toFloat() * d
            fun py(a: Double, d: Float) = cy - w * .2f + kotlin.math.sin(a).toFloat() * d
            bg.color = withAlpha(accent, .10f * resultProgress)
            c.drawPath(Path().apply {
                moveTo(w / 2f, cy - w * .2f); lineTo(px(angle - .09, w * 2.4f), py(angle - .09, w * 2.4f)); lineTo(px(angle + .09, w * 2.4f), py(angle + .09, w * 2.4f)); close()
            }, bg)
        }
        if (now - resultSince < 7000L && now - lastShower > 120L) {
            lastShower = now
            if (won) fx.curtain(0f, w, h, w * .1f, -9f, intArrayOf(NightArt.LAMP, NightArt.SILVER, NightArt.TEAL), 4, Effects.Kind.STAR, 2.6f)
            else fx.curtain(0f, w, 0f, w * .1f, 5f, intArrayOf(0xff6673bd.toInt(), 0xff3a427f.toInt()), 2, Effects.Kind.GLOW, 3.4f)
        }
        fx.draw(c, now)
        val panel = RectF(w * .08f, cy - w * .34f, w * .92f, cy + w * .42f)
        c.save()
        val scale = .8f + .2f * easeOut(resultProgress)
        c.scale(scale, scale, w / 2f, cy)
        art.panel(c, panel, w, solid = true)
        art.guardian(c, selectedAvatar, w / 2f, panel.top, w * .13f, now)
        val title = if (won) "VICTORY" else if (draw) "DRAW" else "DEFEAT"
        val spacing = w * .012f
        val widths = title.map { art.width(it.toString(), w * .105f) }
        var letterX = w / 2f - (widths.sum() + spacing * (title.length - 1)) / 2f
        title.forEachIndexed { index, letter ->
            val t = easeOut((now - resultSince - 250L - index * 70L) / 320f)
            if (t > 0f) art.label(c, letter.toString(), letterX + widths[index] / 2f, panel.top + w * .30f - (1f - t) * w * .08f, w * .105f, withAlpha(accent, t), heading = true)
            letterX += widths[index] + spacing
        }
        art.label(c, message, w / 2f, panel.top + w * .385f, w * .034f, NightArt.SILVER, panel.width() * .86f)
        art.label(c, "${(playedMoves.size + 1) / 2} MOVES PLAYED", w / 2f, panel.top + w * .445f, w * .028f, NightArt.MUTED)
        val buttons = mutableMapOf<String, RectF>()
        listOf("REMATCH", "HOME").forEachIndexed { index, name ->
            val x = panel.left + panel.width() * (if (index == 0) .07f else .52f)
            val r = RectF(x, panel.bottom - w * .19f, x + panel.width() * .41f, panel.bottom - w * .06f)
            buttons[name] = r
            art.button(c, r, name, w, now, active = index == 0, pressed = isPressed(r), textSize = .036f, gems = false)
        }
        resultRects = buttons
        c.restore()
    }

    private fun drawGameIntro(c: Canvas, w: Float, h: Float, now: Long) {
        val open = ((gameIntroProgress - .58f) / .42f).coerceIn(0f, 1f)
        val x = w / 2f; val y = h * .42f
        art.iris(c, w, h, x, y, open * open * h * .85f, 1f)
        val enter = easeOut(gameIntroProgress / .3f)
        val leave = 1f - (open * 2.5f).coerceAtMost(1f)
        if (leave <= 0f) return
        val layer = c.saveLayerAlpha(0f, 0f, w, h, (255 * enter * leave).toInt())
        val r = w * .23f * (.6f + .4f * enter + open * .5f)
        art.guardian(c, selectedAvatar, x, y, r, now)
        art.label(c, selectedAvatar, x + (1f - enter) * w * .4f, h * .62f, w * .10f, NightArt.SILVER, heading = true)
        art.label(c, "CHALLENGES YOU", x - (1f - enter) * w * .4f, h * .655f, w * .034f, NightArt.TEAL, bold = true)
        c.restoreToCount(layer)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN) { pressX = e.x; pressY = e.y; invalidate(); return true }
        if (e.action == MotionEvent.ACTION_CANCEL) { pressX = -1f; pressY = -1f; invalidate(); return true }
        if (e.action != MotionEvent.ACTION_UP) return true
        pressX = -1f; pressY = -1f
        invalidate()
        if (screen != "BOARD") {
            homeRects.forEach { (name, rect) ->
                if (rect.contains(e.x, e.y)) {
                    when (name) {
                        "PLAY NOW" -> { resetGame(); screen = "BOARD"; startGameIntro() }
                        "CONTINUE" -> { screen = "BOARD"; scheduleAiTurn() }
                        "PRACTICE" -> screen = "PRACTICE"
                        "PRACTICE_LEVEL_0" -> { difficulty = 0; savePreferences() }
                        "PRACTICE_LEVEL_1" -> { difficulty = 1; savePreferences() }
                        "PRACTICE_LEVEL_2" -> { difficulty = 2; savePreferences() }
                        "START_PRACTICE" -> { resetGame(); screen = "BOARD"; startGameIntro() }
                        "COLLECTION" -> screen = "COLLECTION"
                        "SETTINGS" -> screen = "SETTINGS"
                        "BACK" -> { screen = "HOME"; startAvatarIntro() }
                        "TAB_BOARDS" -> collectionTab = "BOARDS"
                        "TAB_AVATARS" -> collectionTab = "AVATARS"
                        "AVATAR_LYRA" -> { selectedAvatar = NightArt.OWL; savePreferences(); startAvatarIntro() }
                        "AVATAR_ORION" -> { selectedAvatar = NightArt.STAG; savePreferences(); startAvatarIntro() }
                        "BOARD THEME" -> { boardTheme = (boardTheme + 1) % boardPalettes.size; savePreferences() }
                        "DIFFICULTY" -> { difficulty = (difficulty + 1) % 3; savePreferences() }
                        "VOICE" -> { voiceAnnouncements = !voiceAnnouncements; savePreferences() }
                        "SOUND" -> { soundEffects = !soundEffects; savePreferences(); playMoveSound(false) }
                    }
                    invalidate()
                    return true
                }
            }
            return true
        }
        // The result panel covers the board buttons, so it must receive touches first.
        if (gameFinished) {
            resultRects.forEach { (name, rect) ->
                if (rect.contains(e.x, e.y)) {
                    when (name) {
                        "REMATCH" -> {
                            resetGame(); startGameIntro()
                        }
                        "HOME" -> goHome()
                    }
                    invalidate()
                    return true
                }
            }
            return true
        }
        buttonRects.forEach { (name,r) -> if(r.contains(e.x,e.y)) { when(name) {
            "UNDO" -> {
                cancelPendingAiTurn()
                if (history.size > 1) {
                    stopMoveEffects()
                    val removed = ChessMoveRules.undoRemovalCount(history.map { it.white })
                    repeat(removed) { history.removeAt(history.lastIndex) }
                    repeat(removed) { if (playedMoves.isNotEmpty()) playedMoves.removeAt(playedMoves.lastIndex) }
                    pos = history.last().copyDeep()
                    gameFinished = false
                    lastMove = null
                    lastCapture = false
                    announcedOpening = openingName()
                    message = "YOUR MOVE  •  WHITE"
                    selected = -1
                    targets = emptyList()
                    saveGame()
                }
            }
            "NEW GAME" -> { resetGame(); startGameIntro() }
            "HINT" -> {
                if (pos.white && !gameFinished) {
                    cancelPendingAiTurn()
                    selected = -1
                    targets = emptyList()
                    message = "$selectedAvatar IS THINKING…"
                    requestMove { best ->
                        selected = best.from
                        selectedAt = SystemClock.uptimeMillis()
                        targets = listOf(best)
                        message = "$selectedAvatar'S ADVICE • TRY THE GOLDEN MOVE"
                    }
                }
            }
            "LEVEL" -> { difficulty = (difficulty + 1) % 3; savePreferences(); message = "$selectedAvatar • " + listOf("EASY","NORMAL","HARD")[difficulty] }
            "CLAIM" -> {
                val occurrences = history.count { ChessRules.positionKey(it) == ChessRules.positionKey(pos) }
                val threefold = ChessDrawRules.isThreefoldClaimable(occurrences)
                val fiftyMove = ChessDrawRules.isFiftyMoveClaimable(pos.half)
                if (threefold || fiftyMove) {
                    cancelPendingAiTurn()
                    gameFinished = true
                    saveGame()
                    message = if (threefold) "DRAW CLAIMED • THREEFOLD REPETITION" else "DRAW CLAIMED • 50-MOVE RULE"
                    startResultAnimation()
                } else {
                    message = "DRAW NOT AVAILABLE • NEED 3 REPETITIONS OR 50 MOVES"
                }
            }
            "HOME" -> goHome()
        }; invalidate(); return true } }
        if(!boardRect.contains(e.x,e.y) || !pos.white) return true
        val f=((e.x-boardRect.left)/(boardRect.width()/8)).toInt().coerceIn(0,7)
        val r=((e.y-boardRect.top)/(boardRect.height()/8)).toInt().coerceIn(0,7)
        val sq=r*8+f; val p=pos.board[sq]
        if(selected<0) { if(p!=' '&&p.isUpperCase()){selected=sq;selectedAt=SystemClock.uptimeMillis();targets=ChessRules.legal(pos).filter{it.from==sq}} }
        else {
            val m=targets.firstOrNull{it.to==sq}
            if(m!=null) {
                if (m.promotion != ' ') {
                    val choices = charArrayOf('Q', 'R', 'B', 'N')
                    AlertDialog.Builder(context)
                        .setTitle("Choose promotion")
                        .setItems(arrayOf("Queen", "Rook", "Bishop", "Knight")) { _, which ->
                            completePlayerMove(m.copy(promotion = choices[which]))
                        }
                        .setOnCancelListener { invalidate() }
                        .show()
                } else {
                    completePlayerMove(m)
                }
            } else if(p!=' '&&p.isUpperCase()){selected=sq;selectedAt=SystemClock.uptimeMillis();targets=ChessRules.legal(pos).filter{it.from==sq}} else {selected=-1;targets= emptyList()}
        }
        invalidate(); return true
    }

    private fun drawMenuScreen(c: Canvas, w: Float, h: Float, now: Long) {
        val home = screen == "HOME"
        art.background(c, width, height, now, if (home) 0f else .64f, true)
        val rects = mutableMapOf<String, RectF>()
        val age = now - screenSince
        // Items slide in one after another; touch areas use the final position.
        fun item(name: String, label: String, r: RectF, order: Int, active: Boolean = false, size: Float = .042f) {
            rects[name] = r
            val t = easeOut((age - order * 55L) / 340f)
            c.save()
            c.translate((1f - t) * w * (if (order % 2 == 0) -.5f else .5f), 0f)
            art.button(c, r, label, w, now, active, isPressed(r), size)
            c.restore()
        }
        fun heading(value: String, note: String) {
            art.label(c, value, w / 2f, h * .12f, w * .095f, NightArt.SILVER, w * .9f, heading = true)
            art.label(c, note, w / 2f, h * .155f, w * .033f, NightArt.TEAL, w * .9f)
        }
        val back = RectF(w * .22f, h * .86f, w * .78f, h * .93f)
        when (screen) {
            "HOME" -> {
                art.label(c, TITLE, w / 2f, h * .085f, w * .098f, NightArt.SILVER, w * .92f, heading = true)
                art.label(c, "CHESS UNDER THE MOON", w / 2f, h * .115f, w * .032f, NightArt.TEAL, bold = true)
                val hover = kotlin.math.sin(now / 900.0).toFloat() * h * .004f
                art.guardian(c, selectedAvatar, w / 2f, h * .275f + hover, w * .185f * avatarIntroScale, now)
                art.label(c, selectedAvatar, w / 2f, h * .425f, w * .064f, NightArt.SILVER, heading = true)
                val resumable = canContinue()
                val names = (if (resumable) listOf("CONTINUE") else emptyList()) + listOf("PLAY NOW", "PRACTICE", "COLLECTION", "SETTINGS")
                val bh = h * (if (resumable) .068f else .078f); val gap = h * (if (resumable) .018f else .024f)
                names.forEachIndexed { index, name ->
                    val top = h * .475f + index * (bh + gap)
                    item(name, name, RectF(w * .11f, top, w * .89f, top + bh), index, index == 0, .045f)
                }
                art.label(c, "OFFLINE PLAY  •  NO ACCOUNT REQUIRED", w / 2f, h * .945f, w * .027f, NightArt.MUTED)
            }
            "PRACTICE" -> {
                heading("PRACTICE", "CHOOSE YOUR CHALLENGE")
                art.guardian(c, selectedAvatar, w / 2f, h * .28f, w * .15f, now)
                listOf("EASY", "NORMAL", "HARD").forEachIndexed { index, level ->
                    val top = h * .42f + index * h * .095f
                    item("PRACTICE_LEVEL_$index", level + if (difficulty == index) "  •  SELECTED" else "", RectF(w * .11f, top, w * .89f, top + h * .072f), index, difficulty == index)
                }
                item("START_PRACTICE", "START PRACTICE", RectF(w * .11f, h * .735f, w * .89f, h * .815f), 3, true, .045f)
                item("BACK", "BACK TO HOME", back, 4, size = .034f)
            }
            "COLLECTION" -> {
                heading("COLLECTION", "BOARDS AND GUARDIANS")
                listOf("BOARDS" to "BOARDS", "AVATARS" to "GUARDIANS").forEachIndexed { index, (tab, title) ->
                    val x = w * (if (index == 0) .08f else .51f)
                    item("TAB_$tab", title, RectF(x, h * .19f, x + w * .41f, h * .25f), index, collectionTab == tab, .034f)
                }
                if (collectionTab == "BOARDS") {
                    val size = w * .56f; val x = (w - size) / 2f; val y = h * .31f; val cell = size / 4f
                    art.boardFrame(c, RectF(x, y, x + size, y + size), w)
                    for (i in 0..15) {
                        val light = (i / 4 + i % 4) % 2 == 0
                        art.square(c, x + i % 4 * cell, y + i / 4 * cell, cell, if (light) boardPalettes[boardTheme].first else boardPalettes[boardTheme].second, light)
                    }
                    "qkbnQKBN".forEachIndexed { i, p -> art.piece(c, x + (i % 4 + .5f) * cell, y + ((if (i < 4) 0 else 3) + .5f) * cell, cell * .42f, p) }
                    item("BOARD THEME", boardNames[boardTheme] + "  •  CHANGE", RectF(w * .11f, h * .64f, w * .89f, h * .715f), 2, true)
                    art.label(c, "${boardTheme + 1} OF ${boardPalettes.size}", w / 2f, h * .755f, w * .03f, NightArt.MUTED)
                } else listOf(NightArt.OWL to "The Moon Owl", NightArt.STAG to "The Star Stag").forEachIndexed { index, (name, note) ->
                    val x = w * (if (index == 0) .07f else .52f)
                    val r = RectF(x, h * .32f, x + w * .41f, h * .64f)
                    rects["AVATAR_$name"] = r
                    art.panel(c, r, w, selectedAvatar == name)
                    art.guardian(c, name, r.centerX(), h * .435f, w * .135f, now, selectedAvatar == name)
                    art.label(c, name, r.centerX(), h * .555f, w * .052f, NightArt.SILVER, heading = true)
                    art.label(c, note, r.centerX(), h * .585f, w * .030f, NightArt.MUTED, r.width() * .9f)
                    art.label(c, if (selectedAvatar == name) "SELECTED" else "SELECT", r.centerX(), h * .62f, w * .028f, NightArt.TEAL, bold = true)
                }
                item("BACK", "BACK TO HOME", back, 3, size = .034f)
            }
            else -> {
                heading("SETTINGS", "CHANGES ARE SAVED AUTOMATICALLY")
                listOf(
                    "DIFFICULTY" to "LEVEL  •  ${listOf("EASY", "NORMAL", "HARD")[difficulty]}",
                    "VOICE" to "OPENING VOICE  •  ${if (voiceAnnouncements) "ON" else "OFF"}",
                    "SOUND" to "GAME SOUND  •  ${if (soundEffects) "ON" else "OFF"}"
                ).forEachIndexed { index, (name, label) ->
                    val top = h * .30f + index * h * .115f
                    item(name, label, RectF(w * .11f, top, w * .89f, top + h * .085f), index)
                }
                item("BACK", "BACK TO HOME", back, 3, size = .034f)
            }
        }
        homeRects = rects
    }

    private fun statusMessage(position: Position): String {
        val moves = ChessRules.legal(position)
        if (moves.isEmpty()) {
            startResultAnimation()
            gameFinished = true
            if (!ChessRules.inCheck(position)) return "STALEMATE • DRAW"
            return if (position.white) "CHECKMATE • $selectedAvatar WINS" else "CHECKMATE • YOU WIN"
        }
        if (ChessRules.insufficientMaterial(position)) {
            startResultAnimation()
            gameFinished = true
            return "DRAW • INSUFFICIENT MATERIAL"
        }
        if (ChessDrawRules.isSeventyFiveMoveDraw(position.half)) {
            startResultAnimation()
            gameFinished = true
            return "DRAW • 75-MOVE RULE"
        }
        val key = ChessRules.positionKey(position)
        if (ChessDrawRules.isFivefoldRepetition(history.count { ChessRules.positionKey(it) == key })) {
            startResultAnimation()
            gameFinished = true
            return "DRAW • FIVEFOLD REPETITION"
        }
        if (ChessRules.inCheck(position)) return if (position.white) "CHECK • YOUR KING" else "CHECK • $selectedAvatar KING"
        return if (position.white) "YOUR MOVE  •  WHITE" else "$selectedAvatar • BLACK TO MOVE"
    }

    /** Slides the piece first; the impact effect plays when it lands. */
    private fun startMoveAnimation(move: Move, piece: Char) {
        moveAnimator?.cancel()
        impactAnimator?.cancel()
        impactMove = null
        val castling = piece.lowercaseChar() == 'k' && kotlin.math.abs(move.to - move.from) == 2
        animatedMove = move
        animatedPiece = piece
        animatedRook = if (!castling) null else if (move.to > move.from) Move(move.to + 1, move.to - 1) else Move(move.to - 2, move.to + 1)
        capturedSquare = if (!lastCapture) -1 else if (pos.board[move.to] != ' ') move.to else move.to + if (pos.white) 8 else -8
        capturedPiece = if (capturedSquare in 0..63) pos.board[capturedSquare] else ' '
        impactKind = when {
            move.promotion != ' ' -> "PROMOTION"
            lastCapture -> "CAPTURE"
            castling -> "CASTLE"
            else -> ""
        }
        moveProgress = 0f
        moveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 300L
            addUpdateListener {
                moveProgress = it.animatedValue as Float
                if (moveProgress >= 1f && animatedMove != null) {
                    animatedMove = null
                    animatedRook = null
                    onMoveLanded(move)
                }
                invalidate()
            }
            start()
        }
    }

    private fun onMoveLanded(move: Move) {
        val cell = boardRect.width() / 8f
        val x = boardRect.left + (move.to % 8 + .5f) * cell
        val y = boardRect.top + (move.to / 8 + .5f) * cell
        if (capturedPiece != ' ') {
            val shards = if (capturedPiece.isUpperCase()) intArrayOf(0xffffffff.toInt(), 0xffb9c4ee.toInt(), 0xff7f8bc4.toInt())
                else intArrayOf(0xff343b72.toInt(), 0xff5a63a8.toInt(), NightArt.TEAL)
            val heavy = capturedPiece.lowercaseChar() in "qr"
            val cx = boardRect.left + (capturedSquare % 8 + .5f) * cell
            val cy = boardRect.top + (capturedSquare / 8 + .5f) * cell
            fx.burst(cx, cy, cell, shards, if (heavy) 34 else 20, Effects.Kind.SHARD, if (heavy) 5f else 3.6f, 7f)
            fx.burst(cx, cy, cell, intArrayOf(NightArt.ROSE, NightArt.LAMP), 12, Effects.Kind.GLOW, 3f)
            shakeStart = SystemClock.uptimeMillis()
            shakePower = cell * if (heavy) .12f else .05f
            capturedPiece = ' '
        }
        when (impactKind) {
            "PROMOTION" -> fx.burst(x, y, cell, intArrayOf(NightArt.LAMP, NightArt.SILVER), 36, Effects.Kind.STAR, 4f)
            "CASTLE" -> fx.burst(x, y, cell, intArrayOf(NightArt.TEAL, NightArt.SILVER), 18, Effects.Kind.STAR, 3f)
            "" -> { fx.burst(x, y + cell * .35f, cell, intArrayOf(NightArt.SILVER), 6, Effects.Kind.GLOW, 1.1f); return }
        }
        impactMove = move
        impactProgress = 0f
        impactAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (impactKind == "PROMOTION") 900L else 480L
            addUpdateListener {
                impactProgress = it.animatedValue as Float
                if (impactProgress >= 1f) impactMove = null
                invalidate()
            }
            start()
        }
    }

    private fun cancelPendingAiTurn() {
        aiTurnRunnable?.let { removeCallbacks(it) }
        aiTurnRunnable = null
        activeSearch?.cancel()
        activeSearch = null
    }

    /** Searches off the UI thread; a result is dropped if the search was cancelled meanwhile. */
    private fun requestMove(onMove: (Move) -> Unit) {
        val engine = ChessEngine()
        activeSearch = engine
        val position = pos.copyDeep()
        val level = difficulty
        searchExecutor.execute {
            val move = engine.chooseMove(position, level)
            post {
                if (activeSearch === engine) {
                    activeSearch = null
                    if (move != null) onMove(move)
                    invalidate()
                }
            }
        }
    }

    private fun stopMoveEffects() {
        moveAnimator?.cancel()
        impactAnimator?.cancel()
        animatedMove = null; animatedRook = null; moveProgress = 1f
        impactMove = null; impactProgress = 1f
        fx.clear()
    }

    private fun resetGame() {
        cancelPendingAiTurn()
        stopMoveEffects()
        pos = ChessRules.initial()
        history.clear(); history.add(pos.copyDeep())
        playedMoves.clear()
        selected = -1; targets = emptyList()
        gameFinished = false
        lastMove = null; lastCapture = false
        announcedOpening = ""
        message = "YOUR MOVE  •  WHITE"
        saveGame()
    }

    private fun goHome() {
        cancelPendingAiTurn()
        screen = "HOME"
        selected = -1
        targets = emptyList()
        if (!gameFinished && pos.white) message = statusMessage(pos)
        startAvatarIntro()
        invalidate()
    }

    /** Returns false when the app itself should handle Back (already on the home screen). */
    fun handleBack(): Boolean {
        if (screen == "HOME") return false
        goHome()
        return true
    }

    private fun canContinue() = !gameFinished && playedMoves.isNotEmpty()

    private fun saveGame() {
        preferences.edit().putString("saved_game", if (canContinue()) playedMoves.joinToString(" ") else "").apply()
    }

    /** Rebuilds an unfinished game by replaying its moves; an invalid save is ignored. */
    private fun restoreSavedGame() {
        val saved = preferences.getString("saved_game", "").orEmpty()
        if (saved.isEmpty()) return
        for (name in saved.split(" ")) {
            val move = ChessRules.legal(pos).firstOrNull { ChessRules.uci(it) == name }
            if (move == null) { resetGame(); return }
            playedMoves.add(name)
            pos = ChessRules.apply(pos, move)
            history.add(pos.copyDeep())
            lastMove = move
        }
        announcedOpening = openingName()
        message = statusMessage(pos)
    }

    private fun completePlayerMove(move: Move) {
        cancelPendingAiTurn()
        playMove(move)
        scheduleAiTurn()
    }

    private fun playMove(move: Move) {
        playedMoves.add(ChessRules.uci(move))
        val piece = pos.board[move.from]
        lastCapture = pos.board[move.to] != ' ' || (piece.uppercaseChar() == 'P' && move.to == pos.ep)
        val shown = when {
            move.promotion == ' ' -> piece
            pos.white -> move.promotion
            else -> move.promotion.lowercaseChar()
        }
        startMoveAnimation(move, shown)
        pos = ChessRules.apply(pos, move)
        lastMove = move
        history.add(pos.copyDeep())
        announceOpeningIfNew()
        selected = -1
        targets = emptyList()
        message = statusMessage(pos)
        saveGame()
        playMoveSound(lastCapture, message.startsWith("CHECK"))
        invalidate()
    }

    private fun scheduleAiTurn() {
        cancelPendingAiTurn()
        if (gameFinished || pos.white) return
        val task = Runnable {
            aiTurnRunnable = null
            requestMove { playMove(it) }
        }
        aiTurnRunnable = task
        postDelayed(task, 350)
    }

    private fun openingName(): String {
        val m=playedMoves
        fun starts(vararg seq:String)=m.size>=seq.size && m.take(seq.size)==seq.toList()
        return when {
            starts("e2e4","e7e5","f2f4") -> "KING'S GAMBIT"
            starts("e2e4","e7e5","g1f3","b8c6","f1b5") -> "RUY LOPEZ"
            starts("e2e4","e7e5","g1f3","b8c6","f1c4") -> "ITALIAN GAME"
            starts("e2e4","e7e6") -> "FRENCH DEFENCE"
            starts("e2e4","c7c5") -> "SICILIAN DEFENCE"
            starts("e2e4","c7c6") -> "CARO-KANN DEFENCE"
            starts("d2d4","g8f6","c2c4","e7e6","b1c3","f8b4") -> "NIMZO-INDIAN DEFENCE"
            starts("d2d4","g8f6","c2c4","g7g6","b1c3","f8g7") -> "KING'S INDIAN DEFENCE"
            starts("d2d4","g8f6","c2c4","e7e6","g1f3","b7b6") -> "QUEEN'S INDIAN DEFENCE"
            starts("d2d4","d7d5","c2c4") -> "QUEEN'S GAMBIT"
            starts("d2d4","g8f6") -> "INDIAN DEFENCE"
            starts("c2c4") -> "ENGLISH OPENING"
            starts("g1f3") -> "RETI OPENING"
            starts("e2e4","e7e5") -> "OPEN GAME"
            else -> ""
        }
    }

}
private object AppContextHolder { lateinit var context: android.content.Context }
