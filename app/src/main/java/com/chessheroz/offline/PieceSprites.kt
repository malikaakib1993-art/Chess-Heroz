package com.chessheroz.offline

import android.content.res.Resources
import android.graphics.*

/** Wooden board and pieces that were rendered in 3D. */
internal class PieceSprites(private val resources: Resources) {
    private val ids = mapOf('P' to R.drawable.piece_w_p, 'N' to R.drawable.piece_w_n, 'B' to R.drawable.piece_w_b, 'R' to R.drawable.piece_w_r, 'Q' to R.drawable.piece_w_q, 'K' to R.drawable.piece_w_k,
        'p' to R.drawable.piece_b_p, 'n' to R.drawable.piece_b_n, 'b' to R.drawable.piece_b_b, 'r' to R.drawable.piece_b_r, 'q' to R.drawable.piece_b_q, 'k' to R.drawable.piece_b_k)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    /** Decoded pieces by reduction (1, 2, 4 or 8), so that every size on the screen starts from a picture close to it. */
    private val images = HashMap<Int, Bitmap?>()
    private var woodSize = 0
    private var wood: Bitmap? = null

    private fun image(piece: Char, height: Float): Bitmap? {
        val id = ids[piece] ?: return null
        var reduction = 1
        while (reduction < 8 && FULL_HEIGHT / (reduction * 2) >= height) reduction *= 2
        return images.getOrPut(piece.code * 16 + reduction) {
            BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inSampleSize = reduction })
        }
    }

    private fun carve(square: Int) {
        if (square == woodSize) return
        woodSize = square
        wood = Bitmap.createBitmap(square * 8, square * 8, Bitmap.Config.ARGB_8888).also { target ->
            val c = Canvas(target)
            val fill = Paint()
            for (i in 0..63) {
                fill.color = if ((i / 8 + i % 8) % 2 == 0) WOOD.first else WOOD.second
                c.drawRect(i % 8 * square.toFloat(), i / 8 * square.toFloat(), (i % 8 + 1) * square.toFloat(), (i / 8 + 1) * square.toFloat(), fill)
            }
            BitmapFactory.decodeResource(resources, R.drawable.wood_grain)?.let { c.drawBitmap(it, null, Rect(0, 0, square * 8, square * 8), paint) }
        }
    }

    fun board(c: Canvas, area: RectF) {
        carve((area.width() / 8f).toInt().coerceAtLeast(8))
        wood?.let { paint.alpha = 255; c.drawBitmap(it, null, area, paint) }
    }

    /** Draws a piece whose foot stands on the square with the centre [x], [y]. */
    fun piece(c: Canvas, piece: Char, x: Float, y: Float, square: Float, scale: Float = 1f, alpha: Float = 1f) {
        val h = square * scale; val w = h * 320f / 448f
        val image = image(piece, h) ?: return
        paint.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
        c.drawBitmap(image, null, RectF(x - w / 2f, y + square * .49f - h, x + w / 2f, y + square * .49f), paint)
        paint.alpha = 255
    }

    companion object {
        private const val FULL_HEIGHT = 448
        /** Light and dark squares of the wooden board. */
        val WOOD = 0xff963a16.toInt() to 0xff4a140c.toInt()
    }
}
