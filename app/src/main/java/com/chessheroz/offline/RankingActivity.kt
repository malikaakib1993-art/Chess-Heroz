package com.chessheroz.offline

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** The ranking of this week and of the last one. Everybody may look; players who are signed in take part. */
class RankingActivity : Activity() {
    private lateinit var column: LinearLayout
    private lateinit var list: LinearLayout
    private var last = false
    private var asked = 0
    private var shown = arrayOfNulls<Ranking.Board>(2)
    private val settings by lazy { getSharedPreferences("chess_heroz_preferences", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = GothicArt.INK
        window.navigationBarColor = GothicArt.INK
        val root = FrameLayout(this).apply { setBackgroundColor(GothicArt.INK) }
        root.addView(ImageView(this).apply { setImageResource(R.drawable.bg_title); scaleType = ImageView.ScaleType.CENTER_CROP; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, FrameLayout.LayoutParams(-1, -1))
        root.addView(View(this).apply { setBackgroundColor(0xd0080405.toInt()) }, FrameLayout.LayoutParams(-1, -1))
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(14), dp(18), dp(24)) }
        val scroll = ScrollView(this).apply { addView(column); isFillViewport = true }
        root.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        root.setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).let { scroll.setPadding(it.left, it.top, it.right, it.bottom) }
            else @Suppress("DEPRECATION") scroll.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
            insets
        }
        setContentView(root)
    }

    /** Also after signing in. */
    override fun onResume() { super.onResume(); shown = arrayOfNulls(2); build(); load() }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun plate(fill: Int, edge: Int) = GradientDrawable().apply { setColor(fill); cornerRadius = dp(8).toFloat(); setStroke(dp(1), edge) }

    private fun text(value: String, size: Float, color: Int = GothicArt.IVORY, serif: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (serif) typeface = Typeface.create("serif", Typeface.BOLD)
    }

    private fun button(value: String, strong: Boolean = false, action: () -> Unit) = Button(this).apply {
        text = value; textSize = 15f; isAllCaps = false; stateListAnimator = null; minHeight = dp(48)
        setTextColor(if (strong) GothicArt.IVORY else GothicArt.GLOW)
        background = plate(if (strong) 0xff7a0f12.toInt() else 0xff1c1010.toInt(), 0xff9a6a2c.toInt())
        setOnClickListener { action() }
    }

    private fun LinearLayout.put(view: View, gap: Int = 10) { addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(gap) }) }
    private fun say(value: String) = Toast.makeText(this, value, Toast.LENGTH_LONG).show()

    private fun build() {
        column.removeAllViews()
        column.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(button("Back") { finish() }, LinearLayout.LayoutParams(dp(76), -2))
            addView(text("Weekly ranking", 23f, GothicArt.GLOW, true).apply { setPadding(dp(14), 0, 0, 0) })
        })
        column.put(LinearLayout(this).apply {
            addView(button("This week", !last) { turn(false) }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(button("Last week", last) { turn(true) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(10) })
        }, 16)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.put(list, 6)
        if (Account.session(this) == null) column.put(button("Sign in to take part", true) { startActivity(Intent(this, LoginActivity::class.java)) }, 18)
        else column.put(button("Name in the ranking: ${Ranking.name(settings.getString("arena_name", ""))}") { rename() }, 18)
        column.put(text("Points for a win: 5 against a person, 3 against the computer on Hard, 2 on Normal, 1 on Easy. A draw gives 2, 1, 1 and 0. Only matches you play yourself count, from ${Ranking.SHORTEST / 2} moves on or with mate.\n\nPrizes when the week is over: 500, 300 and 200 crowns for the first three, 100 for places 4 to 10. Open Last week to collect them.", 14f, GothicArt.MUTED), 18)
    }

    private fun turn(other: Boolean) { if (last != other) { last = other; build(); val board = shown[if (last) 1 else 0]; if (board == null) load() else fill(board) } }

    private fun load() {
        val mine = ++asked; val wanted = last
        list.removeAllViews()
        list.addView(ProgressBar(this), LinearLayout.LayoutParams(dp(44), dp(44)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(40); bottomMargin = dp(40) })
        Account.board(this, wanted) { board, prize, problem ->
            if (isFinishing || isDestroyed) return@board
            // A prize is paid only once, so it is told even if the player has turned the page.
            if (prize > 0) AlertDialog.Builder(this).setTitle("Place ${board?.place} last week").setMessage("You win $prize crowns.").setPositiveButton("Thank you", null).show()
            if (board != null && problem == null) shown[if (wanted) 1 else 0] = board
            if (mine != asked || wanted != last) return@board
            if (board != null && problem == null) fill(board) else {
                list.removeAllViews()
                list.put(text(problem ?: "The ranking could not be loaded.", 16f, 0xffffc08a.toInt()).apply { gravity = Gravity.CENTER }, 30)
                list.put(button("Try again") { load() }, 14)
            }
        }
    }

    private fun fill(board: Ranking.Board) {
        list.removeAllViews()
        list.put(text(if (last) "Final result" else "Ends in ${Ranking.remaining(board.week, board.time)}", 14f, GothicArt.MUTED), 4)
        val places = Ranking.places(board.rows)
        if (board.rows.isEmpty()) list.put(text(if (last) "Nobody played last week." else "Nobody has points yet. Be the first.", 17f, serif = true).apply { gravity = Gravity.CENTER }, 34)
        board.rows.forEachIndexed { index, row -> list.put(line(places[index], row, row.uid == board.mine?.uid), 6) }
        val own = board.mine
        if (own != null && board.rows.none { it.uid == own.uid }) { list.put(text("You", 14f, GothicArt.MUTED), 12); list.put(line(board.place, own, true), 4) }
    }

    private fun line(place: Int, row: Ranking.Row, own: Boolean) = LinearLayout(this).apply {
        val metal = when (place) { 1 -> 0xffffc845.toInt(); 2 -> 0xffc9d2dc.toInt(); 3 -> 0xffd08a4e.toInt(); else -> GothicArt.IVORY }
        gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(56); setPadding(dp(10), dp(6), dp(14), dp(6))
        background = plate(if (own) 0xff3a0d10.toInt() else 0xf0140b0b.toInt(), if (place <= 3) metal else if (own) 0xff9a6a2c.toInt() else 0xff3a2a1a.toInt())
        addView(text(if (place > 1_000) "1000+" else "$place", if (place > 999) 13f else 20f, metal, true).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(46), -2))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(row.name, 17f, serif = true)); addView(text("${row.results.wins} won, ${row.results.draws} drawn, ${row.results.losses} lost", 13f, GothicArt.MUTED))
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(8) })
        addView(text("${row.results.points}", 21f, metal, true))
        contentDescription = "Place $place, ${row.name}, ${row.results.points} points"
        if (!own) setOnClickListener { about(row) }
    }

    private fun about(row: Ranking.Row) {
        val box = AlertDialog.Builder(this).setTitle(row.name).setMessage("${row.results.points} points from ${row.results.games} matches.").setNegativeButton("Close", null)
        if (Account.session(this) != null) box.setPositiveButton("Report name") { _, _ -> Account.report(this, row) { say(it ?: "Thank you. We will look at this name.") } }
        box.show()
    }

    private fun rename() {
        val field = EditText(this).apply { setText(settings.getString("arena_name", "")); hint = "Your name"; setSingleLine(); filters = arrayOf(InputFilter.LengthFilter(14)) }
        val frame = FrameLayout(this).apply { setPadding(dp(22), dp(6), dp(22), 0); addView(field) }
        AlertDialog.Builder(this).setTitle("Your name").setMessage("Everybody can see it, so please do not use your real name. Letters A to Z, numbers, spaces and hyphens.").setView(frame).setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                settings.edit().putString("arena_name", Ranking.name(field.text.toString())).apply()
                build(); load()
                Account.rename(this) { problem -> if (isFinishing || isDestroyed) return@rename; if (problem != null) say(problem) else { shown = arrayOfNulls(2); load() } }
            }.show()
    }
}
