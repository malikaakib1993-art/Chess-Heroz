package com.chessheroz.offline

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View

/** Moves and zooms a photo behind a round window. */
@SuppressLint("ViewConstructor")
internal class CropView(context: Context, private val photo: Bitmap) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val at = RectF()
    private val shade = Path()
    private var zoom = 1f
    /** Point of the photo in the middle of the window, in pixels of the photo. */
    private var cx = photo.width / 2f
    private var cy = photo.height / 2f
    private var lastX = 0f
    private var lastY = 0f
    private var finger = -1
    private val pinch = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean { zoom = (zoom * d.scaleFactor).coerceIn(1f, 6f); settle(); return true }
    })

    init { contentDescription = "Photo. Drag to move, pinch to zoom." }

    private val shortest get() = minOf(photo.width, photo.height).toFloat()
    /** Side of the visible square, in pixels of the photo. */
    private val side get() = shortest / zoom

    private fun settle() { cx = cx.coerceIn(side / 2f, photo.width - side / 2f); cy = cy.coerceIn(side / 2f, photo.height - side / 2f); invalidate() }

    override fun onMeasure(width: Int, height: Int) {
        val w = MeasureSpec.getSize(width); val most = resources.displayMetrics.heightPixels / 2
        minOf(w, most).let { setMeasuredDimension(w, it) }
    }

    override fun onDraw(c: Canvas) {
        val size = minOf(width, height).toFloat(); val k = size / side
        val left = width / 2f - cx * k; val top = height / 2f - cy * k
        at.set(left, top, left + photo.width * k, top + photo.height * k)
        c.drawBitmap(photo, null, at, p)
        shade.rewind(); shade.fillType = Path.FillType.EVEN_ODD
        shade.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW); shade.addCircle(width / 2f, height / 2f, size / 2f, Path.Direction.CW)
        p.style = Paint.Style.FILL; p.color = 0xc0080405.toInt(); c.drawPath(shade, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = size * .012f; p.color = 0xffe8b53c.toInt(); c.drawCircle(width / 2f, height / 2f, size * .494f, p)
        p.color = Color.WHITE
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        pinch.onTouchEvent(e)
        // Another finger takes over without a jump.
        val index = e.findPointerIndex(finger)
        if (e.actionMasked == MotionEvent.ACTION_MOVE && index >= 0) {
            if (!pinch.isInProgress) { val k = minOf(width, height) / side; cx -= (e.getX(index) - lastX) / k; cy -= (e.getY(index) - lastY) / k; settle() }
        } else {
            val leaving = if (e.actionMasked == MotionEvent.ACTION_POINTER_UP) e.actionIndex else -1
            finger = e.getPointerId((0 until e.pointerCount).first { it != leaving })
        }
        e.findPointerIndex(finger).let { if (it >= 0) { lastX = e.getX(it); lastY = e.getY(it) } }
        return true
    }

    fun square(): Bitmap {
        val s = side.toInt().coerceAtLeast(1)
        return Bitmap.createBitmap(photo, (cx - s / 2f).toInt().coerceIn(0, photo.width - s), (cy - s / 2f).toInt().coerceIn(0, photo.height - s), s, s)
    }
}
