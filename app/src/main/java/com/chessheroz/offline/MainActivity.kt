package com.chessheroz.offline

import android.animation.ValueAnimator
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import android.speech.tts.TextToSpeech
import java.util.Locale
import kotlin.math.min
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var chessView: ChessView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = GothicArt.INK
        window.navigationBarColor = GothicArt.INK
        AppContextHolder.context = this
        chessView = ChessView()
        // Android 15 draws apps edge to edge; keep the canvas clear of the system bars.
        val root = FrameLayout(this)
        root.setBackgroundColor(GothicArt.INK)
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

    override fun onPause() {
        super.onPause()
        chessView.onHidden()
    }

    override fun onResume() {
        super.onResume()
        chessView.onShown()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!chessView.handleBack()) {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }
}


/** Wide band shown across the board for checks and tactics. */
private class Banner(val title: String, val note: String, val color: Int, val who: String, var since: Long = 0L)
/** Short text that floats up from a square. */
private class Floating(val value: String, val square: Int, val color: Int, val since: Long)

private class ChessView : View(AppContextHolder.context) {
    companion object { private const val TITLE = "OBSIDIAN GAMBIT"; private const val SPLASH_TIME = 3000L; private const val BANNER_TIME = 1150L; private const val POPUP_TIME = 2000L; private const val UNLOCK_TIME = 3000L; private const val PAGE_SIZE = 10 }
    private val art = GothicArt(context.resources)
    private val sounds = Sounds(context)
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
    private var screen = "SPLASH"
    private var homeRects = emptyMap<String, RectF>()
    private var boardTheme = 0
    private var voiceAnnouncements = true
    private var soundEffects = true
    private var musicEnabled = true
    private var resultSounded = false
    private var collectionTab = "BOARDS"
    private var selectedAvatar = GothicArt.QUEEN
    private val boardPalettes = listOf(
        0xffe5cfaa.toInt() to 0xff654638.toInt(),
        0xffd7dce5.toInt() to 0xff53657a.toInt(),
        0xffd8c8a0.toInt() to 0xff42634e.toInt(),
        0xffa31420.toInt() to 0xff1b1415.toInt(),
        0xffd9a441.toInt() to 0xff3a2410.toInt(),
        0xff8d6bb8.toInt() to 0xff231733.toInt(),
        0xff2f9a6c.toInt() to 0xff0f2219.toInt(),
        0xff9fb4c8.toInt() to 0xff16202c.toInt()
    )
    private val boardNames = listOf("CLASSIC", "SLATE", "FOREST", "CRIMSON", "ROYAL GOLD", "AMETHYST", "EMERALD", "FROST")
    /** Price in crowns; the first four boards are free. */
    private val boardPrices = listOf(0, 0, 0, 0, 100, 150, 200, 300)
    private var crowns = 0
    private val unlockedOpenings = LinkedHashSet<String>()
    private val ownedBoards = HashSet<Int>()
    private var previewBoard = 0
    private var openingPage = 0
    private var openingDetail = -1
    private var collectionNote = ""
    private var unlockShown: Opening? = null
    private var unlockSince = -10_000L
    private var unlockBurst = false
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
    private var banner: Banner? = null
    private var pendingBanner: Banner? = null
    private val floating = ArrayList<Floating>()
    private var recapture = false
    private var slashSquare = -1
    private var slashSince = -10_000L
    private var openingPopup = ""
    private var openingSince = -10_000L
    private var typedMessage = ""
    private var typedSince = 0L
    private var comment = ""
    private var hintMove: Move? = null
    private var promotionMove: Move? = null
    private var promotionSince = 0L
    private var promotionRects = emptyMap<String, RectF>()
    private var introSince = -10_000L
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
        boardTheme = preferences.getInt("board_theme", 3).coerceIn(0, boardPalettes.lastIndex)
        difficulty = preferences.getInt("difficulty", 1).coerceIn(0, 2)
        voiceAnnouncements = preferences.getBoolean("voice_announcements", true)
        soundEffects = preferences.getBoolean("sound_effects", true)
        musicEnabled = preferences.getBoolean("music", true)
        crowns = preferences.getInt("crowns", 0)
        val names = Openings.all.map { it.name }.toSet()
        unlockedOpenings.addAll(preferences.getString("unlocked_openings", "").orEmpty().split("|").filter { it in names })
        boardPrices.forEachIndexed { index, price -> if (price == 0) ownedBoards.add(index) }
        ownedBoards.addAll(preferences.getString("owned_boards", "").orEmpty().split(",").mapNotNull { it.toIntOrNull() })
        if (boardTheme !in ownedBoards) boardTheme = 3
        previewBoard = boardTheme
        sounds.effectsOn = soundEffects
        sounds.musicOn = musicEnabled
        selectedAvatar = if (preferences.getString("selected_avatar", "") in listOf(GothicArt.KING, "NATALIA")) GothicArt.KING else GothicArt.QUEEN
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
        sounds.release()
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
        introSince = SystemClock.uptimeMillis()
        comment = "Kneel, or take my crown."
        gameIntroAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2300L
            addUpdateListener { gameIntroProgress = it.animatedValue as Float; invalidate() }
            start()
        }
    }
    private fun startResultAnimation() {
        resultAnimator?.cancel()
        // Let the final move and its capture effect finish before the panel appears.
        resultSince = SystemClock.uptimeMillis() + 1600L
        resultSounded = false
        lastShower = 0L
        resultProgress = 0f
        resultAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 900L
            startDelay = 1600L
            addUpdateListener { resultProgress = it.animatedValue as Float; invalidate() }
            start()
        }
    }
    /** Called when the app leaves or returns to the screen, so music never plays in the background. */
    fun onHidden() = sounds.pause()
    fun onShown() { sounds.resume(); invalidate() }

    private fun savePreferences() {
        preferences.edit()
            .putInt("board_theme", boardTheme)
            .putInt("difficulty", difficulty)
            .putBoolean("voice_announcements", voiceAnnouncements)
            .putBoolean("sound_effects", soundEffects)
            .putBoolean("music", musicEnabled)
            .putInt("crowns", crowns)
            .putString("unlocked_openings", unlockedOpenings.joinToString("|"))
            .putString("owned_boards", ownedBoards.sorted().joinToString(","))
            .putString("selected_avatar", selectedAvatar)
            .apply()
    }

    private fun announceOpeningIfNew() {
        val name = openingName()
        if (name.isNotEmpty() && name != announcedOpening) {
            announcedOpening = name
            val opening = Openings.find(playedMoves)
            if (opening != null && unlockedOpenings.add(name)) {
                crowns += opening.reward
                savePreferences()
                unlockShown = opening
                unlockSince = SystemClock.uptimeMillis() + 450L
                unlockBurst = false
            } else {
                openingPopup = name
                openingSince = SystemClock.uptimeMillis() + 350L
            }
            if (voiceAnnouncements && speechReady) speech.speak(name.lowercase().replaceFirstChar { it.uppercase() }, TextToSpeech.QUEUE_FLUSH, null, "opening-$name")
        }
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val now = SystemClock.uptimeMillis()
        if (screen != shownScreen) { shownScreen = screen; screenSince = now }
        if (screen == "SPLASH" && now - screenSince > SPLASH_TIME) { screen = "HOME"; shownScreen = screen; screenSince = now; startAvatarIntro() }
        if (screen == "SPLASH") drawSplash(c, w, h, now) else if (screen == "BOARD") drawBoardScreen(c, w, h, now) else drawMenuScreen(c, w, h, now)
        sounds.music(if (screen == "BOARD") (if (gameFinished) 0 else R.raw.music_match) else R.raw.music_home)
        val fade = (now - screenSince) / 260f
        if (fade < 1f) {
            bg.style = Paint.Style.FILL
            bg.color = withAlpha(GothicArt.INK, 1f - fade)
            c.drawRect(0f, 0f, w, h, bg)
        }
        // Keep drawing only while something moves, so a quiet board costs no battery.
        removeCallbacks(frameTick)
        val delay = when {
            fade < 1f || fx.active || banner != null || floating.isNotEmpty() || screen == "SPLASH" -> 16L
            screen != "BOARD" || promotionMove != null -> 33L
            unlockShown != null || now - openingSince < POPUP_TIME || now - slashSince < 400L || now - typedSince < typedMessage.length * 22L -> 16L
            hintMove != null && now - selectedAt < 6000L -> 33L
            gameFinished || isThinking() || inCheckNow() || now - selectedAt < 250L || now - shakeStart < 350L -> 33L
            else -> 0L
        }
        if (delay > 0L) postDelayed(frameTick, delay)
    }

    private fun isThinking() = activeSearch != null || aiTurnRunnable != null
    private fun inCheckNow() = message.startsWith("CHECK")
    private fun isPressed(r: RectF) = r.contains(pressX, pressY)

    private fun drawBoardScreen(c: Canvas, w: Float, h: Float, now: Long) {
        art.background(c, width, height, now, .10f, false, GothicArt.Scene.MATCH)
        val size = min(w * .89f, h - w * .76f).coerceAtLeast(w * .5f)
        val offset = ((h - size - w * .76f) / 2f).coerceAtLeast(0f)

        // Opponent strip: the ruler looms behind the board, a framed portrait shows the name
        val card = RectF(w * .04f, offset + w * .045f, w * .96f, offset + w * .215f)
        c.save()
        c.clipRect(0f, 0f, w, card.bottom + w * .062f)
        art.figure(c, selectedAvatar, w * .56f, card.bottom + w * .062f - w * .375f, w * .50f, now, isThinking())
        c.restore()
        art.panel(c, RectF(w * .12f, card.top + w * .015f, w * .69f, card.bottom - w * .010f), w)
        art.guardian(c, selectedAvatar, w * .12f, card.centerY(), w * .080f, now, isThinking())
        val textLeft = w * .235f
        val textWidth = w * .40f
        art.label(c, selectedAvatar, textLeft, card.top + w * .062f, w * .044f, GothicArt.GLOW, textWidth * .6f, heading = true, left = true, metal = true)
        for (i in 0..difficulty) art.gem(c, textLeft + art.width(selectedAvatar, w * .044f) + w * (.035f + i * .030f), card.top + w * .048f, w * .010f)
        if (message != typedMessage) { typedMessage = message; typedSince = now }
        art.label(c, message.take(((now - typedSince) / 22L).toInt() + 1), textLeft, card.top + w * .100f, w * .029f, if (inCheckNow()) GothicArt.FLAME else GothicArt.IVORY, textWidth, bold = true, left = true)
        val opening = openingName()
        val footer = if (comment.isNotEmpty()) "“$comment”" else opening
        if (footer.isNotEmpty()) art.label(c, footer, textLeft, card.top + w * .137f, w * .027f, GothicArt.MUTED, textWidth, left = true)
        if (isThinking()) for (dot in 0..2) {
            val lift = kotlin.math.sin(now / 160.0 - dot * .9).toFloat()
            bg.color = withAlpha(GothicArt.GOLD, .55f + .45f * lift)
            c.drawCircle(w * .585f + dot * w * .026f, card.top + w * .050f - lift * w * .010f, w * .008f, bg)
        }

        val left = (w - size) / 2f
        val boardTop = card.bottom + w * .085f
        boardRect = RectF(left, boardTop, left + size, boardTop + size)
        val cell = size / 8f
        drawCaptured(c, true, left, card.bottom + w * .028f, w)
        // Player strip, lit while it is the player's turn
        val strip = boardRect.bottom + w * .045f + offset * .25f
        val plate = RectF(w * .12f, strip + w * .020f, w * .96f, strip + w * .125f)
        val myTurn = pos.white && !gameFinished
        if (myTurn) { bg.style = Paint.Style.FILL; bg.color = withAlpha(GothicArt.GLOW, .13f); c.drawRoundRect(plate.left - w * .012f, plate.top - w * .012f, plate.right + w * .012f, plate.bottom + w * .012f, w * .03f, w * .03f, bg) }
        art.panel(c, plate, w)
        art.guardian(c, GothicArt.PLAYER, w * .115f, plate.centerY(), w * .064f, now, false)
        art.label(c, "YOU", w * .215f, plate.centerY() + w * .014f, w * .042f, GothicArt.GLOW, heading = true, left = true, metal = true)
        drawCaptured(c, false, w * .345f, plate.centerY() - w * .004f, w)
        art.piece(c, plate.right - w * .055f, plate.centerY() - w * .003f, w * .034f, 'P', if (myTurn) 1f else .35f)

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
            if (lastMove?.from == i || lastMove?.to == i) { bg.color = withAlpha(GothicArt.GLOW, .38f); c.drawRect(x, y, x + cell, y + cell, bg) }
            if (selected == i) { bg.color = withAlpha(GothicArt.GLOW, .72f); c.drawRect(x, y, x + cell, y + cell, bg) }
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
                intArrayOf(withAlpha(GothicArt.FLAME, .55f + .4f * pulse), withAlpha(GothicArt.FLAME, 0f)), null, Shader.TileMode.CLAMP)
            c.drawCircle(squareX(king), squareY(king), cell * .72f, bg)
            bg.shader = null
        }
        for (i in 0..63) {
            val p = pos.board[i]
            if (p == ' ' || i == moving?.to || i == rook?.to) continue
            val lift = if (i == selected) easeOut((now - selectedAt) / 160f) * cell * .07f else 0f
            val fall = easeOut((now - introSince - 1550L - (i % 8) * 45L - (i / 8) * 20L) / 300f)
            art.piece(c, squareX(i), squareY(i) - lift - (1f - fall) * cell * 2.2f, cell * .42f, p, fall)
        }
        if (selected >= 0) {
            bg.style = Paint.Style.STROKE; bg.strokeWidth = cell * .035f
            bg.color = withAlpha(GothicArt.GLOW, .9f)
            c.drawCircle(squareX(selected), squareY(selected), cell * (.38f + .12f * easeOut((now - selectedAt) / 220f)), bg)
            bg.style = Paint.Style.FILL
        }
        hintMove?.let { hint ->
            if (selected == hint.from && targets.size == 1) for (dot in 0..9) {
                // Lights travel along the suggested path, then rest so the board can go idle.
                val t = if (now - selectedAt < 6000L) ((now - selectedAt) / 1100f + dot / 10f) % 1f else dot / 10f
                val x = squareX(hint.from) + (squareX(hint.to) - squareX(hint.from)) * t
                val y = squareY(hint.from) + (squareY(hint.to) - squareY(hint.from)) * t
                bg.color = withAlpha(GothicArt.GLOW, .25f); c.drawCircle(x, y, cell * .11f, bg)
                bg.color = GothicArt.GLOW; c.drawPath(Effects.polygon(x, y, cell * .09f, cell * .03f, 4, 0f), bg)
            } else hintMove = null
        }
        // Move markers sit above the pieces so capture rings stay visible.
        val pop = easeOut((now - selectedAt) / 200f)
        for (i in targets.map { it.to }.distinct()) {
            if (pos.board[i] == ' ') {
                bg.color = withAlpha(GothicArt.INK, .45f); c.drawCircle(squareX(i), squareY(i), cell * .17f * pop, bg)
                bg.color = GothicArt.GOLD; c.drawCircle(squareX(i), squareY(i), cell * .12f * pop, bg)
            } else {
                bg.style = Paint.Style.STROKE; bg.strokeWidth = cell * .06f; bg.color = GothicArt.FLAME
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
        if (!showResult && !unlockBurst) fx.draw(c, now)
        drawSlash(c, cell, now, ::squareX, ::squareY)
        drawFloating(c, cell, now, ::squareX, ::squareY)
        c.restore()
        drawOpeningPopup(c, w, now)

        // Controls
        val controls = listOf("UNDO" to "UNDO", "HINT" to "HINT", "CLAIM" to "DRAW", "NEW GAME" to "NEW", "LEVEL" to "LEVEL$difficulty", "HOME" to "HOME")
        val rects = mutableMapOf<String, RectF>()
        val slot = w * .92f / controls.size
        val controlTop = (plate.bottom + w * .035f).coerceAtLeast(h - w * .21f - offset * .45f)
        controls.forEachIndexed { index, (name, icon) ->
            val r = RectF(w * .04f + index * slot + slot * .06f, controlTop, w * .04f + (index + 1) * slot - slot * .06f, controlTop + w * .172f)
            rects[name] = r
            val caption = when (name) { "LEVEL" -> listOf("EASY", "NORMAL", "HARD")[difficulty]; "CLAIM" -> "DRAW"; "NEW GAME" -> "NEW"; else -> name }
            art.iconButton(c, r, icon, caption, w, !gameFinished && isPressed(r))
        }
        buttonRects = rects
        resultRects = emptyMap()
        if (showResult) drawResult(c, w, h, now)
        if (!showResult) drawBanner(c, w, now)
        drawUnlock(c, w, now)
        if (promotionMove != null) drawPromotion(c, w, now) else promotionRects = emptyMap()
        if (gameIntroProgress < 1f) drawGameIntro(c, w, h, now)
    }

    /** Title sequence at launch; a tap skips it. */
    private fun drawSplash(c: Canvas, w: Float, h: Float, now: Long) {
        val t = (now - screenSince) / 1000f
        homeRects = emptyMap()
        art.background(c, width, height, now, (1f - t / .9f).coerceAtLeast(0f), true, GothicArt.Scene.TITLE)
        val cy = h * .515f
        val flash = 1f - kotlin.math.abs(t - 1.05f) / .28f
        if (flash > 0f) {
            bg.style = Paint.Style.FILL
            bg.color = withAlpha(GothicArt.IVORY, flash * .85f)
            c.drawPath(Effects.polygon(w / 2f, cy, w * .75f * flash, w * .035f, 4, 0f), bg)
            c.drawPath(Effects.polygon(w / 2f, cy, w * .4f * flash, w * .03f, 4, 45f), bg)
        }
        if (t > 1.02f && lastShower < screenSince) {
            lastShower = now
            fx.burst(w / 2f, cy, w * .12f, intArrayOf(GothicArt.IVORY, GothicArt.GOLD, GothicArt.GLOW), 70, Effects.Kind.STAR, 6f, 1.5f)
        }
        fx.draw(c, now)
        drawLetters(c, TITLE, w, h * .20f, w * .098f, GothicArt.GLOW, screenSince + 1100L, 45L, now)
        val sub = easeOut((t - 1.9f) / .4f)
        if (sub > 0f) art.label(c, "THE CROWN IS WATCHING", w / 2f, h * .245f, w * .034f, withAlpha(GothicArt.GOLD, sub), bold = true)
    }

    /** Heading whose letters drop in one after another, shrunk to fit the screen width. */
    private fun drawLetters(c: Canvas, value: String, w: Float, y: Float, wanted: Float, color: Int, start: Long, step: Long, now: Long, maxWidth: Float = w * .92f) {
        val full = value.map { art.width(it.toString(), wanted) }.sum() + wanted * .11f * (value.length - 1)
        val size = if (full > maxWidth) wanted * maxWidth / full else wanted
        val gap = size * .11f
        val widths = value.map { art.width(it.toString(), size) }
        var x = w / 2f - (widths.sum() + gap * (value.length - 1)) / 2f
        value.forEachIndexed { index, letter ->
            val t = easeOut((now - start - index * step) / 320f)
            if (t > 0f) art.label(c, letter.toString(), x + widths[index] / 2f, y - (1f - t) * size * .8f, size, withAlpha(color, t), heading = true)
            x += widths[index] + gap
        }
    }

    private fun drawBanner(c: Canvas, w: Float, now: Long) {
        val b = banner ?: return
        val age = now - b.since
        if (age >= BANNER_TIME) { banner = null; return }
        val enter = easeOut(age / 220f)
        val leave = ((age - BANNER_TIME + 220L) / 220f).coerceIn(0f, 1f)
        val cy = boardRect.centerY()
        val half = w * .135f * enter * (1f - leave)
        if (half < 1f) return
        bg.style = Paint.Style.FILL
        fun band(size: Float, color: Int) {
            bg.color = color
            c.drawPath(Path().apply {
                moveTo(0f, cy - size + w * .05f); lineTo(w, cy - size - w * .05f)
                lineTo(w, cy + size - w * .05f); lineTo(0f, cy + size + w * .05f); close()
            }, bg)
        }
        band(half * 1.16f, withAlpha(b.color, .85f))
        band(half, 0xf5180609.toInt())
        // Speed lines rush through the band.
        for (i in 0..11) {
            val x = ((i * .173f + age / 420f) % 1.3f - .15f) * w
            val y = cy + (i % 6 - 2.5f) / 3f * half - (x / w - .5f) * w * .1f
            bg.color = withAlpha(b.color, .35f)
            c.drawRoundRect(x, y, x + w * .16f, y + w * .004f, w * .002f, w * .002f, bg)
        }
        if (enter < .6f || leave > .4f) return
        val slide = (1f - enter) * w
        c.save()
        c.clipPath(Path().apply { moveTo(0f, cy - half + w * .05f); lineTo(w, cy - half - w * .05f); lineTo(w, cy + half - w * .05f); lineTo(0f, cy + half + w * .05f); close() })
        art.figure(c, b.who, -w * .09f - slide, cy - w * .185f, w * .56f, now, flip = true)
        c.restore()
        art.label(c, b.title, w * .68f + slide, cy + w * .010f, w * .082f, GothicArt.GLOW, w * .56f, heading = true, metal = true)
        art.label(c, b.note, w * .68f + slide, cy + w * .060f, w * .030f, b.color, w * .60f, bold = true)
    }

    private fun drawOpeningPopup(c: Canvas, w: Float, now: Long) {
        val age = now - openingSince
        if (age !in 0L until POPUP_TIME) return
        val show = minOf(easeOut(age / 260f), easeOut((POPUP_TIME - age) / 260f))
        val r = RectF(w * .20f, boardRect.top - w * .088f, w * .80f, boardRect.top - w * .012f)
        c.save()
        c.scale(1f, show.coerceAtLeast(.02f), r.centerX(), r.centerY())
        art.panel(c, r, w, active = true)
        art.label(c, openingPopup, r.centerX(), r.centerY() + w * .013f, w * .036f, GothicArt.IVORY, r.width() * .86f, heading = true)
        c.restore()
    }

    /** Crossing blades drawn when a piece is taken back on the same square. */
    private fun drawSlash(c: Canvas, cell: Float, now: Long, squareX: (Int) -> Float, squareY: (Int) -> Float) {
        val t = (now - slashSince) / 380f
        if (t !in 0f..1f || slashSquare < 0) return
        val x = squareX(slashSquare); val y = squareY(slashSquare)
        bg.style = Paint.Style.FILL
        for (side in floatArrayOf(-1f, 1f)) {
            val reach = cell * 1.15f * easeOut(t * 2f); val thick = cell * .09f * (1f - t)
            bg.color = withAlpha(GothicArt.IVORY, 1f - t)
            c.drawPath(Path().apply {
                moveTo(x - side * reach, y - reach); lineTo(x + thick, y - side * thick)
                lineTo(x + side * reach, y + reach); lineTo(x - thick, y + side * thick); close()
            }, bg)
        }
    }

    private fun drawFloating(c: Canvas, cell: Float, now: Long, squareX: (Int) -> Float, squareY: (Int) -> Float) {
        floating.removeAll { now - it.since >= 1000L }
        for (f in floating) {
            val t = (now - f.since) / 1000f
            val size = cell * (if (f.value.length > 4) .32f else .46f) * (.6f + .4f * easeOut(t * 5f))
            val x = squareX(f.square).coerceIn(art.width(f.value, size) / 2f + cell * .1f, width - art.width(f.value, size) / 2f - cell * .1f); val y = squareY(f.square) - cell * (.3f + .8f * easeOut(t))
            val alpha = ((1f - t) * 2.5f).coerceAtMost(1f)
            art.label(c, f.value, x + size * .06f, y + size * .06f, size, withAlpha(GothicArt.INK, alpha), heading = true)
            art.label(c, f.value, x, y, size, withAlpha(f.color, alpha), heading = true)
        }
    }

    /** Shown the first time an opening is played: the lock bursts and crowns are paid. */
    private fun drawUnlock(c: Canvas, w: Float, now: Long) {
        val opening = unlockShown ?: return
        val age = now - unlockSince
        if (age < 0L) return
        if (age >= UNLOCK_TIME) { unlockShown = null; unlockBurst = false; return }
        val show = minOf(easeOut(age / 260f), easeOut((UNLOCK_TIME - age) / 260f))
        val cx = w / 2f; val cy = boardRect.centerY()
        bg.style = Paint.Style.FILL
        bg.color = withAlpha(GothicArt.INK, .70f * show)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bg)
        val open = easeOut((age - 650L) / 350f)
        val top = cy - w * .17f
        if (open > 0f) for (ray in 0 until 14) {
            val angle = Math.toRadians(ray * 360.0 / 14 + now / 45.0)
            fun px(turn: Double) = cx + kotlin.math.cos(angle + turn).toFloat() * w * .75f * open
            fun py(turn: Double) = top + kotlin.math.sin(angle + turn).toFloat() * w * .75f * open
            bg.color = withAlpha(GothicArt.GLOW, .13f * show)
            c.drawPath(Path().apply { moveTo(cx, top); lineTo(px(-.10), py(-.10)); lineTo(px(.10), py(.10)); close() }, bg)
        }
        val panel = RectF(w * .10f, cy - w * .10f, w * .90f, cy + w * .27f)
        c.save()
        c.scale(1f, show.coerceAtLeast(.02f), cx, cy)
        art.panel(c, panel, w, solid = true)
        art.label(c, "OPENING UNLOCKED", cx, cy + w * .055f, w * .032f, GothicArt.GOLD, bold = true)
        art.label(c, opening.name, cx, cy + w * .125f, w * .066f, GothicArt.GLOW, w * .70f, heading = true, metal = true)
        val paid = (opening.reward * easeOut((age - 900L) / 600f)).toInt()
        art.crown(c, cx - w * .085f, cy + w * .195f, w * .032f)
        art.label(c, "+$paid", cx + w * .04f, cy + w * .213f, w * .056f, GothicArt.IVORY, heading = true)
        c.restore()
        val shake = if (age in 250L..650L) kotlin.math.sin(age / 18.0).toFloat() * w * .010f else 0f
        art.lock(c, cx + shake, top, w * .085f * show, open)
        if (!unlockBurst && age > 650L) {
            unlockBurst = true
            sounds.play("unlock")
            fx.burst(cx, top, w * .11f, intArrayOf(GothicArt.GLOW, GothicArt.GOLD, GothicArt.IVORY), 46, Effects.Kind.STAR, 5f, 3f)
            fx.burst(cx, top, w * .11f, intArrayOf(0xffa86524.toInt(), GothicArt.CRIMSON), 16, Effects.Kind.SHARD, 4f, 7f)
        }
        if (unlockBurst) fx.draw(c, now)
    }

    private fun drawPromotion(c: Canvas, w: Float, now: Long) {
        val age = now - promotionSince
        bg.style = Paint.Style.FILL
        bg.color = withAlpha(GothicArt.INK, .72f * easeOut(age / 200f))
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bg)
        val cy = boardRect.centerY()
        art.label(c, "CHOOSE YOUR CROWN", w / 2f, cy - w * .20f, w * .060f, withAlpha(GothicArt.GLOW, easeOut(age / 300f)), heading = true)
        val rects = mutableMapOf<String, RectF>()
        val cardWidth = w * .20f; val gap = w * .025f
        listOf("QUEEN" to 'Q', "ROOK" to 'R', "BISHOP" to 'B', "KNIGHT" to 'N').forEachIndexed { index, (name, piece) ->
            val x = (w - cardWidth * 4 - gap * 3) / 2f + index * (cardWidth + gap)
            val r = RectF(x, cy - w * .14f, x + cardWidth, cy + w * .16f)
            rects[name] = r
            val t = easeOut((age - index * 70L) / 320f)
            c.save()
            c.translate(0f, (1f - t) * w * .5f)
            art.panel(c, r, w, active = isPressed(r), solid = true)
            bg.shader = RadialGradient(r.centerX(), r.centerY() - w * .02f, w * .11f, intArrayOf(withAlpha(GothicArt.GLOW, .45f), withAlpha(GothicArt.GLOW, 0f)), null, Shader.TileMode.CLAMP)
            c.drawCircle(r.centerX(), r.centerY() - w * .02f, w * .11f, bg)
            bg.shader = null
            val bob = kotlin.math.sin(now / 260.0 + index * .9).toFloat() * w * .008f
            art.piece(c, r.centerX(), r.centerY() - w * .02f + bob, w * .066f, piece)
            art.label(c, name, r.centerX(), r.bottom - w * .025f, w * .027f, GothicArt.IVORY, bold = true)
            c.restore()
        }
        art.label(c, "TAP OUTSIDE TO CANCEL", w / 2f, cy + w * .22f, w * .028f, GothicArt.MUTED)
        promotionRects = rects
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
        val color = when (impactKind) { "CAPTURE" -> GothicArt.FLAME; "PROMOTION" -> GothicArt.GLOW; else -> GothicArt.GOLD }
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
        // A win on Hard, or a mate within twenty moves, earns the larger celebration.
        val grand = won && (difficulty == 2 || playedMoves.size <= 40)
        val accent = if (won) GothicArt.GLOW else if (draw) GothicArt.GOLD else GothicArt.FLAME
        if (!resultSounded) { resultSounded = true; sounds.play(if (won) "victory" else if (draw) "draw" else "defeat") }
        art.background(c, width, height, now, .10f * resultProgress, true, if (won) GothicArt.Scene.VICTORY else if (draw) GothicArt.Scene.MATCH else GothicArt.Scene.DEFEAT, resultProgress)
        val cy = h * .60f
        val sun = h * .25f
        if (won) for (ray in 0 until 12) {
            val angle = Math.toRadians(ray * 30.0 + now / 60.0)
            fun px(a: Double, d: Float) = w / 2f + kotlin.math.cos(a).toFloat() * d
            fun py(a: Double, d: Float) = sun + kotlin.math.sin(a).toFloat() * d
            bg.color = withAlpha(accent, .06f * resultProgress)
            c.drawPath(Path().apply {
                moveTo(w / 2f, sun); lineTo(px(angle - .09, w * 2.4f), py(angle - .09, w * 2.4f)); lineTo(px(angle + .09, w * 2.4f), py(angle + .09, w * 2.4f)); close()
            }, bg)
        }
        if (now - resultSince < 7000L && now - lastShower > 120L) {
            lastShower = now
            if (won) fx.curtain(0f, w, h, w * .1f, -9f, intArrayOf(GothicArt.GLOW, GothicArt.IVORY, GothicArt.GOLD), 4, Effects.Kind.STAR, 2.6f)
            else fx.curtain(0f, w, 0f, w * .045f, 11f, intArrayOf(0xff6b4a44.toInt(), 0xffa02018.toInt()), 2, Effects.Kind.GLOW, 3.4f)
        }
        if (grand) {
            if (now - resultSince < 7000L && now == lastShower) fx.curtain(0f, w, 0f, w * .1f, 6f, intArrayOf(GothicArt.GOLD, GothicArt.CRIMSON, GothicArt.FLAME, GothicArt.GLOW), 4, Effects.Kind.SHARD, 3f)
            bg.style = Paint.Style.STROKE
            for (ring in 0..2) {
                val t = ((now - resultSince) / 1800f + ring / 3f) % 1f
                bg.color = withAlpha(GothicArt.GLOW, (1f - t) * .7f); bg.strokeWidth = w * .008f * (1f - t) + 1f
                c.drawCircle(w / 2f, sun, w * (.12f + t * .8f), bg)
            }
            bg.style = Paint.Style.FILL
        }
        fx.draw(c, now)
        val panel = RectF(w * .08f, cy - w * .34f, w * .92f, cy + w * .42f)
        c.save()
        val scale = .8f + .2f * easeOut(resultProgress)
        c.scale(scale, scale, w / 2f, cy)
        art.panel(c, panel, w, solid = true)
        art.guardian(c, if (won) GothicArt.PLAYER else selectedAvatar, w / 2f, panel.top, w * .13f, now)
        val title = if (grand) "GRAND VICTORY" else if (won) "VICTORY" else if (draw) "DRAW" else "DEFEAT"
        drawLetters(c, title, w, panel.top + w * .30f, w * .105f, accent, resultSince + 250L, 60L, now, panel.width() * .88f)
        art.label(c, message, w / 2f, panel.top + w * .385f, w * .034f, GothicArt.IVORY, panel.width() * .86f)
        art.label(c, "${(playedMoves.size + 1) / 2} MOVES PLAYED", w / 2f, panel.top + w * .445f, w * .028f, GothicArt.MUTED)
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
        val open = ((gameIntroProgress - .68f) / .32f).coerceIn(0f, 1f)
        val x = w / 2f; val y = h * .42f
        art.iris(c, w, h, x, y, open * open * h * .85f, 1f)
        val enter = easeOut(gameIntroProgress / .2f)
        val leave = 1f - (open * 2.5f).coerceAtMost(1f)
        if (leave <= 0f) return
        val layer = c.saveLayerAlpha(0f, 0f, w, h, (255 * enter * leave).toInt())
        art.background(c, width, height, now, .45f, true, GothicArt.Scene.MATCH)
        val slide = (1f - enter) * w * .8f + open * w * .6f
        val figureWidth = min(w * .86f, h * .44f)
        val top = h * .20f
        // The two rulers face each other across a slanted seam.
        fun half(leftSide: Boolean) = Path().apply {
            if (leftSide) { moveTo(0f, 0f); lineTo(w * .60f, 0f); lineTo(w * .40f, h); lineTo(0f, h) } else { moveTo(w * .60f, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(w * .40f, h) }
            close()
        }
        c.save(); c.clipPath(half(true))
        art.figure(c, GothicArt.PLAYER, -w * .26f - slide, top + h * .12f, figureWidth, now, flip = true)
        c.restore()
        c.save(); c.clipPath(half(false))
        art.figure(c, selectedAvatar, w * 1.24f - figureWidth + slide, top, figureWidth, now)
        c.restore()
        bg.style = Paint.Style.FILL
        bg.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(withAlpha(GothicArt.GLOW, 0f), GothicArt.GLOW, withAlpha(GothicArt.GLOW, 0f)), null, Shader.TileMode.CLAMP)
        c.drawPath(Path().apply { moveTo(w * .597f, 0f); lineTo(w * .603f, 0f); lineTo(w * .403f, h); lineTo(w * .397f, h); close() }, bg)
        bg.shader = LinearGradient(0f, h * .56f, 0f, h * .745f, intArrayOf(withAlpha(GothicArt.INK, 0f), GothicArt.INK), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, h * .56f, w, h, bg)
        bg.shader = null
        val pop = 1f + (1f - enter) * 1.5f
        art.label(c, "VS", w / 2f, h * .50f, w * .20f * pop, GothicArt.GLOW, heading = true, metal = true)
        art.label(c, "YOU", w * .24f - slide, h * .80f, w * .085f, GothicArt.GLOW, w * .4f, heading = true, metal = true)
        art.label(c, selectedAvatar, w * .74f + slide, h * .80f, w * .085f, GothicArt.GLOW, w * .4f, heading = true, metal = true)
        art.label(c, listOf("EASY", "NORMAL", "HARD")[difficulty] + " MATCH", w / 2f, h * .86f, w * .034f, GothicArt.IVORY, bold = true)
        c.restoreToCount(layer)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN) { pressX = e.x; pressY = e.y; invalidate(); return true }
        if (e.action == MotionEvent.ACTION_CANCEL) { pressX = -1f; pressY = -1f; invalidate(); return true }
        if (e.action != MotionEvent.ACTION_UP) return true
        pressX = -1f; pressY = -1f
        invalidate()
        if (screen == "SPLASH") { screen = "HOME"; fx.clear(); startAvatarIntro(); return true }
        if (screen == "BOARD" && unlockShown != null && SystemClock.uptimeMillis() > unlockSince) {
            // A tap skips the reward card and lets the game go on.
            unlockShown = null; unlockBurst = false
            if (!pos.white && activeSearch == null) scheduleAiTurn()
            return true
        }
        if (screen == "COLLECTION" && openingDetail >= 0) { openingDetail = -1; sounds.play("click"); return true }
        promotionMove?.let { move ->
            val choice = promotionRects.entries.firstOrNull { it.value.contains(e.x, e.y) }?.key
            promotionMove = null
            selected = -1; targets = emptyList()
            if (choice != null) completePlayerMove(move.copy(promotion = if (choice == "KNIGHT") 'N' else choice[0]))
            return true
        }
        if (screen != "BOARD") {
            homeRects.forEach { (name, rect) ->
                if (rect.contains(e.x, e.y)) {
                    sounds.play("click")
                    if (name.startsWith("OPENING_")) openingDetail = name.removePrefix("OPENING_").toInt()
                    when (name) {
                        "PLAY NOW" -> { resetGame(); screen = "BOARD"; startGameIntro() }
                        "CONTINUE" -> { screen = "BOARD"; scheduleAiTurn() }
                        "PRACTICE" -> screen = "PRACTICE"
                        "PRACTICE_LEVEL_0" -> { difficulty = 0; savePreferences() }
                        "PRACTICE_LEVEL_1" -> { difficulty = 1; savePreferences() }
                        "PRACTICE_LEVEL_2" -> { difficulty = 2; savePreferences() }
                        "START_PRACTICE" -> { resetGame(); screen = "BOARD"; startGameIntro() }
                        "COLLECTION" -> { screen = "COLLECTION"; previewBoard = boardTheme; collectionNote = "" }
                        "SETTINGS" -> screen = "SETTINGS"
                        "BACK" -> { screen = "HOME"; startAvatarIntro() }
                        "TAB_BOARDS" -> collectionTab = "BOARDS"
                        "TAB_AVATARS" -> collectionTab = "AVATARS"
                        "AVATAR_LYRA" -> { selectedAvatar = GothicArt.QUEEN; savePreferences(); startAvatarIntro() }
                        "AVATAR_ORION" -> { selectedAvatar = GothicArt.KING; savePreferences(); startAvatarIntro() }
                        "BOARD THEME" -> {
                            previewBoard = (previewBoard + 1) % boardPalettes.size
                            collectionNote = ""
                            if (previewBoard in ownedBoards) { boardTheme = previewBoard; savePreferences() }
                        }
                        "BUY_BOARD" -> if (crowns >= boardPrices[previewBoard]) {
                            crowns -= boardPrices[previewBoard]
                            ownedBoards.add(previewBoard)
                            boardTheme = previewBoard
                            savePreferences()
                            sounds.play("unlock")
                        } else collectionNote = "${boardPrices[previewBoard] - crowns} MORE CROWNS NEEDED  •  PLAY NEW OPENINGS"
                        "TAB_OPENINGS" -> collectionTab = "OPENINGS"
                        "PAGE_BACK" -> openingPage = (openingPage - 1).coerceAtLeast(0)
                        "PAGE_NEXT" -> openingPage = (openingPage + 1).coerceAtMost((Openings.all.size - 1) / PAGE_SIZE)
                        "DIFFICULTY" -> { difficulty = (difficulty + 1) % 3; savePreferences() }
                        "VOICE" -> { voiceAnnouncements = !voiceAnnouncements; savePreferences() }
                        "SOUND" -> { soundEffects = !soundEffects; sounds.effectsOn = soundEffects; savePreferences(); sounds.play("move") }
                        "MUSIC" -> { musicEnabled = !musicEnabled; sounds.musicOn = musicEnabled; savePreferences() }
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
        buttonRects.forEach { (name,r) -> if(r.contains(e.x,e.y)) { sounds.play("click"); when(name) {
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
                        hintMove = best
                        comment = "Follow the lights."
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
                    cancelPendingAiTurn()
                    promotionMove = m
                    promotionSince = SystemClock.uptimeMillis()
                } else {
                    completePlayerMove(m)
                }
            } else if(p!=' '&&p.isUpperCase()){selected=sq;selectedAt=SystemClock.uptimeMillis();targets=ChessRules.legal(pos).filter{it.from==sq}} else {selected=-1;targets= emptyList()}
        }
        invalidate(); return true
    }

    private fun drawOpeningList(c: Canvas, w: Float, h: Float, now: Long, rects: MutableMap<String, RectF>) {
        val first = openingPage * PAGE_SIZE
        for (slot in 0 until PAGE_SIZE) {
            val index = first + slot
            val opening = Openings.all.getOrNull(index) ?: break
            val open = opening.name in unlockedOpenings
            val x = w * (.05f + slot % 2 * .46f); val y = h * (.272f + slot / 2 * .099f)
            val r = RectF(x, y, x + w * .44f, y + h * .088f)
            rects["OPENING_$index"] = r
            art.panel(c, r, w, active = open)
            if (open) art.crown(c, r.left + w * .055f, r.centerY(), w * .026f) else art.lock(c, r.left + w * .055f, r.centerY(), w * .030f, 0f)
            art.label(c, opening.name, r.left + w * .10f, r.centerY() - h * .002f, w * .030f, if (open) GothicArt.IVORY else GothicArt.MUTED, r.width() - w * .125f, bold = true, left = true)
            art.label(c, if (open) "UNLOCKED" else "+${opening.reward} CROWNS", r.left + w * .10f, r.centerY() + h * .020f, w * .023f, if (open) GothicArt.GLOW else GothicArt.GOLD, left = true)
        }
        val pages = (Openings.all.size - 1) / PAGE_SIZE + 1
        for ((name, title, x) in listOf(Triple("PAGE_BACK", "PREVIOUS", .05f), Triple("PAGE_NEXT", "NEXT", .67f))) {
            val r = RectF(w * x, h * .782f, w * (x + .28f), h * .832f)
            rects[name] = r
            art.button(c, r, title, w, now, false, isPressed(r), .028f, gems = false)
        }
        art.label(c, "${openingPage + 1} / $pages", w / 2f, h * .812f, w * .036f, GothicArt.IVORY, bold = true)
    }

    /** Shows how to reach an opening: its moves and the resulting position. */
    private fun drawOpeningDetail(c: Canvas, w: Float, h: Float) {
        val opening = Openings.all.getOrNull(openingDetail) ?: return
        bg.style = Paint.Style.FILL
        bg.color = withAlpha(GothicArt.INK, .82f)
        c.drawRect(0f, 0f, w, h, bg)
        val top = h * .5f - w * .62f
        art.panel(c, RectF(w * .06f, top, w * .94f, top + w * 1.24f), w, solid = true)
        art.label(c, opening.name, w / 2f, top + w * .12f, w * .062f, GothicArt.GLOW, w * .78f, heading = true, metal = true)
        val size = w * .68f; val left = w * .16f; val y = top + w * .19f; val cell = size / 8f
        art.boardFrame(c, RectF(left, y, left + size, y + size), w * .7f)
        art.board(c, left, y, size, boardPalettes[boardTheme])
        val position = Openings.position(opening)
        for (i in 0..63) if (position.board[i] != ' ') art.piece(c, left + (i % 8 + .5f) * cell, y + (i / 8 + .5f) * cell, cell * .42f, position.board[i])
        art.label(c, Openings.notation(opening), w / 2f, y + size + w * .105f, w * .038f, GothicArt.IVORY, w * .78f, bold = true)
        val open = opening.name in unlockedOpenings
        art.label(c, if (open) "UNLOCKED" else "PLAY THESE MOVES TO UNLOCK  •  +${opening.reward} CROWNS", w / 2f, y + size + w * .165f, w * .028f, GothicArt.GOLD, w * .78f, bold = true)
        art.label(c, "TAP TO CLOSE", w / 2f, y + size + w * .235f, w * .025f, GothicArt.MUTED)
    }

    private fun drawMenuScreen(c: Canvas, w: Float, h: Float, now: Long) {
        val home = screen == "HOME"
        art.background(c, width, height, now, if (home) 0f else .62f, true, if (home) GothicArt.Scene.HOME else GothicArt.Scene.MATCH)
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
            art.label(c, value, w / 2f, h * .12f, w * .095f, GothicArt.GLOW, w * .62f, heading = true, metal = true)
            art.label(c, note, w / 2f, h * .155f, w * .033f, GothicArt.IVORY, w * .56f)
        }
        val back = RectF(w * .22f, h * .86f, w * .78f, h * .93f)
        when (screen) {
            "HOME" -> {
                // Rulers behind, a rank of pieces in front, then the controls
                val enter = easeOut(age / 600f)
                val figureWidth = min(w * .72f, h * .345f)
                val figureTop = h * .555f - art.figureHeight(figureWidth) * .86f
                val rulers = if (selectedAvatar == GothicArt.KING) listOf(GothicArt.QUEEN, GothicArt.KING) else listOf(GothicArt.KING, GothicArt.QUEEN)
                for (name in rulers) {
                    val x = if (name == GothicArt.KING) -w * .17f - (1f - enter) * w * .3f else w * 1.17f - figureWidth + (1f - enter) * w * .3f
                    art.figure(c, name, x, figureTop, figureWidth, now, flip = name == GothicArt.KING, alpha = enter)
                }
                art.label(c, TITLE, w / 2f, h * .085f, w * .100f, GothicArt.GLOW, w * .80f, heading = true, metal = true)
                art.label(c, "THE CROWN IS WATCHING", w / 2f, h * .115f, w * .030f, GothicArt.IVORY, bold = true)
                val stage = h * .545f
                bg.style = Paint.Style.FILL
                bg.shader = LinearGradient(0f, stage - h * .15f, 0f, stage + h * .17f, intArrayOf(withAlpha(GothicArt.INK, 0f), withAlpha(GothicArt.INK, .96f), withAlpha(GothicArt.INK, .96f), withAlpha(GothicArt.INK, 0f)), floatArrayOf(0f, .48f, .62f, 1f), Shader.TileMode.CLAMP)
                c.drawRect(0f, stage - h * .15f, w, stage + h * .17f, bg)
                bg.color = GothicArt.INK
                val glow = .5f + .5f * kotlin.math.sin(now / 500.0).toFloat()
                bg.shader = RadialGradient(w / 2f, stage - w * .06f, w * .34f, intArrayOf(withAlpha(0xffff4a20.toInt(), .26f + .14f * glow), withAlpha(0xffff4a20.toInt(), 0f)), null, Shader.TileMode.CLAMP)
                c.drawCircle(w / 2f, stage - w * .06f, w * .34f, bg)
                bg.shader = null
                art.kingPiece(c, w / 2f, stage + h * .012f, w * .20f)

                val resumable = canContinue()
                val play = RectF(w * .10f, h * .590f, w * .90f, h * (if (resumable) .675f else .690f))
                rects["PLAY NOW"] = play
                val t = easeOut(age / 380f)
                c.save(); c.scale(.7f + .3f * t, .7f + .3f * t, play.centerX(), play.centerY())
                art.playButton(c, play, "PLAY", w, now, isPressed(play))
                c.restore()
                if (resumable) item("CONTINUE", "CONTINUE GAME", RectF(w * .20f, h * .698f, w * .80f, h * .752f), 1, false, .036f)
                listOf("PRACTICE", "COLLECTION", "SETTINGS").forEachIndexed { index, name ->
                    val x = w * (.10f + index * .29f)
                    val r = RectF(x, h * .785f, x + w * .22f, h * .785f + w * .27f)
                    rects[name] = r
                    val rise = easeOut((age - 120L - index * 70L) / 340f)
                    c.save(); c.translate(0f, (1f - rise) * w * .4f)
                    art.iconButton(c, r, name, name, w, isPressed(r))
                    c.restore()
                }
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
                heading("COLLECTION", "${unlockedOpenings.size} OF ${Openings.all.size} OPENINGS UNLOCKED")
                art.crown(c, w * .84f, h * .045f, w * .026f)
                art.label(c, crowns.toString(), w * .92f, h * .045f + w * .014f, w * .040f, GothicArt.IVORY, w * .10f, bold = true)
                listOf("BOARDS" to "BOARDS", "AVATARS" to "RULERS", "OPENINGS" to "OPENINGS").forEachIndexed { index, (tab, title) ->
                    val x = w * (.05f + index * .305f)
                    rects["TAB_$tab"] = RectF(x, h * .19f, x + w * .29f, h * .245f).also { art.button(c, it, title, w, now, collectionTab == tab, isPressed(it), .030f, gems = false) }
                }
                if (collectionTab == "OPENINGS") drawOpeningList(c, w, h, now, rects) else if (collectionTab == "BOARDS") {
                    val size = w * .56f; val x = (w - size) / 2f; val y = h * .31f; val cell = size / 4f
                    art.boardFrame(c, RectF(x, y, x + size, y + size), w)
                    for (i in 0..15) {
                        val light = (i / 4 + i % 4) % 2 == 0
                        art.square(c, x + i % 4 * cell, y + i / 4 * cell, cell, if (light) boardPalettes[previewBoard].first else boardPalettes[previewBoard].second, light)
                    }
                    "qkbnQKBN".forEachIndexed { i, p -> art.piece(c, x + (i % 4 + .5f) * cell, y + ((if (i < 4) 0 else 3) + .5f) * cell, cell * .42f, p) }
                    val owned = previewBoard in ownedBoards
                    if (!owned) art.lock(c, w / 2f, y + size / 2f, w * .075f, 0f)
                    item("BOARD THEME", boardNames[previewBoard] + "  •  NEXT", RectF(w * .11f, h * .615f, w * .89f, h * .685f), 2, owned)
                    if (!owned) item("BUY_BOARD", "UNLOCK  •  ${boardPrices[previewBoard]} CROWNS", RectF(w * .11f, h * .70f, w * .89f, h * .77f), 3, crowns >= boardPrices[previewBoard])
                    art.label(c, collectionNote.ifEmpty { "${previewBoard + 1} OF ${boardPalettes.size}" + if (owned) "  •  IN USE" else "" }, w / 2f, h * (if (owned) .725f else .81f), w * .028f, if (collectionNote.isEmpty()) GothicArt.MUTED else GothicArt.GLOW, w * .9f)
                } else listOf(GothicArt.QUEEN to "The Crimson Queen", GothicArt.KING to "The Shadow King").forEachIndexed { index, (name, note) ->
                    val x = w * (if (index == 0) .07f else .52f)
                    val r = RectF(x, h * .32f, x + w * .41f, h * .64f)
                    rects["AVATAR_$name"] = r
                    art.panel(c, r, w, selectedAvatar == name)
                    art.guardian(c, name, r.centerX(), h * .435f, w * .135f, now, selectedAvatar == name)
                    art.label(c, name, r.centerX(), h * .555f, w * .052f, GothicArt.IVORY, heading = true)
                    art.label(c, note, r.centerX(), h * .585f, w * .030f, GothicArt.MUTED, r.width() * .9f)
                    art.label(c, if (selectedAvatar == name) "SELECTED" else "SELECT", r.centerX(), h * .62f, w * .028f, GothicArt.GOLD, bold = true)
                }
                item("BACK", "BACK TO HOME", back, 3, size = .034f)
                if (openingDetail >= 0) drawOpeningDetail(c, w, h)
            }
            else -> {
                heading("SETTINGS", "CHANGES ARE SAVED AUTOMATICALLY")
                listOf(
                    "DIFFICULTY" to "LEVEL  •  ${listOf("EASY", "NORMAL", "HARD")[difficulty]}",
                    "VOICE" to "OPENING VOICE  •  ${if (voiceAnnouncements) "ON" else "OFF"}",
                    "MUSIC" to "MUSIC  •  ${if (musicEnabled) "ON" else "OFF"}",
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
        val landed = SystemClock.uptimeMillis()
        pendingBanner?.let { it.since = landed; banner = it }
        pendingBanner = null
        when {
            impactKind == "PROMOTION" -> sounds.play("promotion")
            impactKind == "CASTLE" -> sounds.play("castle")
            capturedPiece == ' ' -> sounds.play("move")
        }
        if (inCheckNow()) sounds.play("check") else if (banner?.since == landed) sounds.play("banner")
        if (capturedPiece != ' ') {
            val points = ChessTactics.points(capturedPiece)
            floating.add(Floating(if (recapture) "RECAPTURE +$points" else "+$points", move.to, if (capturedPiece.isUpperCase()) GothicArt.FLAME else GothicArt.GLOW, landed))
            sounds.play(if (recapture) "recapture" else "capture")
            if (recapture) { slashSquare = move.to; slashSince = landed }
        }
        val cell = boardRect.width() / 8f
        val x = boardRect.left + (move.to % 8 + .5f) * cell
        val y = boardRect.top + (move.to / 8 + .5f) * cell
        if (capturedPiece != ' ') {
            val shards = if (capturedPiece.isUpperCase()) intArrayOf(0xfffff6e0.toInt(), 0xffe6c593.toInt(), 0xff8f6236.toInt())
                else intArrayOf(0xff3d3535.toInt(), 0xff857a78.toInt(), GothicArt.GOLD)
            val heavy = capturedPiece.lowercaseChar() in "qr"
            val cx = boardRect.left + (capturedSquare % 8 + .5f) * cell
            val cy = boardRect.top + (capturedSquare / 8 + .5f) * cell
            fx.burst(cx, cy, cell, shards, if (heavy) 34 else 20, Effects.Kind.SHARD, if (heavy) 5f else 3.6f, 7f)
            fx.burst(cx, cy, cell, intArrayOf(GothicArt.FLAME, GothicArt.GLOW), 12, Effects.Kind.GLOW, 3f)
            shakeStart = SystemClock.uptimeMillis()
            shakePower = cell * if (heavy) .12f else .05f
            capturedPiece = ' '
        }
        when (impactKind) {
            "PROMOTION" -> fx.burst(x, y, cell, intArrayOf(GothicArt.GLOW, GothicArt.IVORY), 36, Effects.Kind.STAR, 4f)
            "CASTLE" -> fx.burst(x, y, cell, intArrayOf(GothicArt.GOLD, GothicArt.IVORY), 18, Effects.Kind.STAR, 3f)
            "" -> { fx.burst(x, y + cell * .35f, cell, intArrayOf(GothicArt.IVORY), 6, Effects.Kind.GLOW, 1.1f); return }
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
        banner = null; pendingBanner = null
        floating.clear()
        slashSince = -10_000L; openingSince = -10_000L
        hintMove = null; promotionMove = null
        unlockShown = null; unlockBurst = false
        comment = ""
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
        stopMoveEffects()
        screen = "HOME"
        selected = -1
        targets = emptyList()
        if (!gameFinished && pos.white) message = statusMessage(pos)
        startAvatarIntro()
        invalidate()
    }

    /** Returns false when the app itself should handle Back (already on the home screen). */
    fun handleBack(): Boolean {
        if (screen == "HOME" || screen == "SPLASH") return false
        if (openingDetail >= 0) { openingDetail = -1; invalidate(); return true }
        if (promotionMove != null) { promotionMove = null; selected = -1; targets = emptyList(); invalidate(); return true }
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
        val previous = history.getOrNull(history.lastIndex - 1)
        recapture = lastCapture && previous != null && lastMove?.to == move.to && previous.board[move.to] != ' '
        val taken = if (!lastCapture) ' ' else if (pos.board[move.to] != ' ') pos.board[move.to] else 'p'
        val mine = pos.white
        startMoveAnimation(move, shown)
        pos = ChessRules.apply(pos, move)
        lastMove = move
        history.add(pos.copyDeep())
        announceOpeningIfNew()
        selected = -1
        targets = emptyList()
        message = statusMessage(pos)
        hintMove = null
        val tactic = ChessTactics.name(move, pos)
        val color = if (mine) GothicArt.GOLD else GothicArt.FLAME
        val who = if (mine) GothicArt.PLAYER else selectedAvatar
        val author = if (mine) "YOUR MOVE" else "$selectedAvatar STRIKES"
        pendingBanner = when {
            message.startsWith("CHECKMATE") -> Banner("CHECKMATE", if (mine) "THE KING HAS FALLEN" else "$selectedAvatar WINS", if (mine) GothicArt.GLOW else GothicArt.FLAME, who)
            gameFinished -> null
            tactic != null -> Banner(tactic, author, color, who)
            message.startsWith("CHECK") -> Banner("CHECK", author, color, who)
            else -> null
        }
        comment = when {
            gameFinished -> ""
            tactic != null -> if (mine) "Clever. I did not see that." else if (tactic == "FORK") "Two threats, one move." else "Did you see it coming?"
            inCheckNow() -> if (mine) "My king feels the cold." else "Guard your king."
            recapture -> if (mine) "An even trade, then." else "I take back what is mine."
            taken != ' ' && ChessTactics.points(taken) >= 5 -> if (mine) "That one will hurt." else "A great piece falls."
            taken != ' ' -> if (mine) "You take, I remember." else "One less on your side."
            else -> ""
        }
        saveGame()
        invalidate()
    }

    private fun scheduleAiTurn() {
        cancelPendingAiTurn()
        if (gameFinished || pos.white) return
        val task = Runnable {
            aiTurnRunnable = null
            val book = Openings.reply(playedMoves, unlockedOpenings)?.let { name -> ChessRules.legal(pos).firstOrNull { ChessRules.uci(it) == name } }
            if (book != null) playMove(book) else requestMove { playMove(it) }
        }
        aiTurnRunnable = task
        // Leave time for the player's own effects before the reply starts.
        postDelayed(task, if (unlockShown != null) UNLOCK_TIME + 500L else if (pendingBanner != null) 1450L else if (capturedPiece != ' ') 750L else 400L)
    }

    private fun openingName(): String = Openings.find(playedMoves)?.name.orEmpty()

}
private object AppContextHolder { lateinit var context: android.content.Context }
