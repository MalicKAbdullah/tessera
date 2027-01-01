package com.malickabdullah.tessera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF

class Line(val text: String, val box: RectF)

/** A canvas that notes every string drawn on it and where it landed. */
class Recorder : Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)) {
    val lines = mutableListOf<Line>()

    override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
        val ink = Rect().also { paint.getTextBounds(text, 0, text.length, it) }
        val width = paint.measureText(text)
        val left = when (paint.textAlign) {
            Paint.Align.CENTER -> x - width / 2f
            Paint.Align.RIGHT -> x - width
            else -> x
        }
        // A design may scale the canvas to its own units; the tile is in dp.
        val box = RectF(left, y + ink.top, left + width, y + ink.bottom)
        @Suppress("DEPRECATION")
        matrix.mapRect(box)
        lines += Line(text, box)
    }
}
