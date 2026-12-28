package com.chessheroz.offline

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputFilter
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.widget.*
import java.io.File

/**
 * The player's own engines: add them, test them, let them play each other, LYRA or a rival online.
 * Engines written by an AI stay on this phone; only moves, a name and a rating go to the rival.
 *
 * With [PLAY] it starts a match at once: against somebody who is looking for a game too, or else against LYRA or ORION.
 */
class ArenaActivity : Activity() {
    companion object {
        const val PLAY = "play"
        private const val OPEN_FILE = 7
        private const val YOU = "YOU"
        private const val LYRA = "LYRA"
        /** How long PLAY looks for a person before the computer steps in. */
        private const val PATIENCE = 12_000L
    }

    private val folder by lazy { File(filesDir, "engines") }
    private val settings by lazy { getSharedPreferences("chess_heroz_preferences", MODE_PRIVATE) }
    private val main = Handler(Looper.getMainLooper())
    private lateinit var js: JsEngines
    private lateinit var sounds: Sounds
    private lateinit var root: FrameLayout
    private var match: MatchView? = null
    private var session: OnlineSession? = null
    private var link: OnlineLink? = null
    private var me = YOU
    private var lastChance = false
    private var again: () -> Unit = {}
    private var back: () -> Unit = { finish() }
    private var codeField: EditText? = null
    private var waitingText: TextView? = null
    private var tests = 0
    private val direct by lazy { intent.getBooleanExtra(PLAY, false) }
    private val stepIn = Runnable { computerStepsIn() }
    private val pulse = object : Runnable {
        override fun run() { val open = session ?: return; open.tick(SystemClock.elapsedRealtime()); showWaiting(); main.postDelayed(this, 1_000L) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = GothicArt.INK
        window.navigationBarColor = GothicArt.INK
        js = JsEngines(this)
        sounds = Sounds(this).apply { effectsOn = settings.getBoolean("sound_effects", true); musicOn = settings.getBoolean("music", true) }
        PlayerEngines.load(folder)
        root = FrameLayout(this).apply { setBackgroundColor(GothicArt.INK) }
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            } else {
                @Suppress("DEPRECATION")
                view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }
        setContentView(root)
        if (direct) playNow() else menu()
    }

    override fun onPause() { super.onPause(); Account.sync(this); main.removeCallbacks(pulse); match?.pause(); sounds.pause() }
    override fun onResume() { super.onResume(); sounds.resume(); match?.resume(); if (session != null) main.post(pulse) }

    override fun onDestroy() {
        super.onDestroy()
        main.removeCallbacksAndMessages(null)
        match?.close()
        session?.close(); session = null
        js.close()
        sounds.release()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = back()

    // ---------------------------------------------------------------- building blocks

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun plate(fill: Int, edge: Int) = GradientDrawable().apply { setColor(fill); cornerRadius = dp(8).toFloat(); setStroke(dp(1), edge) }

    private fun text(value: String, size: Float = 15f, color: Int = GothicArt.IVORY, title: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (title) typeface = Typeface.create("serif", Typeface.BOLD)
    }

    private fun button(value: String, strong: Boolean = false, action: () -> Unit) = Button(this).apply {
        text = value; textSize = 15f; isAllCaps = false; stateListAnimator = null; minHeight = dp(48)
        setTextColor(if (strong) GothicArt.IVORY else GothicArt.GLOW)
        background = plate(if (strong) 0xff7a0f12.toInt() else 0xff1c1010.toInt(), 0xff9a6a2c.toInt())
        setOnClickListener { sounds.play("click"); action() }
    }

    private fun input(hint: String, value: String, limit: Int) = EditText(this).apply {
        setHint(hint); setText(value); textSize = 16f
        setTextColor(GothicArt.IVORY); setHintTextColor(0xff8a7560.toInt())
        background = plate(0xff140b0b.toInt(), 0xff5a4326.toInt()); setPadding(dp(12), dp(10), dp(12), dp(10))
        filters = arrayOf(InputFilter.LengthFilter(limit))
        setSingleLine()
    }

    private fun choice(items: List<Pair<String, String>>, chosen: String?): Spinner = Spinner(this).apply {
        val names = object : ArrayAdapter<String>(this@ArenaActivity, android.R.layout.simple_spinner_item, items.map { it.second }) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup) = (super.getView(position, convertView, parent) as TextView).apply { setTextColor(GothicArt.IVORY); textSize = 16f; minHeight = dp(48); gravity = Gravity.CENTER_VERTICAL }
            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup) = (super.getDropDownView(position, convertView, parent) as TextView).apply { setTextColor(GothicArt.IVORY); textSize = 16f; minHeight = dp(48); gravity = Gravity.CENTER_VERTICAL }
        }
        names.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        adapter = names
        background = plate(0xff140b0b.toInt(), 0xff5a4326.toInt())
        setPopupBackgroundDrawable(plate(0xff1c1010.toInt(), 0xff9a6a2c.toInt()))
        setSelection(items.indexOfFirst { it.first == chosen }.coerceAtLeast(0))
        tag = items
    }

    @Suppress("UNCHECKED_CAST")
    private val Spinner.id2: String get() = (tag as List<Pair<String, String>>)[selectedItemPosition].first

    private fun page(title: String, onBack: () -> Unit, fill: LinearLayout.() -> Unit) {
        endMatch()
        codeField = null; waitingText = null
        back = onBack
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(14), dp(18), dp(28)) }
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(button("Back", action = onBack), LinearLayout.LayoutParams(dp(76), -2))
        head.addView(text(title, 23f, GothicArt.GLOW, true).apply { setPadding(dp(14), 0, 0, 0) })
        column.addView(head)
        column.fill()
        root.removeAllViews()
        root.addView(ScrollView(this).apply { addView(column); isFillViewport = true })
        sounds.music(MatchMusicDirector.Phase.MENU)
    }

    private fun LinearLayout.put(view: View, gap: Int = 10) { addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(gap) }) }

    private fun LinearLayout.pair(first: View, second: View, gap: Int = 10) = put(LinearLayout(context).apply {
        addView(first, LinearLayout.LayoutParams(0, -2, 1f)); addView(second, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(10) })
    }, gap)

    private fun say(value: String) = Toast.makeText(this, value, Toast.LENGTH_LONG).show()

    // ---------------------------------------------------------------- players and ratings

    private fun record(id: String) = Record.load(settings.getString("arena_$id", "").orEmpty())

    private fun myName() = PlayerEngines.cleanTitle(settings.getString("arena_name", null) ?: "PLAYER")

    private fun players(people: Boolean, rulers: Boolean): List<Pair<String, String>> =
        (if (people) listOf(YOU to "You") else emptyList()) + PlayerEngines.all.map { it.id to it.title } +
            (if (rulers) listOf("Easy", "Normal", "Hard").mapIndexed { i, level -> "$LYRA$i" to "Lyra, $level" } else emptyList())

    /** The player [id] for a match against [rival]; [ruler] names the computer's figure. */
    private fun seat(id: String, rival: String = "", ruler: String = ""): Seat {
        val beaten = settings.getInt("beaten_${id}_$rival", 0)
        if (id.startsWith(LYRA)) {
            val level = id.last() - '0'
            return Seat(Seat.Kind.RULER, id, ruler.ifEmpty { "LYRA ${listOf("EASY", "NORMAL", "HARD")[level]}" }, Record.ruler(level), 0xff6a2a55.toInt(), level = level,
                streak = record("ruler_$id").streak, beaten = beaten, portrait = ruler.ifEmpty { GothicArt.QUEEN })
        }
        val engine = PlayerEngines.find(id)
        val own = record(if (engine == null) YOU else id)
        return if (engine == null) Seat(Seat.Kind.PERSON, YOU, myName(), own.rating, 0xff2f6fb0.toInt(), streak = own.streak, beaten = beaten, portrait = GothicArt.PLAYER, avatar = PlayerCard.avatar(settings), photo = PlayerCard.photo(settings))
        else Seat(Seat.Kind.ENGINE, id, engine.title, own.rating, engine.color, engine, streak = own.streak, beaten = beaten)
    }

    // ---------------------------------------------------------------- menu

    private fun menu() = page("Engine arena", { finish() }) {
        if (Account.config(context) != null) {
            val session = Account.session(context)
            put(button(if (session == null) "Sign in to save your progress" else "Account: ${session.provider}") { startActivity(Intent(context, LoginActivity::class.java)) }, 20)
        }
        put(button("Your profile") { startActivity(Intent(context, ProfileActivity::class.java)) }, 10)
        put(button("Weekly ranking") { startActivity(Intent(context, RankingActivity::class.java)) }, 10)
        put(text("Your engines", 19f, GothicArt.GLOW, true), 20)
        if (PlayerEngines.all.isEmpty()) put(text("No engine yet. Ask any AI to write one with the ready-made prompt, paste its answer here, and send it into matches.", color = GothicArt.MUTED), 6)
        for (engine in PlayerEngines.all) {
            val r = record(engine.id)
            val name = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(engine.title, 17f, title = true)); addView(text("${r.rating}   ${r.wins} won, ${r.draws} drawn, ${r.losses} lost", 13f, GothicArt.MUTED))
            }
            put(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(8), dp(8), dp(8)); background = plate(0xff140b0b.toInt(), engine.color)
                addView(name, LinearLayout.LayoutParams(0, -2, 1f)); addView(button("Edit") { editor(engine) }, LinearLayout.LayoutParams(dp(76), -2))
            })
        }
        if (PlayerEngines.all.size < PlayerEngines.MAX_ENGINES) put(button("Add an engine", PlayerEngines.all.isEmpty()) { editor(null) }, 12)

        put(text("Match on this phone", 19f, GothicArt.GLOW, true), 28)
        val first = PlayerEngines.all.firstOrNull()?.id
        val white = choice(players(true, true), settings.getString("arena_white", first ?: YOU))
        val black = choice(players(true, true), settings.getString("arena_black", PlayerEngines.all.getOrNull(1)?.id ?: "${LYRA}1"))
        pair(text("White", 13f, GothicArt.MUTED), text("Black", 13f, GothicArt.MUTED), 6)
        pair(white, black, 4)
        put(button("Start match", PlayerEngines.all.isNotEmpty()) {
            if (white.id2 == YOU && black.id2 == YOU) say("Choose an engine for at least one side.") else {
                settings.edit().putString("arena_white", white.id2).putString("arena_black", black.id2).apply()
                local(white.id2, black.id2)
            }
        }, 12)

        put(text("Online match", 19f, GothicArt.GLOW, true), 28)
        put(text("Play yourself, or let your engine play for you. Your rival sees your name, rating and moves, never your code.", 14f, GothicArt.MUTED), 6)
        val name = input("Your name", settings.getString("arena_name", "").orEmpty(), 14)
        val who = choice(players(true, false), settings.getString("arena_me", YOU))
        pair(name, who)
        fun ready() { settings.edit().putString("arena_name", name.text.toString()).putString("arena_me", who.id2).apply(); me = who.id2 }
        put(button("Find a rival", true) { ready(); online(null, true) }, 12)
        val code = input("Room code", "", 8).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS }
        put(button("Open a room for a friend") { ready(); online(null, false) })
        pair(code, button("Join room") {
            val room = RoomCode.clean(code.text.toString())
            if (room == null) say("A room code has 6 letters and numbers.") else { ready(); online(room, false) }
        })
        put(button("Privacy") {
            AlertDialog.Builder(context).setTitle("Privacy").setMessage(assets.open("privacy.txt").bufferedReader().use { it.readText() }).setPositiveButton("Close", null).show()
        }, 28)
    }

    // ---------------------------------------------------------------- editor

    private fun editor(engine: PlayerEngine?) {
        val name = input("Name of the engine", engine?.title.orEmpty(), 14)
        val code = input("Paste the code here", engine?.code.orEmpty(), PlayerEngines.MAX_CODE + 20_000).apply {
            isSingleLine = false; typeface = Typeface.MONOSPACE; textSize = 12f; gravity = Gravity.TOP; minLines = 8; maxLines = 14
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isVerticalScrollBarEnabled = true
            setOnTouchListener { view, _ -> view.parent.requestDisallowInterceptTouchEvent(view.hasFocus()); false }
        }
        val report = text("", 14f)
        fun changed() = name.text.toString() != engine?.title.orEmpty() || code.text.toString() != engine?.code.orEmpty()
        val leave = {
            tests++; js.stopAll()
            if (!changed()) menu() else AlertDialog.Builder(this).setTitle("Leave without saving?").setPositiveButton("Leave") { _, _ -> menu() }.setNegativeButton("Stay", null).show().let { }
        }
        page(if (engine == null) "New engine" else "Edit engine", leave) {
            put(text("1. Copy the prompt into any AI chat. 2. Copy its answer. 3. Paste it here, test and save.", 14f, GothicArt.MUTED), 12)
            pair(button("Copy AI prompt", true) {
                clipboard().setPrimaryClip(ClipData.newPlainText("Engine prompt", asset("prompt.txt"))); say("Prompt copied. Its last line is for your wishes.")
            }, button("Share prompt") {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, asset("prompt.txt")), "Share prompt"))
            })
            put(name)
            put(code)
            pair(button("Paste") {
                val copied = clipboard().primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this@ArenaActivity)?.toString().orEmpty()
                if (copied.isBlank()) say("Nothing has been copied yet.") else code.setText(PlayerEngines.cleanCode(copied))
            }, button("Open file") {
                try { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), OPEN_FILE) } catch (_: Exception) { say("No app can open files.") }
            })
            pair(button("Load example") { code.setText(asset("example.js")); if (name.text.isBlank()) name.setText("EXAMPLE") }, button("Test") { test(PlayerEngines.cleanCode(code.text.toString()), report) })
            put(report, 6)
            put(button("Save engine", true) {
                val clean = PlayerEngines.cleanCode(code.text.toString())
                val wrong = PlayerEngines.problem(clean)
                if (wrong != null) { report.text = wrong; report.setTextColor(GothicArt.FLAME) }
                else if (PlayerEngines.save(folder, engine?.id, name.text.toString(), clean) == null) say("The engine could not be saved.")
                else { tests++; js.stopAll(); menu() }
            }, 12)
            if (engine != null) put(button("Delete engine") {
                AlertDialog.Builder(context).setTitle("Delete ${engine.title}?").setMessage("Its code and results will be lost.").setNegativeButton("Keep", null)
                    .setPositiveButton("Delete") { _, _ -> PlayerEngines.delete(folder, engine.id); settings.edit().remove("arena_${engine.id}").apply(); menu() }.show()
            }, 24)
        }
        codeField = code
    }

    private fun asset(name: String) = assets.open("engine/$name").bufferedReader().use { it.readText() }
    private fun clipboard() = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val file = data?.data
        if (requestCode != OPEN_FILE || resultCode != RESULT_OK || file == null) return
        try {
            val bytes = contentResolver.openInputStream(file)?.use { it.readNBytesUpTo(PlayerEngines.MAX_CODE + 1) } ?: return
            if (bytes.size > PlayerEngines.MAX_CODE) say("The file is too long.") else codeField?.setText(PlayerEngines.cleanCode(String(bytes)))
        } catch (_: Exception) { say("The file could not be read.") }
    }

    private fun java.io.InputStream.readNBytesUpTo(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val part = ByteArray(8192)
        while (out.size() < limit) { val n = read(part, 0, minOf(part.size, limit - out.size())); if (n < 0) break; out.write(part, 0, n) }
        return out.toByteArray()
    }

    /** Lets the engine play in four positions: start, middle game, promotion near, and a mate in one. */
    private fun test(code: String, report: TextView) {
        fun show(value: String, good: Boolean) { report.text = value; report.setTextColor(if (good) 0xff8fd08a.toInt() else GothicArt.FLAME); Log.i(MatchView.TAG, "test $value") }
        PlayerEngines.problem(code)?.let { show(it, false); return }
        val run = ++tests
        val engine = PlayerEngine("TEST", "TEST", code, 0)
        val games = PlayerEngines.tests
        var slow = 0L; var mate = false
        js.stopAll()
        fun step(index: Int) {
            if (run != tests) return
            if (index == games.size) {
                show("Works. Slowest move ${slow} ms of 600 ms allowed." + (if (slow > 700) " It should watch its time." else "") + if (mate) " It found the mate in one." else " It missed a mate in one.", true)
                js.stopAll(); return
            }
            show("Testing position ${index + 1} of ${games.size}", true)
            val position = games[index].fold(ChessRules.initial()) { p, name -> ChessRules.apply(p, ChessRules.legal(p).first { ChessRules.uci(it) == name }) }
            js.ask("TEST", engine, PlayerEngines.question(position, games[index], 600L, 60_000L, 60_000L), 10_000L) { answer ->
                if (run != tests) return@ask
                when (answer) {
                    is JsEngines.Answer.Failed -> show("Does not work: ${answer.reason}", false)
                    is JsEngines.Answer.Played -> {
                        val move = ChessRules.legal(position).firstOrNull { ChessRules.uci(it) == answer.move }
                        if (move == null) show("Does not work: ${answer.move.take(20)} is not a legal move.", false) else {
                            slow = maxOf(slow, answer.ms)
                            val after = ChessRules.apply(position, move)
                            mate = ChessRules.legal(after).isEmpty() && ChessRules.inCheck(after)
                            step(index + 1)
                        }
                    }
                }
            }
        }
        step(0)
    }

    // ---------------------------------------------------------------- matches

    private fun endMatch() {
        match?.close(); match = null
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun play(white: Seat, black: Seat, online: OnlineSession?) {
        endMatch()
        codeField = null; waitingText = null
        val view = MatchView(this, white, black, js, sounds, online, onOpening = { reward(it) }, onResult = { rate(white, black, it) }, onLeave = { leave() }, onAgain = { again() })
        match = view
        back = { view.askToLeave() }
        root.removeAllViews()
        root.addView(view)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun leave() { closeSession(); if (direct) { endMatch(); finish() } else menu() }

    private fun playNow() {
        me = YOU
        online(null, true)
        main.postDelayed(stepIn, PATIENCE)
    }

    /** Nobody was found in time: the chosen ruler plays, at the level of the settings. */
    private fun computerStepsIn() {
        if (match != null) return
        // Two phones that have just found each other get a little more time.
        if (session?.match != null && session?.match?.peer == null && !lastChance) { lastChance = true; main.postDelayed(stepIn, PATIENCE / 2); return }
        lastChance = false
        closeSession()
        val level = settings.getInt("difficulty", 1).coerceIn(0, 2)
        val ruler = if (settings.getString("selected_avatar", "") == GothicArt.KING) GothicArt.KING else GothicArt.QUEEN
        val mine = seat(YOU, "$LYRA$level"); val other = seat("$LYRA$level", YOU, ruler)
        again = { playNow() }
        if (kotlin.random.Random.nextBoolean()) play(mine, other, null) else play(other, mine, null)
    }

    /** Pays the crowns for an opening the player shows for the first time; 0 if it is known already. */
    private fun reward(name: String): Int {
        val known = settings.getString("unlocked_openings", "").orEmpty().split("|").filter { it.isNotEmpty() }
        val opening = Openings.all.firstOrNull { it.name == name } ?: return 0
        if (name in known) return 0
        settings.edit().putString("unlocked_openings", (known + name).joinToString("|")).putInt("crowns", settings.getInt("crowns", 0) + opening.reward).apply()
        return opening.reward
    }

    private fun local(white: String, black: String) {
        again = { local(black, white) }
        play(seat(white, black), seat(black, white), null)
    }

    /** New records after a match. The computer's rating is fixed and the rival's is kept on his phone. */
    private fun rate(white: Seat, black: Seat, game: ArenaGame): Map<String, Record> {
        // A match of an engine against itself says nothing.
        if (white.id == black.id) return emptyMap()
        val score = when (game.winner) { true -> 1.0; false -> .0; null -> .5 }
        val edit = settings.edit(); val changed = HashMap<String, Record>()
        for ((player, other, points) in listOf(Triple(white, black, score), Triple(black, white, 1.0 - score))) {
            if (player.kind == Seat.Kind.REMOTE) continue
            val ruler = player.kind == Seat.Kind.RULER; val key = if (ruler) "ruler_${player.id}" else player.id
            val now = record(key).after(points, other.rating).let { if (ruler) it.copy(rating = player.rating) else it }
            changed[player.id] = now
            edit.putString("arena_$key", now.save())
            if (points == 1.0 && other.kind != Seat.Kind.REMOTE) edit.putInt("beaten_${player.id}_${other.id}", settings.getInt("beaten_${player.id}_${other.id}", 0) + 1)
        }
        edit.apply()
        val mate = game.end == ArenaGame.End.CHECKMATE
        for ((player, other, points) in listOf(Triple(white, black, score), Triple(black, white, 1.0 - score))) if (Ranking.counts(player, other, game.moves.size, mate)) {
            val won = Ranking.points(points, other)
            Ranking.add(settings, Ranking.Results(Ranking.week(AccountServer.now()), won, if (points == 1.0) 1 else 0, if (points == .5) 1 else 0, if (points == .0) 1 else 0))
            if (won > 0) say(if (Account.session(this) != null) "Weekly ranking: +$won" else "+$won for the weekly ranking. Sign in to take part.")
        }
        Account.sync(this)
        return changed
    }

    // ---------------------------------------------------------------- online

    private fun online(code: String?, quick: Boolean) {
        closeSession()
        val player = seat(me)
        var open: OnlineSession? = null
        val link = OnlineLink(code?.let { RoomCode.server(it) } ?: if (quick) 0 else null,
            { topic, data -> main.post { val now = SystemClock.elapsedRealtime(); val current = open; if (current != null && session === current) current.receive(topic, data, now).forEach { heard(it) } } },
            { main.post { link?.let { Log.i(MatchView.TAG, if (it.connected) "online server ${it.server}" else "offline ${it.trouble}") }; showWaiting() } })
        open = OnlineSession(Profile(player.title, player.kind == Seat.Kind.ENGINE, player.rating, player.avatar), link, code, quick)
        session = open
        this.link = link
        again = { val current = session; if (current?.match?.rematch() == true) started(); current?.sync() }
        waiting()
        showWaiting()
        main.post(pulse)
    }

    /** Black screen with a glowing knight while a rival is looked for. */
    private fun waiting() {
        endMatch()
        codeField = null
        back = { leave() }
        fun glow(from: Float) = AlphaAnimation(from, 1f).apply { duration = 1_000; repeatCount = Animation.INFINITE; repeatMode = Animation.REVERSE }
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(32), dp(24), dp(32), dp(24)); setBackgroundColor(Color.BLACK) }
        column.addView(text("Now matching", 21f, 0xffff3b30.toInt()).apply { gravity = Gravity.CENTER; letterSpacing = .06f; startAnimation(glow(.25f)) })
        column.addView(ImageView(this).apply { setImageResource(R.drawable.knight_outline); startAnimation(glow(.15f)) }, LinearLayout.LayoutParams(-1, dp(250)).apply { topMargin = dp(28) })
        waitingText = text("", 15f, GothicArt.MUTED).apply { gravity = Gravity.CENTER; minLines = 3 }
        column.addView(waitingText, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })
        column.addView(button("Cancel") { leave() }, LinearLayout.LayoutParams(dp(180), -2).apply { topMargin = dp(24) })
        root.removeAllViews()
        root.addView(column, FrameLayout.LayoutParams(-1, -1))
        sounds.music(MatchMusicDirector.Phase.MENU)
    }

    private fun showWaiting() {
        val view = waitingText ?: return
        val open = session ?: return
        view.text = when {
            open.full -> "This room is already taken."
            open.match?.peer != null -> "Rival found."
            !direct && link?.connected == false && link?.trouble?.isNotEmpty() == true -> "No connection to the match server. Trying again. Check your internet."
            open.searching -> if (direct) "Looking for a person to play with.\nIf nobody is there, the computer plays." else "Looking for a rival"
            open.code.isNotEmpty() && open.match != null -> "Room code\n${open.code}\n\nGive it to your friend. The match starts when both are here."
            else -> "Connecting"
        }
    }

    private fun closeSession() { main.removeCallbacks(pulse); main.removeCallbacks(stepIn); lastChance = false; session?.close(); session = null; link = null }

    private fun heard(event: OnlineMatch.Event) {
        if (event.kind == OnlineMatch.Kind.STARTED) started() else match?.remote(event)
    }

    private fun started() {
        val open = session ?: return
        main.removeCallbacks(stepIn)
        val game = open.match ?: return
        val rival = game.peer ?: return
        val mine = seat(me)
        val other = Seat(Seat.Kind.REMOTE, "REMOTE", rival.name, rival.rating, 0xff8c1a1a.toInt(), avatar = rival.avatar)
        if (game.iAmWhite) play(mine, other, open) else play(other, mine, open)
    }
}
