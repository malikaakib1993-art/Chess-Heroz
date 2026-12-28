package com.chessheroz.offline

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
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
import kotlin.random.Random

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
    companion object { private const val TITLE = "OBSIDIAN GAMBIT"; private const val SPLASH_TIME = 3000L; private const val BANNER_TIME = 1150L; private const val POPUP_TIME = 2700L; private const val UNLOCK_TIME = 3000L; private const val PAGE_SIZE = 10; private const val INTRO_WAIT = 3300L; /** Kept back from engines, so that a busy phone does not cost them the game on time. */
        private const val ENGINE_MARGIN = 300L; private const val ENGINE_GRACE = 400L; private const val MATCH_PRIZE = 20; private const val TITLE_PRIZE = 25 }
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
    private var lastMoveAt = 0L
    private var lastCapture = false
    private var screen = "SPLASH"
    private var homeRects = emptyMap<String, RectF>()
    private var boardTheme = 0
    private var voiceAnnouncements = true
    private var soundEffects = true
    private var musicEnabled = true
    private var coordinatesEnabled = true
    private var moveTrailsEnabled = true
    private var resultSounded = false
    private var collectionTab = "BOARDS"
    private var selectedAvatar = GothicArt.QUEEN
    private val boardPalettes = listOf(
        0xffbd8958.toInt() to 0xff321711.toInt(),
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
    @Volatile private var activeSearch: Any? = null
    private var stopSearch: () -> Unit = {}
    private val engineDirectory = context.applicationInfo.nativeLibraryDir.orEmpty()
    private val installedEngines = Engines.installed(engineDirectory)
    /** Running engine programs; never more than the two that play. */
    private val engines = HashMap<String, UciEngine>()
    private var whiteId = Engines.YOU
    private var blackId = GothicArt.QUEEN
    /** Engine picked by the player, or empty for the selected ruler. */
    private var opponent = ""
    private val clock = ChessClock()
    private var clockEnabled = true
    /** Winner of the finished game, or empty for a draw. */
    private var winnerId = ""
    private var tournament: Tournament? = null
    private var tournamentMatch: Match? = null
    private var openingLine = emptyList<String>()
    private var watchSpeed = 1
    private var setupCup = true
    private var setupSize = 8
    private var setupJoin = true
    private var prize = 0
    private var failedEngine = ""
    private var visible = true
    private val clockStart = Runnable {
        if (visible && screen == "BOARD" && !gameFinished && human(pos.white) && !clock.running) { clock.run(pos.white, SystemClock.uptimeMillis()); invalidate() }
    }
    private val timed get() = clockEnabled || tournamentMatch != null
    private val watching get() = whiteId != Engines.YOU && blackId != Engines.YOU
    /** The board is turned round when the player has Black. */
    private val flipped get() = blackId == Engines.YOU
    private val topId get() = if (flipped) whiteId else blackId
    private val bottomId get() = if (flipped) blackId else whiteId
    private fun idOf(white: Boolean) = if (white) whiteId else blackId
    private fun human(white: Boolean) = idOf(white) == Engines.YOU
    private fun title(id: String) = Engines.title(id)
    private fun chosenOpponent() = opponent.ifEmpty { selectedAvatar }
    init {
        boardTheme = preferences.getInt("board_theme", 3).coerceIn(0, boardPalettes.lastIndex)
        difficulty = preferences.getInt("difficulty", 1).coerceIn(0, 2)
        voiceAnnouncements = preferences.getBoolean("voice_announcements", true)
        soundEffects = preferences.getBoolean("sound_effects", true)
        musicEnabled = preferences.getBoolean("music", true)
        coordinatesEnabled = preferences.getBoolean("board_coordinates", true)
        moveTrailsEnabled = preferences.getBoolean("move_trails", true)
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
        opponent = preferences.getString("opponent", "").orEmpty().takeIf { it in installedEngines }.orEmpty()
        clockEnabled = preferences.getBoolean("match_clock", true)
        watchSpeed = preferences.getInt("watch_speed", 1).coerceIn(1, 30)
        // An update can drop an engine; a tournament that needs it cannot go on.
        tournament = Tournament.load(preferences.getString("tournament", "").orEmpty())?.takeIf { cup -> cup.players.all { Engines.find(it) == null || it in installedEngines } }
        blackId = chosenOpponent()
        history.add(pos.copyDeep())
        restoreSavedGame()
        speech = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                speech.language = Locale.US
                // A slightly brighter, quicker delivery gives opening calls an anime-style announcer feel.
                speech.setPitch(1.18f)
                speech.setSpeechRate(.92f)
                val englishVoice = speech.voices
                    ?.filter { it.locale.language == "en" && !it.isNetworkConnectionRequired }
                    ?.maxByOrNull { it.quality }
                    ?: speech.voices?.firstOrNull { it.locale.language == "en" }
                if (englishVoice != null) {
                    speech.voice = englishVoice
                    speechReady = true
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(frameTick)
        cancelPendingAiTurn()
        closeEngines()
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
        comment = if (!watching && Engines.find(topId) == null) "Kneel, or take my crown." else ""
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
    fun onHidden() {
        sounds.pause()
        visible = false
        // Engines must not run, and time must not pass, while the game cannot be seen.
        cancelPendingAiTurn()
        clock.stop(SystemClock.uptimeMillis())
        saveGame()
        closeEngines()
    }
    fun onShown() {
        sounds.resume()
        visible = true
        if (screen == "BOARD" && !gameFinished) scheduleAiTurn()
        invalidate()
    }

    private fun savePreferences() {
        preferences.edit()
            .putInt("board_theme", boardTheme)
            .putInt("difficulty", difficulty)
            .putBoolean("voice_announcements", voiceAnnouncements)
            .putBoolean("sound_effects", soundEffects)
            .putBoolean("music", musicEnabled)
            .putBoolean("board_coordinates", coordinatesEnabled)
            .putBoolean("move_trails", moveTrailsEnabled)
            .putInt("crowns", crowns)
            .putString("unlocked_openings", unlockedOpenings.joinToString("|"))
            .putString("owned_boards", ownedBoards.sorted().joinToString(","))
            .putString("selected_avatar", selectedAvatar)
            .putString("opponent", opponent)
            .putBoolean("match_clock", clockEnabled)
            .putInt("watch_speed", watchSpeed)
            .putString("tournament", tournament?.save().orEmpty())
            .apply()
    }

    private fun announceOpeningIfNew() {
        val name = openingName()
        if (name.isNotEmpty() && name != announcedOpening) {
            announcedOpening = name
            val opening = Openings.find(playedMoves)
            if (opening != null && !watching && unlockedOpenings.add(name)) {
                crowns += opening.reward
                savePreferences()
                unlockShown = opening
                unlockSince = SystemClock.uptimeMillis() + 450L
                unlockBurst = false
            } else {
                openingPopup = name
                openingSince = SystemClock.uptimeMillis() + 350L
            }
            // Every recognised opening gets its own cinematic pulse, not only first-time unlocks.
            sounds.play("banner", .9f)
            fx.burst(width * .5f, boardRect.centerY(), width * .16f,
                intArrayOf(GothicArt.GLOW, GothicArt.GOLD, GothicArt.IVORY), 34,
                Effects.Kind.STAR, 4.2f, 2.8f)
            if (voiceAnnouncements && speechReady) {
                val callout = name.lowercase().replaceFirstChar { it.uppercase() } + "!"
                speech.speak(callout, TextToSpeech.QUEUE_FLUSH, null, "opening-$name")
            }
        }
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val now = SystemClock.uptimeMillis()
        if (screen != shownScreen) { shownScreen = screen; screenSince = now }
        if (screen == "SPLASH" && now - screenSince > SPLASH_TIME) { screen = "HOME"; shownScreen = screen; screenSince = now; startAvatarIntro() }
        if (screen == "BOARD" && !gameFinished) clock.fallen(if (human(pos.white)) now else now - ENGINE_GRACE)?.let { flagFell(it) }
        if (screen == "SPLASH") drawSplash(c, w, h, now) else if (screen == "BOARD") drawBoardScreen(c, w, h, now) else drawMenuScreen(c, w, h, now)
        val musicPhase = if (screen == "BOARD") MatchMusicDirector.phase(
            ply = playedMoves.size,
            hasRecognizedOpening = openingName().isNotEmpty(),
            inCheck = inCheckNow(),
            nonKingPieces = pos.board.count { it != ' ' && it.lowercaseChar() != 'k' },
            lowClock = timed && clock.left(pos.white, now) <= 12_000L,
            finished = gameFinished
        ) else MatchMusicDirector.Phase.MENU
        val musicTrack = when (musicPhase) {
            MatchMusicDirector.Phase.MENU -> R.raw.music_home
            MatchMusicDirector.Phase.RESULT -> 0
            else -> R.raw.music_match
        }
        sounds.music(musicTrack, MatchMusicDirector.gain(musicPhase))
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
            gameFinished || isThinking() || inCheckNow() || now - selectedAt < 250L ||
                (selected >= 0 && targets.isNotEmpty() && ChessBoardPresentation.selectionAnimating(now, selectedAt)) ||
                now - shakeStart < 350L -> 33L
            // Wake up when the clock shows the next second, or the next tenth near the end.
            clock.running -> clock.left(pos.white, now).let { left -> (if (left < 10_000L) 100L else left % 1000L + 1L) / clock.speed + 1L }
            else -> 0L
        }
        if (delay > 0L) postDelayed(frameTick, delay)
    }

    private fun isThinking() = !gameFinished && (activeSearch != null || aiTurnRunnable != null)
    private fun inCheckNow() = message.startsWith("CHECK")
    private fun isPressed(r: RectF) = r.contains(pressX, pressY)

    private fun drawBoardScreen(c: Canvas, w: Float, h: Float, now: Long) {
        // A living painted arena: slow ember drift and breathing crimson light keep the match cinematic.
        art.background(c, width, height, now, .13f, true, GothicArt.Scene.MATCH)
        val size = min(w * .89f, h - w * .76f).coerceAtLeast(w * .5f)
        val offset = ((h - size - w * .76f) / 2f).coerceAtLeast(0f)

        // Opponent strip: the ruler looms behind the board, a framed portrait shows the name
        val card = RectF(w * .04f, offset + w * .045f, w * .96f, offset + w * .215f)
        c.save()
        c.clipRect(0f, 0f, w, card.bottom + w * .062f)
        art.figure(c, topId, w * .56f, card.bottom + w * .062f - w * .375f, w * .50f, now, isThinking())
        c.restore()
        val rivalTurn = idOf(pos.white) == topId && !gameFinished
        val rivalPlate = RectF(w * .12f, card.top + w * .015f, w * .69f, card.bottom - w * .010f)
        if (rivalTurn) {
            bg.style = Paint.Style.FILL
            bg.color = withAlpha(GothicArt.GLOW, .12f)
            c.drawRoundRect(rivalPlate.left - w * .014f, rivalPlate.top - w * .014f,
                rivalPlate.right + w * .014f, rivalPlate.bottom + w * .014f, w * .03f, w * .03f, bg)
            val pulse = .55f + .45f * kotlin.math.sin(now / 360.0).toFloat()
            bg.style = Paint.Style.STROKE
            bg.strokeWidth = w * .0025f
            bg.color = withAlpha(GothicArt.GOLD, .25f + .35f * pulse)
            c.drawRoundRect(rivalPlate.left - w * .008f, rivalPlate.top - w * .008f,
                rivalPlate.right + w * .008f, rivalPlate.bottom + w * .008f, w * .025f, w * .025f, bg)
            bg.style = Paint.Style.FILL
        }
        art.panel(c, rivalPlate, w, active = rivalTurn)
        art.guardian(c, topId, w * .12f, card.centerY(), w * .080f, now, isThinking() && idOf(pos.white) == topId)
        val textLeft = w * .235f
        val textWidth = w * .40f
        art.label(c, title(topId), textLeft, card.top + w * .062f, w * .044f, GothicArt.GLOW, textWidth * .66f, heading = true, left = true, metal = true)
        if (!watching && !(isThinking() && Engines.find(topId) != null)) for (i in 0..difficulty) art.gem(c, textLeft + min(art.width(title(topId), w * .044f), textWidth * .66f) + w * (.026f + i * .024f), card.top + w * .048f, w * .009f)
        if (message != typedMessage) { typedMessage = message; typedSince = now }
        art.label(c, (if (hurried()) message else message.take(((now - typedSince) / 22L).toInt() + 1)), textLeft, card.top + w * .100f, w * .029f, if (inCheckNow()) GothicArt.FLAME else GothicArt.IVORY, textWidth, bold = true, left = true)
        val opening = openingName()
        val searched = if (isThinking()) engines[idOf(pos.white)]?.info.orEmpty() else ""
        val footer = if (comment.isNotEmpty()) "“$comment”" else searched.ifEmpty { opening }
        if (footer.isNotEmpty()) art.label(c, footer, textLeft, card.top + w * .137f, w * .027f, GothicArt.MUTED, textWidth, left = true)
        // Keep the opening visible even while the engine reports depth or a ruler speaks.
        if (opening.isNotEmpty() && footer != opening) {
            art.label(c, opening, textLeft, card.top + w * .166f, w * .025f, GothicArt.GOLD, textWidth, left = true, bold = true)
        }
        if (isThinking()) for (dot in 0..2) {
            val lift = kotlin.math.sin(now / 160.0 - dot * .9).toFloat()
            bg.color = withAlpha(GothicArt.GOLD, .55f + .45f * lift)
            c.drawCircle(w * .600f + dot * w * .024f, card.top + w * .050f - lift * w * .010f, w * .008f, bg)
        }

        val left = (w - size) / 2f
        val boardTop = card.bottom + w * .085f
        boardRect = RectF(left, boardTop, left + size, boardTop + size)
        val cell = size / 8f
        drawCaptured(c, !flipped, left, card.bottom + w * .028f, w, w * .66f)
        // Player strip, lit while it is the player's turn
        val strip = boardRect.bottom + w * .045f + offset * .25f
        val plate = RectF(w * .12f, strip + w * .020f, w * .96f, strip + w * .125f)
        val myTurn = idOf(pos.white) == bottomId && !gameFinished
        if (myTurn) {
            val pulse = .55f + .45f * kotlin.math.sin(now / 360.0).toFloat()
            bg.style = Paint.Style.FILL
            bg.color = withAlpha(GothicArt.GLOW, .10f + .06f * pulse)
            c.drawRoundRect(plate.left - w * .014f, plate.top - w * .014f, plate.right + w * .014f, plate.bottom + w * .014f, w * .03f, w * .03f, bg)
            bg.style = Paint.Style.STROKE
            bg.strokeWidth = w * .0025f
            bg.color = withAlpha(GothicArt.GOLD, .25f + .35f * pulse)
            c.drawRoundRect(plate.left - w * .008f, plate.top - w * .008f, plate.right + w * .008f, plate.bottom + w * .008f, w * .025f, w * .025f, bg)
            bg.style = Paint.Style.FILL
        }
        art.panel(c, plate, w)
        art.guardian(c, bottomId, w * .115f, plate.centerY(), w * .064f, now, watching && myTurn && isThinking())
        val nameWidth = min(art.width(title(bottomId), w * .042f), w * .22f)
        art.label(c, title(bottomId), w * .212f, plate.centerY() + w * .014f, w * .042f, GothicArt.GLOW, w * .22f, heading = true, left = true, metal = true)
        val showClock = timed
        drawCaptured(c, flipped, w * .212f + nameWidth + w * .02f, plate.centerY() - w * .004f, w, w * (if (showClock) .50f else .66f) - nameWidth)
        if (showClock) {
            drawClock(c, RectF(plate.right - w * .185f, plate.centerY() - w * .036f, plate.right - w * .015f, plate.centerY() + w * .036f), bottomId == whiteId, w, now)
            drawClock(c, RectF(w * .775f, card.bottom - w * .008f, w * .945f, card.bottom + w * .058f), topId == whiteId, w, now)
        } else art.piece(c, plate.right - w * .055f, plate.centerY() - w * .003f, w * .034f, if (flipped) 'p' else 'P', if (myTurn) 1f else .35f)

        c.save()
        val shake = 1f - (now - shakeStart) / 320f
        if (shake > 0f) c.translate(kotlin.math.sin(now / 14.0).toFloat() * shakePower * shake, kotlin.math.cos(now / 11.0).toFloat() * shakePower * shake)
        art.boardFrame(c, boardRect, w)
        fun squareX(i: Int) = left + (seen(i) % 8 + .5f) * cell
        fun squareY(i: Int) = boardTop + (seen(i) / 8 + .5f) * cell
        val moving = if (moveProgress < 1f) animatedMove else null
        val rook = if (moving != null) animatedRook else null
        art.board(c, left, boardTop, size, boardPalettes[boardTheme])
        for (i in 0..63) {
            val x = squareX(i) - cell / 2f; val y = squareY(i) - cell / 2f
            if (lastMove?.from == i || lastMove?.to == i) { bg.color = withAlpha(GothicArt.GLOW, .38f); c.drawRect(x, y, x + cell, y + cell, bg) }
            if (selected == i) { bg.color = withAlpha(GothicArt.GLOW, .72f); c.drawRect(x, y, x + cell, y + cell, bg) }
        }
        // A restrained directional trace makes the previous move immediately legible.
        val previousMove = lastMove
        val arrowAge = now - lastMoveAt
        if (moveTrailsEnabled && previousMove != null && selected < 0 && moving == null && arrowAge in 0L..8_000L) {
            val alpha = ChessBoardPresentation.lastMoveArrowAlpha(arrowAge)
            val sx = squareX(previousMove.from); val sy = squareY(previousMove.from)
            val ex = squareX(previousMove.to); val ey = squareY(previousMove.to)
            val angle = kotlin.math.atan2(ey - sy, ex - sx)
            val head = cell * .19f
            bg.style = Paint.Style.STROKE
            bg.strokeCap = Paint.Cap.ROUND
            bg.strokeWidth = cell * .035f
            bg.color = withAlpha(GothicArt.GOLD, alpha)
            c.drawLine(sx, sy, ex, ey, bg)
            bg.style = Paint.Style.FILL
            val backX = ex - kotlin.math.cos(angle).toFloat() * head
            val backY = ey - kotlin.math.sin(angle).toFloat() * head
            val wing = head * .62f
            c.drawPath(Path().apply {
                moveTo(ex, ey)
                lineTo(backX + kotlin.math.sin(angle).toFloat() * wing, backY - kotlin.math.cos(angle).toFloat() * wing)
                lineTo(backX - kotlin.math.sin(angle).toFloat() * wing, backY + kotlin.math.cos(angle).toFloat() * wing)
                close()
            }, bg)
        }
        if (coordinatesEnabled) {
            for (i in 0..7) {
                // The left column starts on a light square, the bottom row on a dark one.
                fun shade(light: Boolean) = withAlpha(if (light) boardPalettes[boardTheme].second else boardPalettes[boardTheme].first, .95f)
                art.label(c, ('a' + if (flipped) 7 - i else i).toString(), left + (i + .90f) * cell, boardRect.bottom - cell * .06f, cell * .18f, shade(i % 2 == 1), bold = true)
                art.label(c, (if (flipped) i + 1 else 8 - i).toString(), left + cell * .10f, boardTop + (i + .20f) * cell, cell * .18f, shade(i % 2 == 0), bold = true)
            }
        }
        val king = if (inCheckNow()) pos.board.indexOf(if (pos.white) 'K' else 'k') else -1
        if (king >= 0) {
            val pulse = .5f + .5f * kotlin.math.sin(now / 170.0).toFloat()
            bg.alpha = 255; bg.shader = RadialGradient(squareX(king), squareY(king), cell * .72f,
                intArrayOf(withAlpha(GothicArt.FLAME, .55f + .4f * pulse), withAlpha(GothicArt.FLAME, 0f)), null, Shader.TileMode.CLAMP)
            c.drawCircle(squareX(king), squareY(king), cell * .72f, bg)
            bg.shader = null
        }
        for (i in 0..63) {
            val p = pos.board[i]
            if (p == ' ' || i == moving?.to || i == rook?.to) continue
            val lift = if (i == selected) easeOut((now - selectedAt) / 160f) * cell * .07f else 0f
            val fall = easeOut((now - introSince - 1550L - (seen(i) % 8) * 45L - (seen(i) / 8) * 20L) / 300f)
            art.piece(c, squareX(i), squareY(i) - lift - (1f - fall) * cell * 2.2f, cell * .42f, p, fall)
        }
        if (selected >= 0) {
            bg.style = Paint.Style.STROKE; bg.strokeWidth = cell * .035f
            val pulse = ChessBoardPresentation.markerScale(now, selectedAt)
            bg.color = withAlpha(GothicArt.GLOW, .30f)
            c.drawCircle(squareX(selected), squareY(selected), cell * .49f * pulse, bg)
            bg.color = withAlpha(GothicArt.GLOW, .9f)
            c.drawCircle(squareX(selected), squareY(selected), cell * (.38f + .10f * easeOut((now - selectedAt) / 220f)) * pulse, bg)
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
            val isEnPassantCapture = targets.any { move ->
                ChessBoardPresentation.isEnPassantCaptureTarget(pos.board, pos.ep, move, i)
            }
            val isCaptureTarget = pos.board[i] != ' ' || isEnPassantCapture
            if (!isCaptureTarget) {
                val markerPulse = ChessBoardPresentation.markerScale(now, selectedAt)
                bg.color = withAlpha(GothicArt.INK, .48f); c.drawCircle(squareX(i), squareY(i), cell * .19f * pop * markerPulse, bg)
                bg.style = Paint.Style.STROKE; bg.strokeWidth = cell * .025f
                bg.color = withAlpha(GothicArt.GOLD, .72f); c.drawCircle(squareX(i), squareY(i), cell * .145f * pop * markerPulse, bg)
                bg.style = Paint.Style.FILL
                bg.color = withAlpha(GothicArt.GOLD, .82f); c.drawCircle(squareX(i), squareY(i), cell * .045f * pop, bg)
            } else {
                bg.style = Paint.Style.STROKE; bg.strokeWidth = cell * .06f
                bg.color = if (isEnPassantCapture) GothicArt.GOLD else GothicArt.FLAME
                c.drawCircle(squareX(i), squareY(i), cell * .46f * pop, bg)
                bg.style = Paint.Style.FILL
            }
        }
        if (moving != null) {
            val t = easeOut(moveProgress)
            if (capturedPiece != ' ') {
                // The captured man fades as the moving piece reaches its square, avoiding a
                // full-strength overlap that makes captures look like two pieces merge.
                val captureFade = 1f - easeOut(moveProgress)
                if (captureFade > .01f) art.piece(
                    c, squareX(capturedSquare), squareY(capturedSquare),
                    cell * (.42f * (.92f + .08f * captureFade)), capturedPiece, captureFade
                )
            }
            rook?.let { castleRook ->
                // Let the king lead slightly, then slide the rook into its castled square.
                // A short trailing echo and a restrained hop make both pieces read as one move.
                val rookT = easeOut(((moveProgress - .08f) / .84f).coerceIn(0f, 1f))
                for (ghost in 2 downTo 0) {
                    val g = (rookT - ghost * .12f).coerceAtLeast(0f)
                    val x = squareX(castleRook.from) + (squareX(castleRook.to) - squareX(castleRook.from)) * g
                    val hop = kotlin.math.sin(g * Math.PI).toFloat() * cell * .12f
                    val alpha = if (ghost == 0) 1f else .16f - ghost * .035f
                    art.piece(c, x, squareY(castleRook.from) - hop, cell * .42f, pos.board[castleRook.to], alpha)
                }
            }
            val isPromotion = moving.promotion != ' '
            val promotionBlend = if (isPromotion) easeOut(((moveProgress - .68f) / .32f).coerceIn(0f, 1f)) else 0f
            for (ghost in 3 downTo 0) {
                val g = (t - ghost * .10f).coerceAtLeast(0f)
                val hop = kotlin.math.sin(g * Math.PI).toFloat() * cell * .28f
                val trailAlpha = if (ghost == 0) 1f - promotionBlend else (.26f - ghost * .06f) * (1f - promotionBlend)
                art.piece(c, squareX(moving.from) + (squareX(moving.to) - squareX(moving.from)) * g,
                    squareY(moving.from) + (squareY(moving.to) - squareY(moving.from)) * g - hop, cell * .42f, animatedPiece, trailAlpha)
            }
            if (isPromotion && promotionBlend > .01f) {
                // Reveal the promoted piece as the pawn reaches the last rank, rather than
                // making the new piece pop into existence after the movement animation.
                val promotedPiece = pos.board[moving.to]
                art.piece(c, squareX(moving.to), squareY(moving.to),
                    cell * (.42f * (.82f + .18f * promotionBlend)), promotedPiece, promotionBlend)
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
        val controls = when {
            watching -> listOf("SPEED" to "SPEED", "HOME" to "HOME")
            tournamentMatch != null -> listOf("CLAIM" to "EQUAL", "RESIGN" to "DRAW", "HOME" to "HOME")
            else -> listOf("UNDO" to "UNDO", "HINT" to "HINT", "CLAIM" to "DRAW", "NEW GAME" to "NEW", "LEVEL" to "LEVEL$difficulty", "HOME" to "HOME")
        }
        val rects = mutableMapOf<String, RectF>()
        val slot = w * .92f / 6f
        val controlLeft = (w - slot * controls.size) / 2f
        val controlTop = (plate.bottom + w * .035f).coerceAtLeast(h - w * .21f - offset * .45f)
        controls.forEachIndexed { index, (name, icon) ->
            val r = RectF(controlLeft + index * slot + slot * .06f, controlTop, controlLeft + (index + 1) * slot - slot * .06f, controlTop + w * .172f)
            rects[name] = r
            val caption = when (name) { "LEVEL" -> listOf("EASY", "NORMAL", "HARD")[difficulty]; "CLAIM" -> "DRAW"; "SPEED" -> "SPEED ×${clock.speed}"; "NEW GAME" -> "NEW"; else -> name }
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
        val show = minOf(easeOut(age / 320f), easeOut((POPUP_TIME - age) / 420f))
        val pulse = 1f + kotlin.math.sin(age / 105.0).toFloat() * .018f * show
        val cx = w * .5f
        val cy = if (boardRect.height() > 0f) boardRect.centerY() else height * .5f
        val panel = RectF(w * .055f, cy - w * .17f, w * .945f, cy + w * .17f)
        bg.style = Paint.Style.FILL
        bg.color = withAlpha(GothicArt.INK, .48f * show)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bg)
        // Rotating golden rays make the recognition feel like a short opening-title sequence.
        for (ray in 0 until 16) {
            val angle = Math.toRadians(ray * 22.5 + age * .035)
            val inner = w * .12f
            val outer = w * (.48f + .035f * kotlin.math.sin(age / 130.0 + ray).toFloat())
            val path = Path().apply {
                moveTo(cx + kotlin.math.cos(angle).toFloat() * inner, cy + kotlin.math.sin(angle).toFloat() * inner)
                lineTo(cx + kotlin.math.cos(angle - .035).toFloat() * outer, cy + kotlin.math.sin(angle - .035).toFloat() * outer)
                lineTo(cx + kotlin.math.cos(angle + .035).toFloat() * outer, cy + kotlin.math.sin(angle + .035).toFloat() * outer)
                close()
            }
            bg.color = withAlpha(GothicArt.GOLD, .10f * show)
            c.drawPath(path, bg)
        }
        c.save()
        c.scale(pulse * show.coerceAtLeast(.02f), pulse * show.coerceAtLeast(.02f), cx, cy)
        art.panel(c, panel, w, active = true, solid = true)
        art.label(c, "OPENING RECOGNIZED", cx, cy - w * .082f, w * .030f, GothicArt.GOLD, heading = true)
        art.label(c, openingPopup, cx, cy + w * .005f, w * .057f, GothicArt.GLOW, w * .82f, heading = true, metal = true)
        val notation = Openings.find(playedMoves)?.let { Openings.notation(it) }.orEmpty()
        if (notation.isNotEmpty()) art.label(c, notation, cx, cy + w * .090f, w * .023f, GothicArt.IVORY, w * .80f)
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
            bg.alpha = 255; bg.shader = RadialGradient(r.centerX(), r.centerY() - w * .02f, w * .11f, intArrayOf(withAlpha(GothicArt.GLOW, .45f), withAlpha(GothicArt.GLOW, 0f)), null, Shader.TileMode.CLAMP)
            c.drawCircle(r.centerX(), r.centerY() - w * .02f, w * .11f, bg)
            bg.shader = null
            val bob = kotlin.math.sin(now / 260.0 + index * .9).toFloat() * w * .008f
            art.piece(c, r.centerX(), r.centerY() - w * .02f + bob, w * .066f, if (pos.white) piece else piece.lowercaseChar())
            art.label(c, name, r.centerX(), r.bottom - w * .025f, w * .027f, GothicArt.IVORY, bold = true)
            c.restore()
        }
        art.label(c, "TAP OUTSIDE TO CANCEL", w / 2f, cy + w * .22f, w * .028f, GothicArt.MUTED)
        promotionRects = rects
    }

    /** Pieces missing from the board; promotions are discounted so pawns are not counted twice. */
    private fun drawCaptured(c: Canvas, white: Boolean, left: Float, y: Float, w: Float, room: Float) {
        val start = mapOf('q' to 1, 'r' to 2, 'b' to 2, 'n' to 2, 'p' to 8)
        val present = start.keys.associateWith { kind -> pos.board.count { it == if (white) kind.uppercaseChar() else kind } }
        val promoted = start.entries.sumOf { (kind, count) -> if (kind == 'p') 0 else (present.getValue(kind) - count).coerceAtLeast(0) }
        var x = left + w * .022f
        val missing = start.mapValues { (kind, count) -> (count - present.getValue(kind) - if (kind == 'p') promoted else 0).coerceAtLeast(0) }
        val full = missing.values.sum() * .040f + missing.values.count { it > 0 } * .016f
        // Late in the game the pieces overlap a little instead of running into the clock.
        val squeeze = min(1f, room / (w * full).coerceAtLeast(1f))
        for ((kind, count) in missing) {
            repeat(count) { art.piece(c, x, y, w * .024f, if (white) kind.uppercaseChar() else kind); x += w * .040f * squeeze }
            if (count > 0) x += w * .016f * squeeze
        }
    }

    /** Board square as the player sees it: with Black at the bottom the board is turned round. */
    private fun seen(square: Int) = if (flipped) 63 - square else square

    private fun drawClock(c: Canvas, r: RectF, white: Boolean, w: Float, now: Long) {
        val left = clock.left(white, now)
        val active = clock.running && pos.white == white
        val low = left < 60_000L
        bg.style = Paint.Style.FILL
        bg.color = if (active) (if (low) 0xff7a1016.toInt() else 0xff4a2a10.toInt()) else 0xe6140a0c.toInt()
        c.drawRoundRect(r, w * .012f, w * .012f, bg)
        bg.style = Paint.Style.STROKE; bg.strokeWidth = w * .004f
        bg.color = if (active) GothicArt.GLOW else withAlpha(GothicArt.GOLD, .45f)
        c.drawRoundRect(r, w * .012f, w * .012f, bg)
        bg.style = Paint.Style.FILL
        art.label(c, ChessClock.text(left), r.centerX(), r.centerY() + w * .016f, w * .044f, if (low) GothicArt.FLAME else if (active) GothicArt.IVORY else GothicArt.MUTED, r.width() * .86f, bold = true)
    }

    private fun drawImpact(c: Canvas, cell: Float, squareX: (Int) -> Float, squareY: (Int) -> Float) {
        val move = impactMove ?: return
        if (impactProgress >= 1f) return
        val x = squareX(move.to); val y = squareY(move.to)
        val fade = 1f - impactProgress
        val color = when (impactKind) { "CAPTURE" -> GothicArt.FLAME; "PROMOTION" -> GothicArt.GLOW; else -> GothicArt.GOLD }
        if (impactKind == "PROMOTION") {
            val half = cell * .42f * fade
            bg.alpha = 255; bg.shader = LinearGradient(x, y - cell * 3f, x, y + cell * .4f, intArrayOf(withAlpha(color, 0f), withAlpha(color, .75f * fade)), null, Shader.TileMode.CLAMP)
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
        val draw = winnerId.isEmpty()
        val won = winnerId == Engines.YOU || (watching && !draw)
        // A win on Hard, or a mate within twenty moves, earns the larger celebration.
        val grand = won && !watching && (difficulty == 2 || playedMoves.size <= 40)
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
        art.guardian(c, if (won) winnerId else topId, w / 2f, panel.top, w * .13f, now)
        val title = if (grand) "GRAND VICTORY" else if (watching && won) title(winnerId) else if (won) "VICTORY" else if (draw) "DRAW" else "DEFEAT"
        drawLetters(c, title, w, panel.top + w * .30f, w * .105f, accent, resultSince + 250L, 60L, now, panel.width() * .88f)
        art.label(c, message, w / 2f, panel.top + w * .385f, w * .034f, GothicArt.IVORY, panel.width() * .86f)
        art.label(c, "${(playedMoves.size + 1) / 2} MOVES PLAYED", w / 2f, panel.top + w * .445f, w * .028f, GothicArt.MUTED)
        val buttons = mutableMapOf<String, RectF>()
        if (prize > 0) { art.crown(c, w * .44f, panel.top + w * .485f, w * .022f); art.label(c, "+$prize", w * .52f, panel.top + w * .497f, w * .036f, GothicArt.IVORY, heading = true) }
        val next = tournament?.next
        listOf(if (tournamentMatch == null) "REMATCH" else if (next != null && watching && !human(next)) "NEXT MATCH" else "TOURNAMENT", "HOME").forEachIndexed { index, name ->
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
        art.figure(c, bottomId, -w * .26f - slide, top + h * (if (bottomId == Engines.YOU) .12f else .04f), figureWidth, now, flip = true)
        c.restore()
        c.save(); c.clipPath(half(false))
        art.figure(c, topId, w * 1.24f - figureWidth + slide, top, figureWidth, now)
        c.restore()
        bg.style = Paint.Style.FILL
        bg.alpha = 255; bg.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(withAlpha(GothicArt.GLOW, 0f), GothicArt.GLOW, withAlpha(GothicArt.GLOW, 0f)), null, Shader.TileMode.CLAMP)
        c.drawPath(Path().apply { moveTo(w * .597f, 0f); lineTo(w * .603f, 0f); lineTo(w * .403f, h); lineTo(w * .397f, h); close() }, bg)
        bg.alpha = 255; bg.shader = LinearGradient(0f, h * .56f, 0f, h * .745f, intArrayOf(withAlpha(GothicArt.INK, 0f), GothicArt.INK), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, h * .56f, w, h, bg)
        bg.shader = null
        val pop = 1f + (1f - enter) * 1.5f
        art.label(c, "VS", w / 2f, h * .50f, w * .20f * pop, GothicArt.GLOW, heading = true, metal = true)
        art.label(c, title(bottomId), w * .25f - slide, h * .80f, w * .085f, GothicArt.GLOW, w * .4f, heading = true, metal = true)
        art.label(c, title(topId), w * .74f + slide, h * .80f, w * .085f, GothicArt.GLOW, w * .4f, heading = true, metal = true)
        val event = tournamentMatch?.let { match -> tournament?.roundTitle(match.round) } ?: (listOf("EASY", "NORMAL", "HARD")[difficulty] + " MATCH")
        art.label(c, event + if (timed) "  •  10 MINUTES EACH" else "", w / 2f, h * .86f, w * .034f, GothicArt.IVORY, w * .9f, bold = true)
        if (!watching) {
            art.piece(c, w * .30f, h * .902f, w * .036f, if (flipped) 'k' else 'K')
            art.label(c, "YOU PLAY ${if (flipped) "BLACK" else "WHITE"}", w * .37f, h * .908f, w * .038f, GothicArt.GLOW, bold = true, left = true)
        }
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
            if (!human(pos.white) && activeSearch == null) scheduleAiTurn()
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
                    if (name.startsWith("RIVAL_")) {
                        val rival = name.removePrefix("RIVAL_")
                        if (Engines.find(rival) != null) opponent = rival else { opponent = ""; selectedAvatar = rival }
                        savePreferences()
                    }
                    if (name.startsWith("LICENCE_")) showLicence(name.removePrefix("LICENCE_"))
                    when (name) {
                        "PLAY NOW" -> startGame()
                        "CONTINUE" -> { screen = "BOARD"; clock.setSpeed(if (watching) watchSpeed else 1, SystemClock.uptimeMillis()); scheduleAiTurn() }
                        "PRACTICE" -> screen = "PRACTICE"
                        "PRACTICE_LEVEL_0" -> { difficulty = 0; savePreferences() }
                        "PRACTICE_LEVEL_1" -> { difficulty = 1; savePreferences() }
                        "PRACTICE_LEVEL_2" -> { difficulty = 2; savePreferences() }
                        "START_PRACTICE" -> startGame()
                        "TOURNAMENT" -> screen = "TOURNAMENT"
                        "SETUP_KIND" -> setupCup = !setupCup
                        "SETUP_SIZE" -> setupSize = when (setupSize) { 4 -> 8; 8 -> 99; else -> 4 }
                        "SETUP_MODE" -> setupJoin = !setupJoin
                        "SETUP_START" -> { tournament = Tournament.create(setupCup, tournamentField()); tournamentMatch = null; savePreferences() }
                        "NEXT_MATCH" -> startTournamentMatch()
                        "END_TOURNAMENT" -> endTournament()
                        "CREDITS" -> screen = "CREDITS"
                        "BACK_SETTINGS" -> screen = "SETTINGS"
                        "CLOCK" -> { clockEnabled = !clockEnabled; clock.stop(SystemClock.uptimeMillis()); savePreferences() }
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
                        "COORDINATES" -> { coordinatesEnabled = !coordinatesEnabled; savePreferences() }
                        "TRAILS" -> { moveTrailsEnabled = !moveTrailsEnabled; savePreferences() }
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
                        "REMATCH" -> startGame()
                        "NEXT MATCH" -> startTournamentMatch()
                        "TOURNAMENT" -> { goHome(); screen = "TOURNAMENT" }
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
                    val removed = ChessMoveRules.undoRemovalCount(history.map { human(it.white) })
                    repeat(removed) { history.removeAt(history.lastIndex) }
                    repeat(removed) { if (playedMoves.isNotEmpty()) playedMoves.removeAt(playedMoves.lastIndex) }
                    pos = history.last().copyDeep()
                    gameFinished = false
                    lastMove = null
                    lastMoveAt = 0L
                    lastCapture = false
                    announcedOpening = openingName()
                    message = turnMessage(pos.white)
                    selected = -1
                    targets = emptyList()
                    saveGame()
                    clock.stop(SystemClock.uptimeMillis())
                    // With Black, taking everything back means the computer opens again.
                    scheduleAiTurn()
                }
            }
            "NEW GAME" -> startGame()
            "RESIGN" -> { cancelPendingAiTurn(); finish(topId, "YOU RESIGNED  •  ${title(topId)} WINS") }
            "SPEED" -> { watchSpeed = when (watchSpeed) { 1 -> 10; 10 -> 30; else -> 1 }; clock.setSpeed(watchSpeed, SystemClock.uptimeMillis()); savePreferences(); restartSearch() }
            "HINT" -> {
                if (human(pos.white) && !gameFinished) {
                    cancelPendingAiTurn()
                    selected = -1
                    targets = emptyList()
                    message = "$selectedAvatar IS THINKING…"
                    requestMove(selectedAvatar) { best ->
                        selected = best.from
                        selectedAt = SystemClock.uptimeMillis()
                        targets = listOf(best)
                        hintMove = best
                        comment = "Follow the lights."
                        message = "$selectedAvatar'S ADVICE • TRY THE GOLDEN MOVE"
                    }
                }
            }
            "LEVEL" -> { difficulty = (difficulty + 1) % 3; savePreferences(); message = "${title(topId)} • " + listOf("EASY","NORMAL","HARD")[difficulty]; restartSearch() }
            "CLAIM" -> {
                val occurrences = history.count { ChessRules.positionKey(it) == ChessRules.positionKey(pos) }
                val threefold = ChessDrawRules.isThreefoldClaimable(occurrences)
                val fiftyMove = ChessDrawRules.isFiftyMoveClaimable(pos.half)
                if (threefold || fiftyMove) {
                    cancelPendingAiTurn()
                    finish("", if (threefold) "DRAW CLAIMED • THREEFOLD REPETITION" else "DRAW CLAIMED • 50-MOVE RULE")
                } else {
                    message = "DRAW NOT AVAILABLE • NEED 3 REPETITIONS OR 50 MOVES"
                }
            }
            "HOME" -> goHome()
        }; invalidate(); return true } }
        if(!boardRect.contains(e.x,e.y) || !human(pos.white)) return true
        val f=((e.x-boardRect.left)/(boardRect.width()/8)).toInt().coerceIn(0,7)
        val r=((e.y-boardRect.top)/(boardRect.height()/8)).toInt().coerceIn(0,7)
        val sq=seen(r*8+f); val p=pos.board[sq]; val own=p!=' '&&p.isUpperCase()==pos.white
        if(selected<0) { if(own){selected=sq;selectedAt=SystemClock.uptimeMillis();targets=ChessRules.legal(pos).filter{it.from==sq}} }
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
            } else if(own){selected=sq;selectedAt=SystemClock.uptimeMillis();targets=ChessRules.legal(pos).filter{it.from==sq}} else {selected=-1;targets= emptyList()}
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
                bg.alpha = 255; bg.shader = LinearGradient(0f, stage - h * .15f, 0f, stage + h * .17f, intArrayOf(withAlpha(GothicArt.INK, 0f), withAlpha(GothicArt.INK, .96f), withAlpha(GothicArt.INK, .96f), withAlpha(GothicArt.INK, 0f)), floatArrayOf(0f, .48f, .62f, 1f), Shader.TileMode.CLAMP)
                c.drawRect(0f, stage - h * .15f, w, stage + h * .17f, bg)
                bg.color = GothicArt.INK
                val glow = .5f + .5f * kotlin.math.sin(now / 500.0).toFloat()
                bg.alpha = 255; bg.shader = RadialGradient(w / 2f, stage - w * .06f, w * .34f, intArrayOf(withAlpha(0xffff4a20.toInt(), .26f + .14f * glow), withAlpha(0xffff4a20.toInt(), 0f)), null, Shader.TileMode.CLAMP)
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
                listOf("PRACTICE", "TOURNAMENT", "COLLECTION", "SETTINGS").forEachIndexed { index, name ->
                    val x = w * (.045f + index * .235f)
                    val r = RectF(x, h * .790f, x + w * .205f, h * .790f + w * .25f)
                    rects[name] = r
                    val rise = easeOut((age - 120L - index * 70L) / 340f)
                    c.save(); c.translate(0f, (1f - rise) * w * .4f)
                    art.iconButton(c, r, name, name, w, isPressed(r))
                    c.restore()
                }
            }
            "PRACTICE" -> {
                heading("PRACTICE", "CHOOSE YOUR RIVAL")
                val rivals = listOf(GothicArt.QUEEN, GothicArt.KING) + installedEngines
                rivals.forEachIndexed { index, id ->
                    val x = w * (.05f + index % 3 * .31f); val y = h * (.185f + index / 3 * .1f)
                    val r = RectF(x, y, x + w * .28f, y + h * .092f)
                    rects["RIVAL_$id"] = r
                    val chosen = id == chosenOpponent()
                    art.panel(c, r, w, active = chosen || isPressed(r))
                    art.guardian(c, id, r.left + w * .062f, r.centerY() - h * .004f, w * .040f, now, chosen)
                    art.label(c, title(id), r.left + w * .118f, r.centerY() + h * .001f, w * .029f, if (chosen) GothicArt.GLOW else GothicArt.IVORY, w * .150f, bold = true, left = true)
                    art.label(c, Engines.find(id)?.let { "ENGINE ${it.version}" } ?: "RULER", r.left + w * .118f, r.centerY() + h * .019f, w * .022f, GothicArt.MUTED, w * .150f, left = true)
                }
                val levels = h * .625f
                art.label(c, when {
                    opponent.isEmpty() -> "A FAIR FIGHT FOR MOST PLAYERS"
                    difficulty == 2 -> "FULL STRENGTH  •  STRONGER THAN ANY HUMAN"
                    else -> "EVEN ON ${listOf("EASY", "NORMAL")[difficulty]} AN ENGINE IS A STRONG PLAYER"
                }, w / 2f, levels - h * .012f, w * .028f, GothicArt.GOLD, w * .9f, bold = true)
                listOf("EASY", "NORMAL", "HARD").forEachIndexed { index, level ->
                    val x = w * (.05f + index * .31f)
                    val r = RectF(x, levels, x + w * .28f, levels + h * .058f)
                    rects["PRACTICE_LEVEL_$index"] = r
                    art.button(c, r, level, w, now, difficulty == index, isPressed(r), .034f, gems = false)
                }
                item("START_PRACTICE", "START  •  10 MINUTES EACH".takeIf { clockEnabled } ?: "START", RectF(w * .11f, h * .725f, w * .89f, h * .805f), 3, true, .042f)
                item("BACK", "BACK TO HOME", back, 4, size = .034f)
            }
            "TOURNAMENT" -> drawTournament(c, w, h, now, rects, ::heading) { name, label, rect, order, active, size -> item(name, label, rect, order, active, size) }
            "CREDITS" -> {
                heading("ENGINES", "TAP ONE FOR ITS LICENCE AND SOURCE CODE")
                Engines.all.forEachIndexed { index, engine ->
                    val top = h * (.18f + index * .066f)
                    val r = RectF(w * .06f, top, w * .94f, top + h * .060f)
                    rects["LICENCE_${engine.id}"] = r
                    art.panel(c, r, w, active = isPressed(r))
                    art.guardian(c, engine.id, r.left + w * .070f, r.centerY(), w * .034f, now, false)
                    art.label(c, "${engine.title} ${engine.version}", r.left + w * .14f, r.centerY() - h * .003f, w * .034f, GothicArt.IVORY, w * .45f, bold = true, left = true)
                    art.label(c, "By ${engine.author}", r.left + w * .14f, r.centerY() + h * .017f, w * .025f, GothicArt.MUTED, w * .50f, left = true)
                    art.label(c, engine.licence, r.right - w * .10f, r.centerY() + w * .010f, w * .028f, GothicArt.GOLD, w * .16f, bold = true)
                }
                item("BACK_SETTINGS", "BACK", back, 4, size = .034f)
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
                    "SOUND" to "GAME SOUND  •  ${if (soundEffects) "ON" else "OFF"}",
                    "CLOCK" to "MATCH CLOCK  •  ${if (clockEnabled) "10 MINUTES" else "OFF"}",
                    "COORDINATES" to "BOARD COORDINATES  •  ${if (coordinatesEnabled) "ON" else "OFF"}",
                    "TRAILS" to "LAST MOVE TRAIL  •  ${if (moveTrailsEnabled) "ON" else "OFF"}",
                    "CREDITS" to "ENGINES AND LICENCES"
                ).forEachIndexed { index, (name, label) ->
                    val top = h * .185f + index * h * .083f
                    item(name, label, RectF(w * .11f, top, w * .89f, top + h * .066f), index)
                }
                item("BACK", "BACK TO HOME", back, 3, size = .034f)
            }
        }
        homeRects = rects
    }

    /** Set-up of a new tournament, or the table and next game of the one in progress. */
    private fun drawTournament(c: Canvas, w: Float, h: Float, now: Long, rects: MutableMap<String, RectF>, heading: (String, String) -> Unit,
                               item: (String, String, RectF, Int, Boolean, Float) -> Unit) {
        val back = RectF(w * .22f, h * .875f, w * .78f, h * .935f)
        val event = tournament
        if (event == null) {
            heading("TOURNAMENT", "EVERY MATCH: 10 MINUTES EACH")
            val field = if (setupJoin) installedEngines.size + 3 else installedEngines.size
            val players = min(setupSize, field)
            art.guardian(c, if (setupJoin) Engines.YOU else installedEngines.firstOrNull() ?: GothicArt.KING, w / 2f, h * .27f, w * .14f, now)
            val games = if (setupCup) players - 1 else players * (players - 1) / 2
            item("SETUP_KIND", if (setupCup) "CUP  •  LOSER IS OUT" else "LEAGUE  •  ALL MEET ALL", RectF(w * .09f, h * .385f, w * .91f, h * .455f), 0, false, .036f)
            item("SETUP_MODE", if (setupJoin) "YOU JOIN IN" else "ENGINES ONLY  •  WATCH", RectF(w * .09f, h * .475f, w * .91f, h * .545f), 1, false, .036f)
            item("SETUP_SIZE", "$players PLAYERS  •  $games MATCHES", RectF(w * .09f, h * .565f, w * .91f, h * .635f), 2, false, .036f)
            if (setupJoin) item("DIFFICULTY", "RIVALS AGAINST YOU  •  ${listOf("EASY", "NORMAL", "HARD")[difficulty]}", RectF(w * .09f, h * .655f, w * .91f, h * .725f), 3, false, .032f)
            else art.label(c, "ENGINES PLAY AT FULL STRENGTH, 10× AND 30× SPEED POSSIBLE", w / 2f, h * .695f, w * .027f, GothicArt.MUTED, w * .9f, bold = true)
            if (players >= 3) item("SETUP_START", "START TOURNAMENT", RectF(w * .09f, h * .765f, w * .91f, h * .845f), 4, true, .045f)
            else art.label(c, "THIS BUILD HAS NO ENGINES", w / 2f, h * .81f, w * .034f, GothicArt.FLAME, w * .9f, bold = true)
            item("BACK", "BACK TO HOME", back, 5, false, .034f)
            return
        }
        val next = event.next
        heading(if (event.cup) "CUP" else "LEAGUE", if (next == null) "FINISHED" else event.roundTitle(next.round) + "  •  MATCH ${event.matches.count { it.played && it.result != "BYE" } + 1}")
        val top = h * .185f
        if (event.cup) {
            // The latest round; a drawn cup game sends Black through.
            val round = event.matches.filter { it.round == event.round }
            val row = h * .066f
            round.take(8).forEachIndexed { index, match ->
                val r = RectF(w * .05f, top + index * row, w * .95f, top + index * row + row * .88f)
                art.panel(c, r, w, active = match === next)
                val bye = match.result == "BYE"
                fun name(id: String, x: Float, out: Boolean) = art.label(c, title(id), x, r.centerY() + w * .012f, w * .034f, if (out) GothicArt.MUTED else if (id == Engines.YOU) GothicArt.GLOW else GothicArt.IVORY, w * .205f, bold = true)
                art.guardian(c, match.white, r.left + w * .060f, r.centerY(), w * .032f, now, false)
                name(match.white, w * .27f, match.played && match.advances() != match.white)
                art.label(c, if (bye) "BYE" else match.result.ifEmpty { "VS" }, w / 2f, r.centerY() + w * .011f, w * .032f, GothicArt.GOLD, bold = true)
                if (!bye) {
                    name(match.black, w * .73f, match.played && match.advances() != match.black)
                    art.guardian(c, match.black, r.right - w * .060f, r.centerY(), w * .032f, now, false)
                }
            }
            art.label(c, "WHITE LEFT, BLACK RIGHT  •  A DRAW SENDS BLACK THROUGH", w / 2f, top + min(round.size, 8) * row + h * .018f, w * .025f, GothicArt.MUTED, w * .9f)
        } else {
            val table = event.standings()
            val row = h * .0365f
            art.panel(c, RectF(w * .05f, top - h * .006f, w * .95f, top + (table.size + 1) * row + h * .008f), w)
            fun cell(value: String, x: Float, y: Float, color: Int, left: Boolean = false, size: Float = .030f, room: Float = .34f) = art.label(c, value, w * x, y, w * size, color, w * room, bold = true, left = left)
            val head = top + row * .70f
            for ((value, x) in listOf("W" to .60f, "D" to .69f, "L" to .78f, "POINTS" to .885f)) cell(value, x, head, GothicArt.MUTED, size = .024f)
            table.forEachIndexed { index, line ->
                val y = head + (index + 1) * row
                val color = if (line.name == Engines.YOU) GothicArt.GLOW else GothicArt.IVORY
                cell("${index + 1}", .10f, y, GothicArt.GOLD)
                art.guardian(c, line.name, w * .165f, y - w * .010f, w * .020f, now, false)
                cell(title(line.name), .215f, y, color, left = true)
                cell("${line.wins}", .60f, y, color); cell("${line.draws}", .69f, y, color); cell("${line.losses}", .78f, y, color)
                cell(if (line.points % 1f == 0f) "${line.points.toInt()}" else "${line.points}", .885f, y, GothicArt.GOLD, size = .034f)
            }
        }
        val champion = event.champion
        if (champion != null) {
            art.crown(c, w / 2f, h * .690f, w * .035f)
            art.label(c, "${title(champion)} ${if (champion == Engines.YOU) "ARE" else "IS"} THE CHAMPION", w / 2f, h * .738f, w * .046f, GothicArt.GLOW, w * .86f, heading = true, metal = true)
            item("END_TOURNAMENT", "NEW TOURNAMENT", RectF(w * .09f, h * .765f, w * .91f, h * .840f), 1, true, .042f)
        } else if (next != null) {
            val mine = human(next)
            art.label(c, "${title(next.white)}  VS  ${title(next.black)}", w / 2f, h * .727f, w * .036f, if (mine) GothicArt.GLOW else GothicArt.IVORY, w * .9f, bold = true)
            item("NEXT_MATCH", if (mine) "PLAY YOUR MATCH" else "WATCH NEXT MATCH", RectF(w * .09f, h * .742f, w * .91f, h * .812f), 1, true, .042f)
            item("END_TOURNAMENT", "END THIS TOURNAMENT", RectF(w * .26f, h * .822f, w * .74f, h * .866f), 2, false, .026f)
        }
        item("BACK", "BACK TO HOME", back, 3, false, .034f)
    }

    private fun statusMessage(position: Position): String {
        val moves = ChessRules.legal(position)
        if (moves.isEmpty()) {
            if (!ChessRules.inCheck(position)) return finish("", "STALEMATE • DRAW")
            val winner = idOf(!position.white)
            return finish(winner, "CHECKMATE • " + wins(winner))
        }
        if (ChessRules.insufficientMaterial(position)) return finish("", "DRAW • INSUFFICIENT MATERIAL")
        if (ChessDrawRules.isSeventyFiveMoveDraw(position.half)) return finish("", "DRAW • 75-MOVE RULE")
        val key = ChessRules.positionKey(position)
        val occurrences = history.count { ChessRules.positionKey(it) == key }
        if (ChessDrawRules.isFivefoldRepetition(occurrences)) return finish("", "DRAW • FIVEFOLD REPETITION")
        // Between two engines nobody can claim, so the usual engine-match rules apply.
        if (watching && ChessDrawRules.isThreefoldClaimable(occurrences)) return finish("", "DRAW • THREEFOLD REPETITION")
        if (watching && ChessDrawRules.isFiftyMoveClaimable(position.half)) return finish("", "DRAW • 50-MOVE RULE")
        if (ChessRules.inCheck(position)) return if (human(position.white)) "CHECK • YOUR KING" else "CHECK • ${title(idOf(position.white))} KING"
        return turnMessage(position.white)
    }

    private fun turnMessage(white: Boolean): String {
        val color = if (white) "WHITE" else "BLACK"
        return if (human(white)) "YOUR MOVE  •  $color" else "${title(idOf(white))} • $color TO MOVE"
    }

    private fun wins(id: String) = if (id == Engines.YOU) "YOU WIN" else "${title(id)} WINS"

    /** Ends the game; an empty [winner] means a draw. A tournament game is entered in the table at once. */
    private fun finish(winner: String, text: String): String {
        if (gameFinished) return text
        gameFinished = true
        winnerId = winner
        message = text
        clock.stop(SystemClock.uptimeMillis())
        selected = -1; targets = emptyList(); hintMove = null; promotionMove = null
        prize = 0
        val match = tournamentMatch
        val event = tournament
        if (match != null && event != null && event.next === match) {
            event.record(match, if (winner.isEmpty()) "1/2" else if (winner == match.white) "1-0" else "0-1")
            if (winner == Engines.YOU) prize = MATCH_PRIZE + if (event.champion == Engines.YOU) event.players.size * TITLE_PRIZE else 0
            else if (event.champion == Engines.YOU) prize = event.players.size * TITLE_PRIZE
            crowns += prize
            savePreferences()
        }
        saveGame()
        startResultAnimation()
        if (watching && event?.next?.let { !human(it) } == true) {
            // Engine matches follow each other without a tap.
            val finished = match
            postDelayed({ if (visible && gameFinished && screen == "BOARD" && tournamentMatch === finished) startTournamentMatch() }, 7000L)
        }
        return text
    }

    private fun human(match: Match) = match.white == Engines.YOU || match.black == Engines.YOU

    /** Time is over: a loss, unless the other side has nothing left to mate with. */
    private fun flagFell(white: Boolean) {
        cancelPendingAiTurn()
        clock.stop(SystemClock.uptimeMillis())
        val bare = pos.board.none { it != ' ' && it.isUpperCase() != white && it.lowercaseChar() != 'k' }
        val winner = if (bare) "" else idOf(!white)
        finish(winner, if (bare) "DRAW • TIME OUT, LONE KING" else "TIME OUT • " + wins(winner))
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
            duration = if (hurried()) 90L else 300L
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
            floating.add(Floating(if (recapture) "RECAPTURE +$points" else "+$points", move.to, if (capturedPiece.isUpperCase() != flipped) GothicArt.FLAME else GothicArt.GLOW, landed))
            sounds.play(if (recapture) "recapture" else "capture")
            if (recapture) { slashSquare = move.to; slashSince = landed }
        }
        val cell = boardRect.width() / 8f
        val x = boardRect.left + (seen(move.to) % 8 + .5f) * cell
        val y = boardRect.top + (seen(move.to) / 8 + .5f) * cell
        if (capturedPiece != ' ') {
            val shards = if (capturedPiece.isUpperCase()) intArrayOf(0xfffff6e0.toInt(), 0xffe6c593.toInt(), 0xff8f6236.toInt())
                else intArrayOf(0xff3d3535.toInt(), 0xff857a78.toInt(), GothicArt.GOLD)
            val heavy = capturedPiece.lowercaseChar() in "qr"
            val cx = boardRect.left + (seen(capturedSquare) % 8 + .5f) * cell
            val cy = boardRect.top + (seen(capturedSquare) / 8 + .5f) * cell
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
        activeSearch = null
        stopSearch()
        stopSearch = {}
    }

    /** Applies a new level or speed to an engine that is already thinking. */
    private fun restartSearch() { if (!human(pos.white) && !gameFinished) scheduleAiTurn() }

    private fun closeEngines() {
        engines.values.forEach { it.close() }
        engines.clear()
    }

    /** Searches off the UI thread; a result is dropped if the search was cancelled meanwhile. */
    private fun requestMove(who: String, onMove: (Move) -> Unit) {
        val token = Any()
        activeSearch = token
        val position = pos.copyDeep()
        val level = difficulty
        val left = clock.left(position.white, SystemClock.uptimeMillis())
        val speed = clock.speed
        var prepare = {}
        val search: () -> Move?
        if (Engines.find(who) == null) {
            val ruler = ChessEngine()
            stopSearch = { ruler.cancel() }
            // On a fast or nearly empty clock a ruler has to hurry too.
            val most = if (timed) (left / speed / 30).coerceAtLeast(30L) else Long.MAX_VALUE
            search = { ruler.chooseMove(position, level, min(ChessEngine.timeLimitFor(level), most)) }
        } else {
            engines.keys.filter { it != whiteId && it != blackId }.forEach { engines.remove(it)?.close() }
            val engine = engines.getOrPut(who) { UciEngine(Engines.file(engineDirectory, who)) }
            stopSearch = { engine.stop() }
            prepare = { engine.prepare() }
            val now = SystemClock.uptimeMillis()
            // The program gets real time: a clock running ten times faster leaves a tenth of it.
            fun budget(white: Boolean) = if (timed) clock.left(white, now) / clock.speed - ENGINE_MARGIN else ChessClock.START / 2
            val timeLeft = budget(position.white)
            val order = Engines.order(level, budget(true), budget(false), position.white, !watching)
            val moves = playedMoves.toList()
            search = {
                val name = engine.bestMove(moves, order, timeLeft + 5_000L)
                ChessRules.legal(position).firstOrNull { ChessRules.uci(it) == name }
            }
        }
        searchExecutor.execute {
            if (activeSearch !== token) return@execute
            prepare()
            val began = System.nanoTime()
            val move = search()
            val used = (System.nanoTime() - began) / 1_000_000L
            post {
                if (activeSearch === token) {
                    activeSearch = null
                    // Only thinking costs time, not loading a program or drawing the screen.
                    if (who == idOf(position.white) && clock.running) {
                        val multiplier = speed.toLong().coerceAtLeast(1L)
                        val remaining = if (used >= left / multiplier) 0L else left - used * multiplier
                        clock.settle(position.white, remaining)
                        if (move != null && clock.left(position.white, 0L) <= 0L) { flagFell(position.white); return@post }
                    }
                    if (move != null) onMove(move) else if (Engines.find(who) != null) engineFailed(who)
                    invalidate()
                }
            }
        }
    }

    /** An engine that crashes or gives an illegal move is started afresh once, then it forfeits the game. */
    private fun engineFailed(who: String) {
        engines.remove(who)?.close()
        if (failedEngine != who) { failedEngine = who; scheduleAiTurn(); return }
        failedEngine = ""
        val winner = if (whiteId == who) blackId else whiteId
        finish(winner, "${title(who)} DOES NOT RUN HERE • " + wins(winner))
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

    /** At the fastest setting, effects would hold the match up. */
    private fun hurried() = watching && clock.speed >= 30

    /** A new ordinary game: colours are drawn by lot. */
    private fun startGame() {
        tournamentMatch = null
        val white = Random.nextBoolean()
        whiteId = if (white) Engines.YOU else chosenOpponent()
        blackId = if (white) chosenOpponent() else Engines.YOU
        beginGame()
    }

    private fun startTournamentMatch() {
        val match = tournament?.next ?: return
        tournamentMatch = match
        whiteId = match.white
        blackId = match.black
        beginGame()
        // Engines left alone repeat themselves, so each of their matches starts from an opening drawn by lot.
        if (watching) openingLine = Openings.all.random().moves
        clock.setSpeed(if (watching) watchSpeed else 1, SystemClock.uptimeMillis())
    }

    private fun beginGame() {
        resetGame()
        screen = "BOARD"
        startGameIntro()
        scheduleAiTurn(INTRO_WAIT)
    }

    /** Who takes part, by the choices on the set-up screen. */
    private fun tournamentField(): List<String> {
        val rivals = (if (setupJoin) installedEngines + GothicArt.QUEEN + GothicArt.KING else installedEngines).shuffled()
        return if (setupJoin) listOf(Engines.YOU) + rivals.take(setupSize - 1) else rivals.take(setupSize)
    }

    private fun endTournament() {
        if (tournamentMatch != null) dropTournamentGame()
        tournament = null
        savePreferences()
    }

    /** Drops a tournament game together with its tournament. */
    private fun dropTournamentGame() {
        tournamentMatch = null
        whiteId = Engines.YOU
        blackId = chosenOpponent()
        resetGame()
    }

    private fun showLicence(id: String) {
        val engine = Engines.find(id) ?: return
        val text = try { context.assets.open("licences/$id.txt").bufferedReader().use { it.readText() } } catch (_: java.io.IOException) { "" }
        AlertDialog.Builder(context)
            .setTitle("${engine.title} ${engine.version}")
            .setMessage("By ${engine.author}\nLicence: ${engine.licence}\nSource code: ${engine.source}\n\n$text")
            .setPositiveButton("CLOSE", null)
            .setNeutralButton("SOURCE CODE") { _, _ ->
                try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(engine.source))) } catch (_: ActivityNotFoundException) { }
            }
            .show()
    }

    private fun resetGame() {
        cancelPendingAiTurn()
        stopMoveEffects()
        pos = ChessRules.initial()
        history.clear(); history.add(pos.copyDeep())
        playedMoves.clear()
        selected = -1; targets = emptyList()
        gameFinished = false
        lastMove = null; lastMoveAt = 0L; lastCapture = false
        announcedOpening = ""
        openingLine = emptyList()
        failedEngine = ""
        winnerId = ""
        clock.reset()
        clock.setSpeed(1, SystemClock.uptimeMillis())
        message = turnMessage(true)
        saveGame()
    }

    private fun goHome() {
        cancelPendingAiTurn()
        clock.stop(SystemClock.uptimeMillis())
        saveGame()
        closeEngines()
        stopMoveEffects()
        screen = "HOME"
        selected = -1
        targets = emptyList()
        if (!gameFinished) message = statusMessage(pos)
        startAvatarIntro()
        invalidate()
    }

    /** Returns false when the app itself should handle Back (already on the home screen). */
    fun handleBack(): Boolean {
        if (screen == "HOME" || screen == "SPLASH") return false
        if (openingDetail >= 0) { openingDetail = -1; invalidate(); return true }
        if (screen == "CREDITS") { screen = "SETTINGS"; invalidate(); return true }
        if (promotionMove != null) { promotionMove = null; selected = -1; targets = emptyList(); invalidate(); return true }
        goHome()
        return true
    }

    private fun canContinue() = !gameFinished && playedMoves.isNotEmpty()

    private fun saveGame() {
        val now = SystemClock.uptimeMillis()
        preferences.edit()
            .putString("saved_game", if (canContinue()) playedMoves.joinToString(" ") else "")
            .putString("saved_seats", "$whiteId,$blackId,${clock.left(true, now)},${clock.left(false, now)},${tournamentMatch != null}")
            .apply()
    }

    /** Rebuilds an unfinished game by replaying its moves; an invalid save is ignored. */
    private fun restoreSavedGame() {
        val saved = preferences.getString("saved_game", "").orEmpty()
        if (saved.isEmpty()) return
        // Games saved by older versions have no seats: the player was always White.
        val savedSeats = preferences.getString("saved_seats", "").orEmpty()
        if (savedSeats.isNotEmpty()) {
            val seats = SavedGameSeats.parse(savedSeats)
            fun discardInvalidSave() {
                preferences.edit().putString("saved_game", "").putString("saved_seats", "").apply()
            }
            if (seats == null) { discardInvalidSave(); return }
            fun known(id: String) = id == Engines.YOU || id == GothicArt.QUEEN || id == GothicArt.KING || id in installedEngines
            val match = tournament?.next
            if (!known(seats.white) || !known(seats.black) ||
                seats.inTournament && (match?.white != seats.white || match.black != seats.black)) {
                discardInvalidSave()
                return
            }
            whiteId = seats.white
            blackId = seats.black
            clock.reset(seats.whiteMs, seats.blackMs)
            tournamentMatch = if (seats.inTournament) match else null
        }
        for (name in saved.split(" ")) {
            val move = ChessRules.legal(pos).firstOrNull { ChessRules.uci(it) == name }
            if (move == null) { dropTournamentGame(); return }
            playedMoves.add(name)
            pos = ChessRules.apply(pos, move)
            history.add(pos.copyDeep())
            lastMove = move
            lastMoveAt = SystemClock.uptimeMillis()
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
        val mover = idOf(pos.white)
        val mine = mover == Engines.YOU
        clock.stop(SystemClock.uptimeMillis())
        startMoveAnimation(move, shown)
        pos = ChessRules.apply(pos, move)
        lastMove = move
        lastMoveAt = SystemClock.uptimeMillis()
        history.add(pos.copyDeep())
        announceOpeningIfNew()
        selected = -1
        targets = emptyList()
        message = statusMessage(pos)
        hintMove = null
        val tactic = ChessTactics.name(move, pos)
        val color = if (mine) GothicArt.GOLD else GothicArt.FLAME
        val author = if (mine) "YOUR MOVE" else "${title(mover)} STRIKES"
        pendingBanner = when {
            hurried() -> null
            message.startsWith("CHECKMATE") -> Banner("CHECKMATE", if (mine) "THE KING HAS FALLEN" else wins(mover), if (mine) GothicArt.GLOW else GothicArt.FLAME, mover)
            gameFinished -> null
            tactic != null -> Banner(tactic, author, color, mover)
            message.startsWith("CHECK") -> Banner("CHECK", author, color, mover)
            else -> null
        }
        comment = when {
            // Only the rulers talk; engines show what they calculate instead.
            gameFinished || watching || Engines.find(topId) != null -> ""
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

    /** Gives the turn to whoever is to move: starts the clock, and the computer if it is its turn. */
    private fun scheduleAiTurn(wait: Long = 0L) {
        cancelPendingAiTurn()
        if (gameFinished) return
        val delay = when {
            wait > 0L -> wait
            hurried() -> 100L
            // Leave time for the player's own effects before the reply starts.
            unlockShown != null -> UNLOCK_TIME + 500L
            pendingBanner != null -> 1450L
            capturedPiece != ' ' -> 750L
            else -> 400L
        }
        val task = Runnable {
            aiTurnRunnable = null
            if (timed) clock.run(pos.white, SystemClock.uptimeMillis())
            invalidate()
            val book = if (watching) openingLine.getOrNull(playedMoves.size)?.takeIf { openingLine.subList(0, playedMoves.size) == playedMoves } else Openings.reply(playedMoves, unlockedOpenings)
            val reply = book?.let { name -> ChessRules.legal(pos).firstOrNull { ChessRules.uci(it) == name } }
            if (reply != null) answer(reply) else requestMove(idOf(pos.white)) { failedEngine = ""; answer(it) }
        }
        if (human(pos.white)) {
            // The player's clock starts when the last move has landed, or after the opening scene.
            removeCallbacks(clockStart)
            if (timed) postDelayed(clockStart, if (wait > 0L) wait else 350L)
            return
        }
        aiTurnRunnable = task
        postDelayed(task, delay)
    }

    private fun answer(move: Move) {
        playMove(move)
        scheduleAiTurn()
    }

    private fun openingName(): String = Openings.find(playedMoves)?.name.orEmpty()

}
private object AppContextHolder { lateinit var context: android.content.Context }
