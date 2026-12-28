package com.chessheroz.offline

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/** Sign in with Google or Facebook, or play as a guest; afterwards the place to save, sign out and delete the account. */
class LoginActivity : Activity() {
    private lateinit var column: LinearLayout
    private var signIn: SignIn? = null
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = GothicArt.INK
        window.navigationBarColor = GothicArt.INK
        val root = FrameLayout(this).apply { setBackgroundColor(GothicArt.INK) }
        root.addView(ImageView(this).apply { setImageResource(R.drawable.bg_title); scaleType = ImageView.ScaleType.CENTER_CROP; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, FrameLayout.LayoutParams(-1, -1))
        root.addView(View(this).apply { background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x30080405, 0xb0080405.toInt(), 0xf4080405.toInt())) }, FrameLayout.LayoutParams(-1, -1))
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; setPadding(dp(28), dp(24), dp(28), dp(28)) }
        root.addView(column, FrameLayout.LayoutParams(-1, -1))
        root.setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).let { column.setPadding(dp(28) + it.left, dp(24) + it.top, dp(28) + it.right, dp(28) + it.bottom) }
            else @Suppress("DEPRECATION") column.setPadding(dp(28), dp(24) + insets.systemWindowInsetTop, dp(28), dp(28) + insets.systemWindowInsetBottom)
            insets
        }
        setContentView(root)
        signIn = Account.config(this)?.let { SignIn(this, it) }
        show()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun text(value: String, size: Float, color: Int, serif: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        if (serif) typeface = Typeface.create("serif", Typeface.BOLD)
    }

    private fun button(value: String, fill: Int, ink: Int, action: () -> Unit) = Button(this).apply {
        text = value; textSize = 16f; isAllCaps = false; stateListAnimator = null; setTextColor(ink); minHeight = dp(52)
        background = GradientDrawable().apply { setColor(fill); cornerRadius = dp(8).toFloat(); setStroke(dp(1), 0xff9a6a2c.toInt()) }
        setOnClickListener { if (!busy) action() }
    }

    private fun put(view: View, gap: Int) { column.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(gap) }) }

    private fun show(note: String = "") {
        busy = false
        column.removeAllViews()
        val session = Account.session(this)
        put(text("OBSIDIAN GAMBIT", 31f, GothicArt.GLOW, true), 0)
        if (session == null) {
            put(text("Sign in to keep your rating, crowns and openings, also on a new phone.", 15f, GothicArt.IVORY), 10)
            val config = Account.config(this)
            if (config != null) {
                if (SignIn.available(this, config, Provider.GOOGLE)) put(button("Continue with Google", 0xffffffff.toInt(), 0xff1f1f1f.toInt()) { enter(Provider.GOOGLE) }, 24)
                if (SignIn.available(this, config, Provider.FACEBOOK)) put(button("Continue with Facebook", 0xff1877f2.toInt(), 0xffffffff.toInt()) { enter(Provider.FACEBOOK) }, 12)
            }
            put(button("Play as guest", 0xff1c1010.toInt(), GothicArt.GLOW) { Account.playAsGuest(this); finish() }, 12)
        } else {
            put(text(listOf(session.name, "Signed in with ${session.provider}").filter { it.isNotEmpty() }.joinToString("\n"), 16f, GothicArt.IVORY), 10)
            put(button("Save now", 0xff7a0f12.toInt(), GothicArt.IVORY) { wait("Saving"); Account.sync(this) { show(it ?: "Your progress is saved.") } }, 24)
            put(button("Sign out", 0xff1c1010.toInt(), GothicArt.GLOW) { leave(false) }, 12)
            put(button("Delete account", 0xff1c1010.toInt(), 0xffff8a78.toInt()) { delete() }, 12)
            put(button("Back", 0xff1c1010.toInt(), GothicArt.IVORY) { finish() }, 12)
        }
        put(text(note, 14f, 0xffffc08a.toInt()).apply { minLines = 2 }, 12)
        put(text("Privacy", 14f, GothicArt.MUTED).apply {
            minHeight = dp(44)
            setOnClickListener { AlertDialog.Builder(context).setTitle("Privacy").setMessage(assets.open("privacy.txt").bufferedReader().use { it.readText() }).setPositiveButton("Close", null).show() }
        }, 0)
    }

    private fun wait(what: String) {
        busy = true
        column.removeAllViews()
        column.addView(ProgressBar(this), LinearLayout.LayoutParams(dp(48), dp(48)))
        put(text(what, 16f, GothicArt.IVORY), 16)
        put(View(this).apply { minimumHeight = dp(80) }, 0)
    }

    private fun enter(provider: Provider) {
        val window = signIn ?: return
        wait("Signing in")
        window.start(provider) { proof, problem ->
            if (isFinishing || isDestroyed) return@start
            if (proof == null) show(problem.orEmpty()) else Account.signIn(this, provider, proof) { wrong -> if (wrong == null) restart() else show(wrong) }
        }
    }

    private fun leave(anyway: Boolean) {
        wait("Saving and signing out")
        Account.signOut(this, anyway) { problem ->
            if (problem == null) { signIn?.forget(); restart(); return@signOut }
            show()
            if (!isFinishing) AlertDialog.Builder(this).setTitle("Your progress could not be saved").setMessage("$problem\n\nIf you sign out now, what you played since the last saving is lost.")
                .setPositiveButton("Sign out anyway") { _, _ -> leave(true) }.setNegativeButton("Stay signed in", null).show()
        }
    }

    private fun delete() {
        AlertDialog.Builder(this).setTitle("Delete your account?").setMessage("Your rating, crowns, openings and boards are deleted for good, on this phone and on the server. Your engines stay on this phone.")
            .setNegativeButton("Keep", null).setPositiveButton("Delete for good") { _, _ ->
                wait("Deleting")
                Account.delete(this) { problem -> if (problem == null) { signIn?.forget(); restart() } else show(problem) }
            }.show()
    }

    /** Another player means other progress, so the game starts afresh. */
    private fun restart() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (!busy) { if (Account.session(this) == null) Account.playAsGuest(this); finish() } }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) { signIn?.answered(requestCode, resultCode, data) }
}
