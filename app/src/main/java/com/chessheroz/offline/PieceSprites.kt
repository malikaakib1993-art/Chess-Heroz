package com.chessheroz.offline

import android.content.res.Resources
import android.graphics.*

/** Wooden board and pieces that were rendered in 3D. Bitmaps are scaled once per board size. */
internal class PieceSprites(private val resources: Resources) {
    private val ids = mapOf('P' to R.drawable.piece_w_p, 'N' to R.drawable.piece_w_n, 'B' to R.drawable.piece_w_b, 'R' to R.drawable.piece_w_r, 'Q' to R.drawable.piece_w_q, 'K' to R.drawable.piece_w_k,
        'p' to R.drawable.piece_b_p, 'n' to R.drawable.piece_b_n, 'b' to R.drawable.piece_b_b, 'r' to R.drawable.piece_b_r, 'q' to R.drawable.piece_b_q, 'k' to R.drawable.piece_b_k)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val scaled = HashMap<Char, Bitmap>()
    private var size = 0
    private var wood: Bitmap? = null

    private fun prepare(square: Float) {
        val wanted = square.toInt().coerceAtLeast(8)
        if (wanted == size) return
        size = wanted
        scaled.clear()
        // Halving while decoding keeps the edges smooth on small boards.
        val options = BitmapFactory.Options().apply { inSampleSize = if (wanted <= 224) 2 else 1 }
        for ((piece, id) in ids) BitmapFactory.decodeResource(resources, id, options)?.let { scaled[piece] = Bitmap.createScaledBitmap(it, wanted * 320 / 448, wanted, true) }
        wood = Bitmap.createBitmap(wanted * 8, wanted * 8, Bitmap.Config.ARGB_8888).also { target ->
            val c = Canvas(target)
            val fill = Paint()
            for (i in 0..63) {
                fill.color = if ((i / 8 + i % 8) % 2 == 0) 0xff963a16.toInt() else 0xff4a140c.toInt()
                c.drawRect(i % 8 * wanted.toFloat(), i / 8 * wanted.toFloat(), (i % 8 + 1) * wanted.toFloat(), (i / 8 + 1) * wanted.toFloat(), fill)
            }
            BitmapFactory.decodeResource(resources, R.drawable.wood_grain)?.let { c.drawBitmap(it, null, Rect(0, 0, wanted * 8, wanted * 8), paint) }
        }
    }

    fun board(c: Canvas, area: RectF) {
        prepare(area.width() / 8f)
        wood?.let { paint.alpha = 255; c.drawBitmap(it, null, area, paint) }
    }

    /** Draws a piece whose foot stands on the square with the centre [x], [y]. */
    fun piece(c: Canvas, piece: Char, x: Float, y: Float, square: Float, scale: Float = 1f, alpha: Float = 1f) {
        prepare(square)
        val image = scaled[piece] ?: return
        paint.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
        val h = square * scale; val w = h * 320f / 448f
        c.drawBitmap(image, null, RectF(x - w / 2f, y + square * .49f - h, x + w / 2f, y + square * .49f), paint)
        paint.alpha = 255
    }
}
