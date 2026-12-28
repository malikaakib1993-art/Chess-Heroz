package com.chessheroz.offline

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.InputFilter
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Name, ID, photo and avatar of the player. The photo stays private: other players see the avatar. */
class ProfileActivity : Activity() {
    private companion object { const val PICK = 11; const val TAG = "Profile" }

    private val settings by lazy { getSharedPreferences("chess_heroz_preferences", MODE_PRIVATE) }
    private val avatars by lazy { Avatars(resources) }
    private lateinit var column: LinearLayout
    private var name: EditText? = null
    private var before = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = GothicArt.INK
        window.navigationBarColor = GothicArt.INK
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(14), dp(18), dp(28)); isFocusableInTouchMode = true }
        val scroll = ScrollView(this).apply { addView(column); setBackgroundColor(GothicArt.INK) }
        scroll.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()).let { view.setPadding(it.left, it.top, it.right, it.bottom) }
            else @Suppress("DEPRECATION") view.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
            insets
        }
        setContentView(scroll)
        before = shownToOthers()
    }

    override fun onResume() { super.onResume(); build() }

    override fun onPause() {
        super.onPause()
        keepName()
        // Name and avatar are in the ranking too.
        if (shownToOthers() != before) { before = shownToOthers(); Account.rename(this) {} } else Account.sync(this)
    }

    private fun shownToOthers() = "${settings.getString("arena_name", "")}|${PlayerCard.avatar(settings)}"

    private fun keepName() {
        val typed = name?.text?.toString() ?: return
        val clean = if (typed.isBlank()) "" else Ranking.name(typed)
        if (clean.isNotEmpty() && clean != settings.getString("arena_name", "")) settings.edit().putString("arena_name", clean).apply()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun plate(fill: Int, edge: Int, thick: Int = 1) = GradientDrawable().apply { setColor(fill); cornerRadius = dp(8).toFloat(); setStroke(dp(thick), edge) }
    private fun text(value: String, size: Float, color: Int = GothicArt.IVORY, serif: Boolean = false) = TextView(this).apply { text = value; textSize = size; setTextColor(color); if (serif) typeface = Typeface.create("serif", Typeface.BOLD) }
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
        val photo = PlayerCard.photo(settings); val avatar = PlayerCard.avatar(settings)
        column.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(button("Back") { finish() }, LinearLayout.LayoutParams(dp(76), -2))
            addView(text("Your profile", 23f, GothicArt.GLOW, true).apply { setPadding(dp(14), 0, 0, 0) })
        })
        column.addView(ImageView(this).apply {
            avatars.picture(photo, avatar)?.let { setImageBitmap(it) } ?: setImageResource(R.drawable.knight_outline)
            contentDescription = if (photo.isNotEmpty()) "Your photo" else if (avatar > 0) PlayerCard.names[avatar - 1] else "No picture yet"
        }, LinearLayout.LayoutParams(dp(132), dp(132)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(18) })

        val id = PlayerCard.id(this, settings)
        column.put(LinearLayout(this).apply {
            gravity = Gravity.CENTER
            addView(text("Player ID  $id", 16f, GothicArt.IVORY))
            addView(button("Copy") { (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Player ID", id)); say("Player ID copied.") }, LinearLayout.LayoutParams(dp(76), -2).apply { leftMargin = dp(12) })
        }, 12)
        val record = Record.load(settings.getString("arena_YOU", "").orEmpty())
        column.put(text("Rating ${record.rating}   ${record.wins} won, ${record.draws} drawn, ${record.losses} lost", 14f, GothicArt.MUTED).apply { gravity = Gravity.CENTER }, 8)

        column.put(text("Name", 17f, GothicArt.GLOW, true), 20)
        name = EditText(this).apply {
            setText(settings.getString("arena_name", "")); hint = "Your name"; textSize = 17f; setSingleLine()
            setTextColor(GothicArt.IVORY); setHintTextColor(0xff8a7560.toInt()); background = plate(0xff140b0b.toInt(), 0xff5a4326.toInt()); setPadding(dp(12), dp(10), dp(12), dp(10))
            filters = arrayOf(InputFilter.LengthFilter(14)); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        }
        column.put(name!!, 6)
        column.put(text("Up to 14 letters A to Z, numbers, spaces and hyphens. Everybody can see it, so please do not use your real name.", 13f, GothicArt.MUTED), 6)

        column.put(text("Photo", 17f, GothicArt.GLOW, true), 22)
        column.put(text("Only you see your photo. Other players see your name and your avatar.", 14f, GothicArt.MUTED), 4)
        column.put(LinearLayout(this).apply {
            addView(button(if (photo.isEmpty()) "Choose a photo" else "Change photo", true) { pick() }, LinearLayout.LayoutParams(0, -2, 1f))
            if (photo.isNotEmpty()) addView(button("Remove photo") { keepName(); settings.edit().remove(PlayerCard.PHOTO).apply(); build() }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(10) })
        })

        column.put(text("Avatar", 17f, GothicArt.GLOW, true), 22)
        for (row in 0 until 3) column.put(LinearLayout(this).apply {
            for (i in row * 4 + 1..row * 4 + 4) addView(ImageView(context).apply {
                setImageBitmap(avatars.picture("", i)); setPadding(dp(5), dp(5), dp(5), dp(5)); adjustViewBounds = true
                background = plate(if (i == avatar) 0xff7a0f12.toInt() else 0xff140b0b.toInt(), if (i == avatar) 0xffe8b53c.toInt() else 0xff3a2a1a.toInt(), if (i == avatar) 2 else 1)
                contentDescription = PlayerCard.names[i - 1] + if (i == avatar) ", chosen" else ""
                setOnClickListener { keepName(); settings.edit().putInt(PlayerCard.AVATAR, i).apply(); Log.i(TAG, "avatar $i"); val y = (column.parent as ScrollView).scrollY; build(); (column.parent as ScrollView).post { (column.parent as ScrollView).scrollTo(0, y) } }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i % 4 != 1) leftMargin = dp(8) })
        }, 8)

        val session = Account.session(this)
        if (Account.config(this) != null) column.put(button(if (session == null) "Sign in to keep your profile" else "Account: ${session.provider}") { startActivity(Intent(this, LoginActivity::class.java)) }, 24)
    }

    // ---------------------------------------------------------------- photo

    /** The system's own picker: the game sees only the picture that is chosen and needs no permission. */
    private fun pick() {
        keepName()
        val ways = listOfNotNull(if (Build.VERSION.SDK_INT >= 33) Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*") else null, Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"))
        for (way in ways) try { startActivityForResult(way, PICK); return } catch (_: ActivityNotFoundException) { }
        say("No app can choose photos.")
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val file = data?.data
        if (requestCode != PICK || resultCode != RESULT_OK || file == null) return
        Thread {
            val photo = try { read(file) } catch (e: Exception) { Log.w(TAG, "$e"); null } catch (_: OutOfMemoryError) { null }
            runOnUiThread { if (!isFinishing && !isDestroyed) { if (photo == null) say("This picture could not be opened.") else crop(photo) } }
        }.start()
    }

    /** Opens the picture upright and no larger than needed. */
    private fun read(file: Uri): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(file)?.use { BitmapFactory.decodeStream(it, null, size) }
        if (size.outWidth < 32 || size.outHeight < 32) return null
        var part = 1
        while (maxOf(size.outWidth, size.outHeight) / part > 1_600) part *= 2
        val image = contentResolver.openInputStream(file)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = part }) } ?: return null
        val turn = Matrix()
        if (Build.VERSION.SDK_INT >= 24) try {
            when (contentResolver.openInputStream(file)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }) {
                2 -> turn.setScale(-1f, 1f); 3 -> turn.setRotate(180f); 4 -> turn.setScale(1f, -1f)
                5 -> { turn.setRotate(90f); turn.postScale(-1f, 1f) }; 6 -> turn.setRotate(90f)
                7 -> { turn.setRotate(-90f); turn.postScale(-1f, 1f) }; 8 -> turn.setRotate(-90f)
            }
        } catch (_: java.io.IOException) { }
        return if (turn.isIdentity) image else Bitmap.createBitmap(image, 0, 0, image.width, image.height, turn, true)
    }

    private fun crop(photo: Bitmap) {
        val view = CropView(this, photo)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(GothicArt.INK); setPadding(dp(14), dp(14), dp(14), dp(6)); addView(text("Drag to move, pinch to zoom", 16f)); put(view) }
        Log.i(TAG, "crop ${photo.width} ${photo.height}")
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setView(box).setNegativeButton("Cancel", null).setPositiveButton("Use photo") { _, _ ->
            val packed = Avatars.pack(view.square())
            if (packed.isEmpty()) say("This picture could not be stored.") else { settings.edit().putString(PlayerCard.PHOTO, packed).apply(); Log.i(TAG, "photo ${packed.length}"); build(); Account.sync(this) }
        }.create().apply { window?.setBackgroundDrawable(plate(GothicArt.INK, 0xff9a6a2c.toInt())) }.show()
    }
}
