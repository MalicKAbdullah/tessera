package com.malickabdullah.tessera.designs.light

import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.designs.DotText
import com.malickabdullah.tessera.designs.TextFit

/**
 * Draws a picture in the artwork's own coordinates, centred on the origin and
 * [height] × [width] units, scaled to fit [room]. Text does not belong in
 * here: it is laid out in tile units. Nothing is drawn where the picture
 * would be too small to read.
 */
inline fun LightKit.art(room: RectF, height: Float, width: Float, draw: () -> Unit) {
    val scale = scaleIn(room, height, width)
    if (scale < 0.25f) return
    c.save()
    c.translate(room.centerX(), room.centerY())
    c.scale(scale, scale)
    draw()
    c.restore()
}

/**
 * [name] cut to what fits [maxWidth] at a little under [size]: a long title or
 * device name ends in an ellipsis while still readable instead of being set tiny.
 */
fun LightKit.clipped(name: String, size: Float, maxWidth: Float, role: TextRole = TextRole.HERO): String {
    val paint = paint(type(size) * NAME_SHRINK, role = role)
    return TextFit.ellipsize(name, maxWidth) { DotText.measure(it, paint, s.style.font) }
}

/**
 * The first of [states], longest first, that fits beside [lead] on a label or
 * foot line at full size, or null on a tile too narrow for any of them.
 */
fun LightKit.aside(lead: String, vararg states: String): String? {
    val paint = paint(type(LightKit.SMALL), role = TextRole.SMALL)
    fun width(text: String) = DotText.measure(text, paint, s.style.font)
    return states.firstOrNull { width(lead) + width(it) + ASIDE_GAP <= right - LightKit.MARGIN }
}

private const val ASIDE_GAP = 14f

const val NAME_SHRINK = 0.82f

fun circle(x: Float, y: Float, r: Float) = Path().apply { addCircle(x, y, r, Path.Direction.CW) }

fun rounded(rect: RectF, radius: Float) = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
