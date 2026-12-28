package com.chessheroz.offline

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Resources
import android.graphics.*
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.UUID

/** What a player shows of himself: an ID that never changes, one of the painted avatars and, on his own phone, a photo. */
internal object PlayerCard {
    const val AVATAR = "me_avatar"
    const val PHOTO = "me_photo"
    const val SEED = "me_seed"
    const val AVATARS = 12
    /** Longest stored photo, in characters. */
    const val LONGEST = 24_000
    private const val LETTERS = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    val names = listOf("Knight", "Archer", "Wizard", "Warrior queen", "Assassin", "Smith", "Scholar", "King", "Raven", "Horse", "Wolf", "Owl")

    /** The ID shown to people, made from the account's number; the number itself cannot be found from it. */
    fun id(seed: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest("player $seed".toByteArray())
        val code = (0 until 8).map { LETTERS[bytes[it].toInt() and 31] }.joinToString("")
        return "OG-${code.take(4)}-${code.drop(4)}"
    }

    /** Guests get an ID of this phone; with an account it is the same on every phone. */
    fun id(context: Context, p: SharedPreferences): String = id(Account.session(context)?.uid ?: p.getString(SEED, null) ?: UUID.randomUUID().toString().also { p.edit().putString(SEED, it).apply() })

    fun avatar(number: Int) = if (number in 1..AVATARS) number else 0
    fun avatar(p: SharedPreferences) = avatar(p.getInt(AVATAR, 0))
    fun photo(text: String?) = text.orEmpty().takeIf { it.length <= LONGEST && it.all { c -> c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '+' || c == '/' || c == '=' } }.orEmpty()
    fun photo(p: SharedPreferences) = photo(p.getString(PHOTO, ""))
}

/** Draws avatars and photos as round pictures. */
internal class Avatars(private val resources: Resources) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()
    private val ready = HashMap<Int, Bitmap>()
    private var photoText = ""
    private var photo: Bitmap? = null

    private fun round(image: Bitmap, from: Rect): Bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).also {
        val c = Canvas(it)
        c.drawCircle(128f, 128f, 127f, p.apply { shader = null; style = Paint.Style.FILL; color = Color.WHITE })
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN); c.drawBitmap(image, from, Rect(0, 0, 256, 256), p); p.xfermode = null
    }

    /** The photo if there is one, else the avatar, or null if the player has chosen neither. */
    fun picture(photoOf: String, avatar: Int): Bitmap? {
        if (photoOf.isNotEmpty()) {
            if (photoOf != photoText) {
                photoText = photoOf
                photo = try { val raw = Base64.decode(photoOf, Base64.DEFAULT); BitmapFactory.decodeByteArray(raw, 0, raw.size)?.takeIf { it.width <= 512 && it.height <= 512 }?.let { round(it, Rect(0, 0, it.width, it.height)) } } catch (_: IllegalArgumentException) { null }
            }
            photo?.let { return it }
        }
        if (PlayerCard.avatar(avatar) == 0) return null
        return ready[avatar] ?: BitmapFactory.decodeResource(resources, R.drawable.avatars, BitmapFactory.Options().apply { inScaled = false })?.let { sheet ->
            // The sheet is cut once, so that it is never read while a match is drawn.
            val cell = sheet.width / 4
            for (i in 0 until PlayerCard.AVATARS) ready[i + 1] = round(sheet, Rect(i % 4 * cell, i / 4 * cell, i % 4 * cell + cell, i / 4 * cell + cell))
            sheet.recycle()
            ready[avatar]
        }
    }

    fun draw(c: Canvas, picture: Bitmap, x: Float, y: Float, r: Float) {
        box.set(x - r, y - r, x + r, y + r); p.shader = null; p.style = Paint.Style.FILL; p.color = Color.WHITE
        c.drawBitmap(picture, null, box, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = r * .10f; p.color = 0xffe8b53c.toInt()
        c.drawCircle(x, y, r, p)
        p.style = Paint.Style.FILL
    }

    companion object {
        /** A square photo as text, small enough for the account. Place and time of the picture are not kept. */
        fun pack(square: Bitmap): String {
            val small = Bitmap.createScaledBitmap(square, 224, 224, true)
            for (quality in intArrayOf(82, 65, 45, 25)) {
                val out = ByteArrayOutputStream(); small.compress(Bitmap.CompressFormat.JPEG, quality, out)
                val text = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                if (text.length <= PlayerCard.LONGEST) return text
            }
            return ""
        }
    }
}
