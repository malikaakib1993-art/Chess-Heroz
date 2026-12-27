package com.chessheroz.offline

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.os.Build
import android.os.Bundle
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
        window.statusBarColor = Color.rgb(12, 10, 16)
        window.navigationBarColor = Color.rgb(12, 10, 16)
        AppContextHolder.context = this
        chessView = ChessView()
        // Android 15 draws apps edge to edge; keep the canvas clear of the system bars.
        val root = FrameLayout(this)
        root.setBackgroundColor(Color.rgb(12, 10, 16))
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
    companion object { private val LIGHT = Color.rgb(229,207,170); private val DARK = Color.rgb(101,70,56) }
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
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
    private var selectedAvatar = "CAISSA"
    private val boardPalettes = listOf(
        0xffe5cfaa.toInt() to 0xff654638.toInt(),
        0xffd7dce5.toInt() to 0xff53657a.toInt(),
        0xffd8c8a0.toInt() to 0xff42634e.toInt()
    )
    private var boardRect = RectF()
    private var buttonRects = emptyMap<String, RectF>()
    private var resultRects = emptyMap<String, RectF>()
    private var animatedMove: Move? = null
    private var animatedPiece: Char = ' '
    private var moveProgress = 1f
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
    private val glyph = mapOf('K' to "♔",'Q' to "♕",'R' to "♖",'B' to "♗",'N' to "♘",'P' to "♙",
        'k' to "♚",'q' to "♛",'r' to "♜",'b' to "♝",'n' to "♞",'p' to "♟")

    init {
        boardTheme = preferences.getInt("board_theme", 0).coerceIn(0, boardPalettes.lastIndex)
        difficulty = preferences.getInt("difficulty", 1).coerceIn(0, 2)
        voiceAnnouncements = preferences.getBoolean("voice_announcements", true)
        soundEffects = preferences.getBoolean("sound_effects", true)
        toneGenerator = try { ToneGenerator(AudioManager.STREAM_MUSIC, 55) } catch (_: Exception) { null }
        selectedAvatar = preferences.getString("selected_avatar", "CAISSA") ?: "CAISSA"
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
            duration = 1250L
            addUpdateListener { gameIntroProgress = it.animatedValue as Float; invalidate() }
            start()
        }
    }
    private fun startResultAnimation() {
        resultAnimator?.cancel()
        resultProgress = 0f
        resultAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 900L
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
        c.drawColor(Color.rgb(12,10,16))
        val w = width.toFloat(); val h = height.toFloat()
        bg.shader = LinearGradient(0f,0f,w,h, intArrayOf(0xff21131b.toInt(),0xff0c0a10.toInt(),0xff171019.toInt()),null,Shader.TileMode.CLAMP)
        c.drawRect(0f,0f,w,h,bg); bg.shader = null
        if (screen != "BOARD") {
            drawMenuScreen(c, w, h)
            return
        }
        text.color = 0xffffc66d.toInt(); text.typeface = Typeface.create("serif",Typeface.BOLD); text.textSize = w*.075f
        c.drawText("CHESS HEROZ",w/2,w*.105f,text)
        text.color = 0xffd7c5a6.toInt(); text.textSize = w*.027f; text.typeface = Typeface.create("sans-serif",Typeface.NORMAL)
        c.drawText("OFFLINE • THE KINGDOM AWAITS",w/2,w*.145f,text)
        val top = w*.205f
        text.color = 0xffffd38a.toInt(); text.textSize = w*.043f; text.typeface = Typeface.create("serif",Typeface.BOLD)
        c.drawText(selectedAvatar,w/2,top,text)
        text.color = 0xffbca98f.toInt(); text.textSize = w*.031f
        c.drawText(message,w/2,top+w*.055f,text)
        val opening = openingName()
        if (opening.isNotEmpty()) { text.color=0xffffc66d.toInt(); text.textSize=w*.034f; c.drawText(opening,w/2,top+w*.095f,text) }
        val size = min(w*.91f,(h-top-w*.47f)).coerceAtLeast(w*.6f)
        val left = (w-size)/2; val boardTop = top+w*.14f
        boardRect = RectF(left,boardTop,left+size,boardTop+size)
        val cell = size/8f
        for (r in 0..7) for (f in 0..7) {
            val i=r*8+f; val x=left+f*cell; val y=boardTop+r*cell
            val lightSquare = (r+f)%2==0
            val squareBase = if (lightSquare) boardPalettes[boardTheme].first else boardPalettes[boardTheme].second
            val squareTop = if (lightSquare) Color.rgb(
                (Color.red(squareBase)+22).coerceAtMost(255),
                (Color.green(squareBase)+19).coerceAtMost(255),
                (Color.blue(squareBase)+15).coerceAtMost(255)
            ) else Color.rgb(
                (Color.red(squareBase)+13).coerceAtMost(255),
                (Color.green(squareBase)+11).coerceAtMost(255),
                (Color.blue(squareBase)+10).coerceAtMost(255)
            )
            bg.shader = LinearGradient(x,y,x+cell,y+cell,squareTop,squareBase,Shader.TileMode.CLAMP)
            c.drawRect(x,y,x+cell,y+cell,bg)
            bg.shader = null
            bg.color = if (lightSquare) 0x16fff4dc else 0x18000000
            bg.style = Paint.Style.STROKE
            bg.strokeWidth = 0.7f
            c.drawRect(x+0.35f,y+0.35f,x+cell-.35f,y+cell-.35f,bg)
            bg.style = Paint.Style.FILL
            if (lastMove?.from == i || lastMove?.to == i) { bg.color=0x559fd27a.toInt(); c.drawRect(x,y,x+cell,y+cell,bg) }
            if (selected==i) { bg.color=0x88f5c542.toInt(); c.drawRect(x,y,x+cell,y+cell,bg) }
            if (targets.any{it.to==i}) {
                bg.color=0x9950a36a.toInt()
                if(pos.board[i]==' ') c.drawCircle(x+cell/2,y+cell/2,cell*.13f,bg)
                else { bg.style=Paint.Style.STROKE; bg.strokeWidth=cell*.07f; c.drawCircle(x+cell/2,y+cell/2,cell*.43f,bg); bg.style=Paint.Style.FILL }
            }
            val p=pos.board[i]
            if(p!=' ' && !(animatedMove != null && i == animatedMove!!.to && moveProgress < 1f))
                drawFantasyPiece(c, x + cell/2f, y + cell/2f, cell * .39f, p)
        }
        val moving = animatedMove
        if (moving != null && moveProgress < 1f && animatedPiece != ' ') {
            val fromX = left + (moving.from % 8 + .5f) * cell
            val fromY = boardTop + (moving.from / 8 + .5f) * cell
            val toX = left + (moving.to % 8 + .5f) * cell
            val toY = boardTop + (moving.to / 8 + .5f) * cell
            val cx = fromX + (toX - fromX) * moveProgress
            val cy = fromY + (toY - fromY) * moveProgress
            drawFantasyPiece(c, cx, cy, cell * .39f, animatedPiece)
        }
        if (impactMove != null && impactProgress < 1f) {
            val m = impactMove!!
            val cx = left + (m.to % 8 + .5f) * cell
            val cy = boardTop + (m.to / 8 + .5f) * cell
            val expanding = cell * (.12f + impactProgress * .43f)
            bg.style = Paint.Style.STROKE
            bg.strokeWidth = cell * (1f - impactProgress) * .07f + 1f
            bg.color = if (impactKind == "CAPTURE") 0xffff8a52.toInt() else 0xffffd477.toInt()
            c.drawCircle(cx, cy, expanding, bg)
            if (impactKind == "CAPTURE") {
                bg.style = Paint.Style.FILL
                for (spark in 0..7) {
                    val angle = spark * (Math.PI / 4.0)
                    val distance = cell * (.12f + impactProgress * .40f)
                    val sx = cx + kotlin.math.cos(angle).toFloat() * distance
                    val sy = cy + kotlin.math.sin(angle).toFloat() * distance
                    c.drawCircle(sx, sy, cell * .025f * (1f-impactProgress), bg)
                }
            } else if (impactKind == "PROMOTION") {
                bg.style = Paint.Style.STROKE
                c.drawCircle(cx, cy, cell * (.24f + impactProgress * .22f), bg)
            } else if (impactKind == "CASTLE") {
                bg.style = Paint.Style.STROKE
                c.drawCircle(cx, cy, cell * (.30f + impactProgress * .20f), bg)
            }
            bg.style = Paint.Style.FILL
        }
        val kingSquare = pos.board.indexOf(if (pos.white) 'K' else 'k')
        if (kingSquare >= 0 && ChessRules.attacked(pos, kingSquare, if (pos.white) -1 else 1)) {
            val kx = left + (kingSquare % 8 + .5f) * cell
            val ky = boardTop + (kingSquare / 8 + .5f) * cell
            bg.color = 0x99ed4545.toInt()
            bg.style = Paint.Style.STROKE
            bg.strokeWidth = cell * .065f
            c.drawCircle(kx, ky, cell * .47f, bg)
            bg.style = Paint.Style.FILL
        }
        // Subtle algebraic coordinates keep the board readable without competing with pieces.
        text.typeface = Typeface.create("serif",Typeface.BOLD)
        text.textSize = cell*.105f
        for (index in 0..7) {
            text.color = if (index % 2 == 0) 0xffffe3b8.toInt() else 0xff72513b.toInt()
            c.drawText(('a'.code + index).toChar().toString(), left+(index+.5f)*cell, boardRect.bottom-cell*.045f, text)
            text.color = if (index % 2 == 0) 0xff72513b.toInt() else 0xffffe3b8.toInt()
            c.drawText((8-index).toString(), left+cell*.12f, boardTop+(index+.20f)*cell, text)
        }
        bg.color=0xffffc66d.toInt(); bg.style=Paint.Style.STROKE; bg.strokeWidth=2f
        c.drawRoundRect(boardRect,5f,5f,bg); bg.style=Paint.Style.FILL
        val labels=listOf("UNDO","NEW GAME","HINT","LEVEL","CLAIM","HOME")
        val bw=w*.15f; val gap=w*.01f; val total=bw*6+gap*5; val start=(w-total)/2
        val by=boardRect.bottom+w*.065f; val bh=w*.12f
        val rects=mutableMapOf<String,RectF>()
        labels.forEachIndexed { idx,label ->
            val r=RectF(start+idx*(bw+gap),by,start+idx*(bw+gap)+bw,by+bh); rects[label]=r
            bg.color = 0x66000000
            c.drawRoundRect(r.left,r.top+w*.006f,r.right,r.bottom+w*.006f,10f,10f,bg)
            bg.shader = LinearGradient(r.left,r.top,r.left,r.bottom,
                intArrayOf(0xff60402f.toInt(),0xff302029.toInt()),null,Shader.TileMode.CLAMP)
            c.drawRoundRect(r,10f,10f,bg)
            bg.shader = null
            bg.color=0xffffbd62.toInt(); bg.style=Paint.Style.STROKE; bg.strokeWidth=2f; c.drawRoundRect(r,10f,10f,bg)
            bg.color=0x55fff0c7; bg.strokeWidth=0.8f
            c.drawRoundRect(r.left+2f,r.top+2f,r.right-2f,r.bottom-2f,8f,8f,bg)
            bg.style=Paint.Style.FILL
            text.color=0xffffd99a.toInt(); text.textSize=w*.027f; text.typeface=Typeface.create("sans-serif",Typeface.BOLD)
            val buttonLabel = if (label == "LEVEL") listOf("EASY","NORMAL","HARD")[difficulty] else label
            if (label == "NEW GAME") text.textSize=w*.022f
            c.drawText(buttonLabel,r.centerX(),r.centerY()+w*.012f,text)
        }
        buttonRects=rects
        text.color=0xff8f806f.toInt(); text.textSize=w*.027f; text.typeface=Typeface.create("sans-serif",Typeface.NORMAL)
        c.drawText("LOCAL PRACTICE  •  NO INTERNET REQUIRED",w/2,(by+bh+w*.07f).coerceAtMost(h-12),text)
        resultRects = emptyMap()
        if (gameFinished) {
            bg.color = 0xcc09070c.toInt()
            c.drawRect(0f, 0f, w, h, bg)
            val rayCenterX = w/2f
            val rayCenterY = h*.51f
            bg.color = 0x66ffc66d.toInt()
            bg.strokeWidth = w*.004f
            bg.style = Paint.Style.STROKE
            for (ray in 0 until 16) {
                val angle = ray * (Math.PI / 8.0)
                val inner = w*.29f
                val outer = inner + w*.11f*resultProgress
                val x1 = rayCenterX + kotlin.math.cos(angle).toFloat()*inner
                val y1 = rayCenterY + kotlin.math.sin(angle).toFloat()*inner
                val x2 = rayCenterX + kotlin.math.cos(angle).toFloat()*outer
                val y2 = rayCenterY + kotlin.math.sin(angle).toFloat()*outer
                c.drawLine(x1,y1,x2,y2,bg)
            }
            bg.style = Paint.Style.FILL
            val resultLayer = c.save()
            val panelScale = .88f + .12f*resultProgress
            c.scale(panelScale,panelScale,w/2f,h*.51f)
            val panel = RectF(w*.09f, h*.34f, w*.91f, h*.68f)
            bg.color = 0xff2b1b25.toInt()
            c.drawRoundRect(panel, 22f, 22f, bg)
            bg.color = 0xffffc66d.toInt()
            bg.style = Paint.Style.STROKE
            bg.strokeWidth = 3f
            c.drawRoundRect(panel, 22f, 22f, bg)
            bg.style = Paint.Style.FILL
            val won = message.contains("YOU WIN")
            text.color = if (won) 0xffffd27e.toInt() else 0xffffe8c4.toInt()
            text.typeface = Typeface.create("serif", Typeface.BOLD)
            text.textSize = w*.065f
            c.drawText(if (won) "VICTORY" else if (message.contains("DRAW")) "DRAW" else "GAME OVER", w/2, panel.top+h*.075f, text)
            text.color = 0xffffe8c4.toInt()
            text.textSize = w*.032f
            c.drawText(message, w/2, panel.top+h*.125f, text)
            val buttons = mutableMapOf<String,RectF>()
            listOf("REMATCH","HOME").forEachIndexed { index, label ->
                val r = RectF(w*(if(index==0) .17f else .54f), panel.bottom-h*.095f, w*(if(index==0) .46f else .83f), panel.bottom-h*.035f)
                buttons[label] = r
                bg.color = if(index==0) 0xff68402e.toInt() else 0xff3b2a32.toInt()
                c.drawRoundRect(r, 12f, 12f, bg)
                bg.color = 0xffffc66d.toInt()
                bg.style = Paint.Style.STROKE
                bg.strokeWidth = 2f
                c.drawRoundRect(r, 12f, 12f, bg)
                bg.style = Paint.Style.FILL
                text.color = 0xffffe8c4.toInt()
                text.textSize = w*.034f
                c.drawText(label, r.centerX(), r.centerY()+w*.012f, text)
            }
            resultRects = buttons
            c.restoreToCount(resultLayer)
        }
        if (gameIntroProgress < 1f) {
            val alpha = ((1f - gameIntroProgress) * 235f).toInt().coerceIn(0,235)
            val layer = c.saveLayerAlpha(0f,0f,w,h,alpha)
            bg.color = 0xff08060b.toInt()
            c.drawRect(0f,0f,w,h,bg)
            val cx = w/2f
            val cy = h*.43f
            val radius = w*.19f*(.82f + .18f*gameIntroProgress)
            bg.color = 0xffffc66d.toInt()
            bg.style = Paint.Style.STROKE
            bg.strokeWidth = w*.006f
            c.drawCircle(cx,cy,radius*1.45f,bg)
            bg.style = Paint.Style.FILL
            c.save()
            val scale = .78f + .22f*gameIntroProgress
            c.scale(scale,scale,cx,cy)
            if (selectedAvatar == "NATALIA") drawNataliaEmblem(c,cx,cy,radius)
            else drawCaissaEmblem(c,cx,cy,radius)
            c.restore()
            text.color = 0xffffd18a.toInt()
            text.typeface = Typeface.create("serif",Typeface.BOLD)
            text.textSize = w*.065f
            c.drawText(selectedAvatar,cx,h*.68f,text)
            text.color = 0xffd7c5a6.toInt()
            text.typeface = Typeface.create("sans-serif",Typeface.NORMAL)
            text.textSize = w*.028f
            c.drawText("THE BATTLE BEGINS",cx,h*.72f,text)
            c.restoreToCount(layer)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if(e.action!=MotionEvent.ACTION_UP) return true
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
                        "AVATAR_CAISSA" -> { selectedAvatar = "CAISSA"; savePreferences(); startAvatarIntro() }
                        "AVATAR_NATALIA" -> { selectedAvatar = "NATALIA"; savePreferences(); startAvatarIntro() }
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
        if(selected<0) { if(p!=' '&&p.isUpperCase()){selected=sq;targets=ChessRules.legal(pos).filter{it.from==sq}} }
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
            } else if(p!=' '&&p.isUpperCase()){selected=sq;targets=ChessRules.legal(pos).filter{it.from==sq}} else {selected=-1;targets= emptyList()}
        }
        invalidate(); return true
    }

    /** Draws a piece about 2r tall centred on (cx, cy): filled body, contrasting outline, small highlights. */
    private fun drawFantasyPiece(c: Canvas, cx: Float, cy: Float, r: Float, piece: Char) {
        val lightSide = piece.isUpperCase()
        val body = if (lightSide) 0xffffdf9b.toInt() else 0xff4a3036.toInt()
        val edge = if (lightSide) 0xff6b4328.toInt() else 0xffffbd62.toInt()
        val shine = if (lightSide) 0xfffff4d8.toInt() else 0xffc78c59.toInt()
        val outline = maxOf(1.2f, r * .07f)
        fun x(v: Float) = cx + v * r
        fun y(v: Float) = cy + v * r
        fun shape(path: Path) {
            bg.style = Paint.Style.FILL; bg.color = body; c.drawPath(path, bg)
            bg.style = Paint.Style.STROKE; bg.strokeWidth = outline; bg.color = edge; c.drawPath(path, bg)
            bg.style = Paint.Style.FILL
        }
        fun ball(px: Float, py: Float, size: Float) {
            bg.color = edge; c.drawCircle(x(px), y(py), size * r + outline / 2f, bg)
            bg.color = body; c.drawCircle(x(px), y(py), size * r - outline / 2f, bg)
        }
        fun band(half: Float, top: Float, bottom: Float) {
            bg.color = edge
            c.drawRoundRect(x(-half), y(top), x(half), y(bottom), r * .07f, r * .07f, bg)
            bg.color = body
            c.drawRoundRect(x(-half) + outline, y(top) + outline, x(half) - outline, y(bottom) - outline, r * .05f, r * .05f, bg)
        }
        // Flared column shared by most pieces: narrow at the top, wide at the base.
        fun column(topHalf: Float, top: Float, bottomHalf: Float) = shape(Path().apply {
            moveTo(x(-topHalf), y(top))
            cubicTo(x(-topHalf), y(.25f), x(-bottomHalf), y(.35f), x(-bottomHalf), y(.68f))
            lineTo(x(bottomHalf), y(.68f))
            cubicTo(x(bottomHalf), y(.35f), x(topHalf), y(.25f), x(topHalf), y(top))
            close()
        })

        bg.style = Paint.Style.FILL
        bg.color = 0x55000000
        c.drawOval(x(-.78f), y(.76f), x(.78f), y(1.04f), bg)
        when (piece.uppercaseChar()) {
            'P' -> {
                column(.17f, -.10f, .44f)
                ball(0f, -.32f, .31f)
            }
            'R' -> {
                column(.36f, -.30f, .50f)
                shape(Path().apply {
                    moveTo(x(-.54f), y(-.82f)); lineTo(x(-.28f), y(-.82f)); lineTo(x(-.28f), y(-.62f))
                    lineTo(x(-.13f), y(-.62f)); lineTo(x(-.13f), y(-.82f)); lineTo(x(.13f), y(-.82f))
                    lineTo(x(.13f), y(-.62f)); lineTo(x(.28f), y(-.62f)); lineTo(x(.28f), y(-.82f))
                    lineTo(x(.54f), y(-.82f)); lineTo(x(.54f), y(-.42f)); lineTo(x(.38f), y(-.26f))
                    lineTo(x(-.38f), y(-.26f)); lineTo(x(-.54f), y(-.42f)); close()
                })
            }
            'N' -> {
                shape(Path().apply {
                    moveTo(x(-.50f), y(.68f))
                    cubicTo(x(-.62f), y(.10f), x(-.60f), y(-.55f), x(-.12f), y(-.72f))
                    lineTo(x(-.10f), y(-1.0f)); lineTo(x(.12f), y(-.74f))
                    cubicTo(x(.36f), y(-.64f), x(.48f), y(-.38f), x(.72f), y(-.10f))
                    lineTo(x(.62f), y(.10f)); lineTo(x(.42f), y(.12f))
                    cubicTo(x(.28f), y(-.02f), x(.18f), y(-.02f), x(.06f), y(.02f))
                    cubicTo(x(.12f), y(.28f), x(.46f), y(.36f), x(.50f), y(.68f))
                    close()
                })
                bg.color = edge
                c.drawCircle(x(.17f), y(-.40f), r * .07f, bg)
                bg.style = Paint.Style.STROKE; bg.strokeWidth = outline
                c.drawLine(x(-.40f), y(-.22f), x(-.18f), y(-.30f), bg)
                c.drawLine(x(-.44f), y(.08f), x(-.20f), y(-.02f), bg)
                bg.style = Paint.Style.FILL
            }
            'B' -> {
                column(.16f, .0f, .46f)
                shape(Path().apply {
                    moveTo(x(0f), y(-.84f))
                    cubicTo(x(.44f), y(-.50f), x(.46f), y(-.16f), x(.22f), y(.06f))
                    lineTo(x(-.22f), y(.06f))
                    cubicTo(x(-.46f), y(-.16f), x(-.44f), y(-.50f), x(0f), y(-.84f))
                    close()
                })
                ball(0f, -.88f, .12f)
                bg.color = edge; bg.style = Paint.Style.STROKE; bg.strokeWidth = r * .10f
                c.drawLine(x(.02f), y(-.26f), x(.24f), y(-.52f), bg)
                bg.style = Paint.Style.FILL
            }
            'Q' -> {
                column(.26f, -.10f, .52f)
                shape(Path().apply {
                    moveTo(x(-.36f), y(.0f)); lineTo(x(-.70f), y(-.66f)); lineTo(x(-.32f), y(-.36f))
                    lineTo(x(0f), y(-.84f)); lineTo(x(.32f), y(-.36f)); lineTo(x(.70f), y(-.66f))
                    lineTo(x(.36f), y(.0f)); close()
                })
                ball(-.70f, -.70f, .12f); ball(0f, -.88f, .13f); ball(.70f, -.70f, .12f)
            }
            'K' -> {
                column(.26f, -.10f, .52f)
                shape(Path().apply {
                    moveTo(x(-.32f), y(.0f)); lineTo(x(-.52f), y(-.44f))
                    cubicTo(x(-.34f), y(-.66f), x(.34f), y(-.66f), x(.52f), y(-.44f))
                    lineTo(x(.32f), y(.0f)); close()
                })
                shape(Path().apply {
                    moveTo(x(-.08f), y(-.58f)); lineTo(x(-.08f), y(-.74f)); lineTo(x(-.24f), y(-.74f))
                    lineTo(x(-.24f), y(-.90f)); lineTo(x(-.08f), y(-.90f)); lineTo(x(-.08f), y(-1.06f))
                    lineTo(x(.08f), y(-1.06f)); lineTo(x(.08f), y(-.90f)); lineTo(x(.24f), y(-.90f))
                    lineTo(x(.24f), y(-.74f)); lineTo(x(.08f), y(-.74f)); lineTo(x(.08f), y(-.58f)); close()
                })
            }
        }
        band(.68f, .64f, .92f)
        bg.color = shine
        c.drawCircle(x(-.42f), y(.78f), r * .05f, bg)
    }

    private fun drawCaissaEmblem(c: Canvas, cx: Float, cy: Float, radius: Float) {
        val gold = 0xffffc66d.toInt()
        val pale = 0xffffe8c4.toInt()
        val dark = 0xff21131b.toInt()
        bg.style = Paint.Style.FILL
        bg.color = 0xff38212b.toInt()
        c.drawCircle(cx, cy, radius * 1.08f, bg)
        bg.color = gold
        bg.style = Paint.Style.STROKE
        bg.strokeWidth = radius * 0.045f
        c.drawCircle(cx, cy, radius, bg)
        bg.style = Paint.Style.FILL

        // Stylized feathered wings, kept symmetrical around the character.
        val leftWing = Path().apply {
            moveTo(cx - radius * .20f, cy - radius * .12f)
            cubicTo(cx - radius * .72f, cy - radius * .75f, cx - radius * .95f, cy - radius * .12f, cx - radius * .55f, cy + radius * .43f)
            cubicTo(cx - radius * .48f, cy + radius * .10f, cx - radius * .30f, cy + radius * .02f, cx - radius * .20f, cy - radius * .12f)
            close()
        }
        val rightWing = Path(leftWing).apply { transform(Matrix().apply { setScale(-1f, 1f, cx, cy) }) }
        bg.color = 0xffc98b4d.toInt()
        c.drawPath(leftWing, bg)
        c.drawPath(rightWing, bg)
        bg.color = 0xffffdda0.toInt()
        for (i in 0..2) {
            val yy = cy - radius * .20f + i * radius * .20f
            c.drawLine(cx - radius * .68f, yy, cx - radius * .32f, yy + radius * .19f, bg)
            c.drawLine(cx + radius * .68f, yy, cx + radius * .32f, yy + radius * .19f, bg)
        }
        // Head, hair and armored torso are original vector stand-ins, not extracted art.
        bg.color = 0xff2a1820.toInt()
        c.drawOval(cx - radius * .28f, cy - radius * .48f, cx + radius * .28f, cy + radius * .12f, bg)
        bg.color = pale
        c.drawCircle(cx, cy - radius * .27f, radius * .19f, bg)
        bg.color = 0xff6f3d36.toInt()
        c.drawOval(cx - radius * .23f, cy - radius * .06f, cx + radius * .23f, cy + radius * .58f, bg)
        bg.color = gold
        val crown = Path().apply {
            moveTo(cx - radius * .22f, cy - radius * .42f)
            lineTo(cx - radius * .18f, cy - radius * .62f)
            lineTo(cx, cy - radius * .48f)
            lineTo(cx + radius * .18f, cy - radius * .62f)
            lineTo(cx + radius * .22f, cy - radius * .42f)
            close()
        }
        c.drawPath(crown, bg)
        bg.color = pale
        c.drawCircle(cx, cy - radius * .49f, radius * .045f, bg)
        bg.color = dark
        bg.style = Paint.Style.STROKE
        bg.strokeWidth = radius * .035f
        c.drawCircle(cx, cy, radius * 1.08f, bg)
        bg.style = Paint.Style.FILL
    }

    // Original independent Natalia character silhouette.
    private fun drawNataliaEmblem(c: Canvas, cx: Float, cy: Float, radius: Float) {
        val silver = 0xffc9d8e8.toInt()
        val ice = 0xffeff5ff.toInt()
        val blue = 0xff58718f.toInt()
        bg.style = Paint.Style.FILL
        bg.color = 0xff1b2638.toInt()
        c.drawCircle(cx, cy, radius * 1.08f, bg)
        bg.color = silver
        bg.style = Paint.Style.STROKE
        bg.strokeWidth = radius * .045f
        c.drawCircle(cx, cy, radius, bg)
        bg.style = Paint.Style.FILL
        bg.color = 0xff27364c.toInt()
        val hair = Path().apply {
            moveTo(cx-radius*.25f, cy-radius*.48f)
            cubicTo(cx-radius*.92f, cy-radius*.30f, cx-radius*.72f, cy+radius*.58f, cx-radius*.12f, cy+radius*.68f)
            cubicTo(cx-radius*.38f, cy+radius*.18f, cx-radius*.30f, cy-radius*.08f, cx-radius*.25f, cy-radius*.48f)
            close()
        }
        c.drawPath(hair, bg)
        val mantle = Path().apply {
            moveTo(cx+radius*.18f, cy-radius*.12f)
            cubicTo(cx+radius*.88f, cy+radius*.05f, cx+radius*.72f, cy+radius*.70f, cx+radius*.12f, cy+radius*.65f)
            lineTo(cx+radius*.02f, cy+radius*.18f)
            close()
        }
        bg.color = blue
        c.drawPath(mantle, bg)
        bg.color = ice
        c.drawCircle(cx, cy-radius*.28f, radius*.19f, bg)
        bg.color = 0xff263449.toInt()
        c.drawOval(cx-radius*.30f, cy-radius*.52f, cx+radius*.25f, cy+radius*.12f, bg)
        bg.color = ice
        c.drawOval(cx-radius*.18f, cy-radius*.40f, cx+radius*.17f, cy-radius*.12f, bg)
        bg.color = silver
        val crescent = Path().apply {
            moveTo(cx-radius*.30f, cy-radius*.48f)
            cubicTo(cx-radius*.10f, cy-radius*.83f, cx+radius*.30f, cy-radius*.68f, cx+radius*.36f, cy-radius*.40f)
            cubicTo(cx+radius*.10f, cy-radius*.56f, cx-radius*.08f, cy-radius*.54f, cx-radius*.30f, cy-radius*.48f)
            close()
        }
        c.drawPath(crescent, bg)
        bg.color = ice
        c.drawCircle(cx+radius*.48f, cy-radius*.12f, radius*.035f, bg)
        bg.style = Paint.Style.STROKE
        bg.strokeWidth = radius*.035f
        bg.color = 0xff101a29.toInt()
        c.drawCircle(cx, cy, radius*1.08f, bg)
        bg.style = Paint.Style.FILL
    }

    private fun drawSelectedCharacter(c: Canvas, cx: Float, cy: Float, radius: Float) {
        if (selectedAvatar == "NATALIA") drawNataliaEmblem(c, cx, cy, radius)
        else drawCaissaEmblem(c, cx, cy, radius)
    }
    private fun drawMenuScreen(c: Canvas, w: Float, h: Float) {
        val gold = 0xffffc66d.toInt()
        val cream = 0xffffe8c4.toInt()
        val muted = 0xffc4ad91.toInt()
        val rects = mutableMapOf<String, RectF>()
        text.typeface = Typeface.create("serif", Typeface.BOLD)
        text.color = gold
        text.textSize = w * 0.105f
        c.drawText("CHESS HEROZ", w / 2, h * 0.13f, text)
        if (screen == "HOME") {
            bg.color = 0x99b85d38.toInt()
            c.drawRoundRect(w*.30f,h*.145f,w*.70f,h*.148f,w*.01f,w*.01f,bg)
        }
        text.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        text.color = muted
        text.textSize = w * 0.032f
        c.drawText("THE KINGDOM AWAITS", w / 2, h * 0.17f, text)

        if (screen == "HOME") {
            // Warm ember halo and restrained side-flame accents evoke the
            // original dark fantasy home screen without using copied artwork.
            bg.shader = RadialGradient(
                w / 2f, h * .275f, w * .43f,
                intArrayOf(0x553f1820, 0x332b1018, 0x000c0a10),
                floatArrayOf(0f, .58f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawCircle(w / 2f, h * .275f, w * .43f, bg)
            bg.shader = null
            bg.style = Paint.Style.STROKE
            bg.strokeCap = Paint.Cap.ROUND
            bg.strokeWidth = w * .004f
            bg.color = 0x66e66b35
            val flameLeft = Path().apply {
                moveTo(w*.13f,h*.34f)
                cubicTo(w*.08f,h*.29f,w*.16f,h*.25f,w*.12f,h*.21f)
                moveTo(w*.19f,h*.37f)
                cubicTo(w*.14f,h*.31f,w*.22f,h*.29f,w*.18f,h*.24f)
            }
            val flameRight = Path().apply {
                moveTo(w*.87f,h*.34f)
                cubicTo(w*.92f,h*.29f,w*.84f,h*.25f,w*.88f,h*.21f)
                moveTo(w*.81f,h*.37f)
                cubicTo(w*.86f,h*.31f,w*.78f,h*.29f,w*.82f,h*.24f)
            }
            c.drawPath(flameLeft,bg)
            c.drawPath(flameRight,bg)
            bg.style = Paint.Style.FILL
            bg.color = 0x99ffc66d.toInt()
            c.drawCircle(w*.12f,h*.31f,w*.006f,bg)
            c.drawCircle(w*.87f,h*.28f,w*.005f,bg)
            c.drawCircle(w*.19f,h*.22f,w*.004f,bg)

            // Decorative opposing chess-piece ranks frame the selected hero.
            val piecesLayer = c.saveLayerAlpha(0f,0f,w,h,205)
            val pieceRadius = w*.034f
            drawFantasyPiece(c,w*.16f,h*.275f,pieceRadius,'Q')
            drawFantasyPiece(c,w*.23f,h*.335f,pieceRadius*.88f,'N')
            drawFantasyPiece(c,w*.12f,h*.365f,pieceRadius*.78f,'R')
            drawFantasyPiece(c,w*.84f,h*.275f,pieceRadius,'q')
            drawFantasyPiece(c,w*.77f,h*.335f,pieceRadius*.88f,'n')
            drawFantasyPiece(c,w*.88f,h*.365f,pieceRadius*.78f,'r')
            c.restoreToCount(piecesLayer)

            val heroX = w / 2f
            val heroY = h * .245f
            val heroRadius = w * .095f
            bg.shader = RadialGradient(heroX,heroY,heroRadius*1.65f,
                intArrayOf(0x55ffc66d,0x22b85d38,0x000c0a10),
                floatArrayOf(0f,.62f,1f),Shader.TileMode.CLAMP)
            c.drawCircle(heroX,heroY,heroRadius*1.65f,bg)
            bg.shader = null
            bg.style = Paint.Style.STROKE
            bg.strokeWidth = w*.0018f
            bg.color = 0x77ffc66d
            c.drawCircle(heroX,heroY,heroRadius*1.28f,bg)
            bg.color = 0x33ffe8c4
            c.drawCircle(heroX,heroY,heroRadius*1.40f,bg)
            bg.style = Paint.Style.FILL
            for (spark in 0 until 12) {
                val angle = spark * (Math.PI / 6.0)
                val distance = heroRadius * if (spark % 2 == 0) 1.38f else 1.48f
                val sx = heroX + kotlin.math.cos(angle).toFloat()*distance
                val sy = heroY + kotlin.math.sin(angle).toFloat()*distance
                bg.color = if (spark % 3 == 0) 0xffffe8c4.toInt() else 0xffffc66d.toInt()
                c.drawCircle(sx,sy,if(spark%3==0) w*.0032f else w*.0021f,bg)
            }
            c.save()
            c.scale(avatarIntroScale, avatarIntroScale, heroX, heroY)
            drawSelectedCharacter(c, heroX, heroY, heroRadius)
            c.restore()
            text.typeface = Typeface.create("serif", Typeface.BOLD)
            text.color = cream
            text.textSize = w * 0.075f
            c.drawText(selectedAvatar, w / 2, h * 0.365f, text)
            text.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            text.color = muted
            text.textSize = w * 0.035f
            c.drawText("Your offline chess companion", w / 2, h * 0.405f, text)
            val resumable = canContinue()
            val labels = (if (resumable) listOf("CONTINUE") else emptyList()) + listOf("PLAY NOW", "PRACTICE", "COLLECTION", "SETTINGS")
            val bw = w * 0.78f
            val bh = h * (if (resumable) 0.07f else 0.085f)
            val gap = h * (if (resumable) 0.018f else 0.025f)
            val startY = h * 0.46f
            labels.forEachIndexed { index, label ->
                val top = startY + index * (bh + gap)
                val r = RectF((w - bw) / 2, top, (w + bw) / 2, top + bh)
                rects[label] = r
                bg.color = 0x99000000.toInt()
                c.drawRoundRect(r.left,r.top+h*.008f,r.right,r.bottom+h*.008f,14f,14f,bg)
                bg.shader = LinearGradient(r.left,r.top,r.left,r.bottom,
                    if (index == 0) intArrayOf(0xff87462f.toInt(),0xff482633.toInt(),0xff2a1b27.toInt())
                    else intArrayOf(0xff49343b.toInt(),0xff2d222b.toInt(),0xff211922.toInt()),
                    floatArrayOf(0f,.48f,1f),Shader.TileMode.CLAMP)
                c.drawRoundRect(r, 14f, 14f, bg)
                bg.shader = null
                bg.color = gold
                bg.style = Paint.Style.STROKE
                bg.strokeWidth = if (index == 0) 3f else 1.5f
                c.drawRoundRect(r, 14f, 14f, bg)
                bg.color = 0x55fff0c7
                bg.strokeWidth = 0.8f
                c.drawRoundRect(r.left+3f,r.top+3f,r.right-3f,r.bottom-3f,11f,11f,bg)
                bg.style = Paint.Style.FILL
                text.color = cream
                text.typeface = Typeface.create("serif", Typeface.BOLD)
                text.textSize = w * 0.045f
                c.drawText(label, r.centerX(), r.centerY() + w * 0.015f, text)
            }
            text.color = muted
            text.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            text.textSize = w * 0.027f
            c.drawText("OFFLINE PLAY  •  NO ACCOUNT REQUIRED", w / 2, h * 0.93f, text)
        } else if (screen == "PRACTICE") {
            text.color = cream
            text.typeface = Typeface.create("serif", Typeface.BOLD)
            text.textSize = w * 0.075f
            c.drawText("PRACTICE", w / 2, h * 0.27f, text)
            text.color = muted
            text.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            text.textSize = w * 0.032f
            c.drawText("CHOOSE YOUR $selectedAvatar CHALLENGE", w / 2, h * 0.32f, text)
            val levels = listOf("EASY", "NORMAL", "HARD")
            levels.forEachIndexed { index, level ->
                val top = h * .39f + index * h * .105f
                val r = RectF(w*.10f, top, w*.90f, top+h*.08f)
                rects["PRACTICE_LEVEL_$index"] = r
                bg.color = if (difficulty == index) 0xff68402e.toInt() else 0xff2b2028.toInt()
                c.drawRoundRect(r, 12f, 12f, bg)
                bg.color = gold
                bg.style = Paint.Style.STROKE
                bg.strokeWidth = if (difficulty == index) 3f else 1.5f
                c.drawRoundRect(r, 12f, 12f, bg)
                bg.style = Paint.Style.FILL
                text.color = cream
                text.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                text.textSize = w*.041f
                c.drawText(level + if (difficulty == index) "  •  SELECTED" else "", r.centerX(), r.centerY()+w*.014f, text)
            }
            val start = RectF(w*.10f,h*.73f,w*.90f,h*.815f)
            rects["START_PRACTICE"] = start
            bg.color = 0xff593044.toInt()
            c.drawRoundRect(start, 14f, 14f, bg)
            bg.color = gold
            bg.style = Paint.Style.STROKE
            bg.strokeWidth = 2.5f
            c.drawRoundRect(start,14f,14f,bg)
            bg.style = Paint.Style.FILL
            text.color = cream
            text.typeface = Typeface.create("serif",Typeface.BOLD)
            text.textSize = w*.043f
            c.drawText("START PRACTICE",w/2,start.centerY()+w*.015f,text)
            val back = RectF(w*.25f,h*.85f,w*.75f,h*.92f)
            rects["BACK"] = back
            bg.color = 0xff2b2028.toInt()
            c.drawRoundRect(back,12f,12f,bg)
            bg.color = gold
            bg.style = Paint.Style.STROKE
            bg.strokeWidth = 1.5f
            c.drawRoundRect(back,12f,12f,bg)
            bg.style = Paint.Style.FILL
            text.color = cream
            text.textSize = w*.034f
            c.drawText("BACK TO HOME",w/2,back.centerY()+w*.012f,text)
        } else if (screen == "COLLECTION") {
            text.color = cream
            text.typeface = Typeface.create("serif", Typeface.BOLD)
            text.textSize = w * 0.075f
            c.drawText("COLLECTION", w / 2, h * 0.27f, text)
            val tabs = listOf("BOARDS", "AVATARS")
            tabs.forEachIndexed { index, tab ->
                val r = RectF(w*(if(index==0) .09f else .52f), h*.32f, w*(if(index==0) .48f else .91f), h*.395f)
                rects["TAB_$tab"] = r
                bg.color = if (collectionTab == tab) 0xff68402e.toInt() else 0xff2b2028.toInt()
                c.drawRoundRect(r, 12f, 12f, bg)
                bg.color = gold
                bg.style = Paint.Style.STROKE
                bg.strokeWidth = 1.8f
                c.drawRoundRect(r, 12f, 12f, bg)
                bg.style = Paint.Style.FILL
                text.color = cream
                text.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                text.textSize = w*.037f
                c.drawText(tab, r.centerX(), r.centerY()+w*.012f, text)
            }
            if (collectionTab == "BOARDS") {
                val r = RectF(w*.10f,h*.44f,w*.90f,h*.57f)
                rects["BOARD THEME"] = r
                bg.color = 0xff2b2028.toInt()
                c.drawRoundRect(r, 14f, 14f, bg)
                bg.color = gold
                bg.style = Paint.Style.STROKE
                bg.strokeWidth = 1.8f
                c.drawRoundRect(r,14f,14f,bg)
                bg.style = Paint.Style.FILL
                text.color = cream
                text.textSize = w*.042f
                text.typeface = Typeface.create("sans-serif",Typeface.BOLD)
                c.drawText(listOf("CLASSIC","SLATE","FOREST")[boardTheme],w/2,r.centerY()+w*.014f,text)
                val sw=w*.18f
                for(j in 0..1) {
                    bg.color=if(j==0) boardPalettes[boardTheme].first else boardPalettes[boardTheme].second
                    c.drawRect(w/2-sw, r.bottom+h*.035f, w/2, r.bottom+h*.095f, bg)
                    c.drawRect(w/2, r.bottom+h*.035f, w/2+sw, r.bottom+h*.095f, bg)
                }
                text.color=muted
                text.textSize=w*.03f
                c.drawText("Tap the board to change its colours",w/2,h*.70f,text)
            } else {
                val names = listOf("CAISSA","NATALIA")
                names.forEachIndexed { index, name ->
                    val cx = w*(if(index==0) .30f else .70f)
                    val cy = h*.54f
                    val r = RectF(cx-w*.20f,h*.43f,cx+w*.20f,h*.72f)
                    rects["AVATAR_$name"] = r
                    bg.color = if(selectedAvatar==name) 0xff68402e.toInt() else 0xff2b2028.toInt()
                    c.drawRoundRect(r,16f,16f,bg)
                    bg.color=gold
                    bg.style=Paint.Style.STROKE
                    bg.strokeWidth=if(selectedAvatar==name) 3f else 1.5f
                    c.drawRoundRect(r,16f,16f,bg)
                    bg.style=Paint.Style.FILL
                    if (name == "NATALIA") drawNataliaEmblem(c,cx,cy-w*.015f,w*.075f) else drawCaissaEmblem(c,cx,cy-w*.015f,w*.075f)
                    text.color=cream
                    text.typeface=Typeface.create("serif",Typeface.BOLD)
                    text.textSize=w*.038f
                    c.drawText(name,cx,h*.665f,text)
                    text.color=muted
                    text.textSize=w*.025f
                    c.drawText(if(selectedAvatar==name) "SELECTED" else "SELECT",cx,h*.70f,text)
                }
                text.color=muted
                text.textSize=w*.026f
                c.drawText("Original-style independent character placeholders",w/2,h*.78f,text)
            }
            val back = RectF(w*.25f,h*.84f,w*.75f,h*.92f)
            rects["BACK"] = back
            bg.color=0xff2b2028.toInt()
            c.drawRoundRect(back,12f,12f,bg)
            bg.color=gold
            bg.style=Paint.Style.STROKE
            bg.strokeWidth=1.6f
            c.drawRoundRect(back,12f,12f,bg)
            bg.style=Paint.Style.FILL
            text.color=cream
            text.textSize=w*.036f
            c.drawText("BACK TO HOME",w/2,back.centerY()+w*.012f,text)
        } else {
            text.color = cream
            text.typeface = Typeface.create("serif", Typeface.BOLD)
            text.textSize = w * 0.075f
            c.drawText("SETTINGS", w / 2, h * 0.27f, text)
            val options = listOf(
                "DIFFICULTY" to "$selectedAvatar LEVEL  •  ${listOf("EASY","NORMAL","HARD")[difficulty]}",
                "VOICE" to "OPENING VOICE  •  ${if (voiceAnnouncements) "ON" else "OFF"}",
                "SOUND" to "GAME SOUND  •  ${if (soundEffects) "ON" else "OFF"}",
                "BACK" to "BACK TO HOME"
            )
            options.forEachIndexed { index, pair ->
                val top = h * 0.38f + index * h * 0.13f
                val r = RectF(w * 0.10f, top, w * 0.90f, top + h * 0.095f)
                rects[pair.first] = r
                bg.color = 0xff2b2028.toInt()
                c.drawRoundRect(r, 12f, 12f, bg)
                bg.color = gold
                bg.style = Paint.Style.STROKE
                bg.strokeWidth = 1.8f
                c.drawRoundRect(r, 12f, 12f, bg)
                bg.style = Paint.Style.FILL
                text.color = cream
                text.textSize = w * 0.037f
                text.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                c.drawText(pair.second, r.centerX(), r.centerY() + w * 0.012f, text)
            }
            text.color = muted
            text.textSize = w * 0.028f
            text.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            c.drawText("Changes apply to your offline practice game", w / 2, h * 0.91f, text)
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

    private fun startMoveAnimation(move: Move, piece: Char) {
        moveAnimator?.cancel()
        animatedMove = move
        animatedPiece = piece
        moveProgress = 0f
        moveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 190L
            addUpdateListener {
                moveProgress = it.animatedValue as Float
                if (moveProgress >= 1f) {
                    animatedMove = null
                    animatedPiece = ' '
                }
                invalidate()
            }
            start()
        }
        impactAnimator?.cancel()
        impactMove = move
        impactKind = when {
            lastCapture -> "CAPTURE"
            move.promotion != ' ' -> "PROMOTION"
            piece.lowercaseChar() == 'k' && kotlin.math.abs(move.to - move.from) == 2 -> "CASTLE"
            else -> ""
        }
        impactProgress = 0f
        if (impactKind.isNotEmpty()) {
            impactAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = if (impactKind == "CAPTURE") 330L else 420L
                addUpdateListener {
                    impactProgress = it.animatedValue as Float
                    if (impactProgress >= 1f) impactMove = null
                    invalidate()
                }
                start()
            }
        } else {
            impactMove = null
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

    private fun resetGame() {
        cancelPendingAiTurn()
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
