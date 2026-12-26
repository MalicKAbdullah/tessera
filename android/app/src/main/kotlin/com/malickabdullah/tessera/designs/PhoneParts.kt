package com.malickabdullah.tessera.designs

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import com.malickabdullah.tessera.data.ScreenUse
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.designs.instrument.message
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.Toggle
import kotlin.math.min

/** Whether the user keeps the secondary line [extra]. */
internal fun InstrumentKit.shows(extra: Toggle.Switch) = s.flag(extra.key)

/**
 * The title line of [area] when [name] is given. Returns where the object may
 * start: below the title, or at the top of [area] without one.
 */
internal fun InstrumentKit.title(area: RectF, name: String?, align: Paint.Align = Paint.Align.LEFT): Float {
    if (name == null) return area.top + 14f
    val x = if (align == Paint.Align.CENTER) area.centerX() else area.left + 22f
    text(name, x, area.top + 36f, 24f, area.width() - 36f, soft, align = align)
    return area.top + 46f
}

/**
 * A widget with nothing true to show: its object at rest and greyed, over one
 * short [line] that says what is missing.
 */
internal fun InstrumentKit.resting(line: String, obj: InstrumentKit.(RectF) -> Unit) {
    if (oneRow) return message(line, s.design.name)
    val card = card()
    // The line takes a second one only on a tile too narrow to print it legibly on one.
    val room = card.width() - 24f
    val two = width(line, type(21f)) > room
    val words = RectF(card.left + 12f, card.bottom - if (two) 76f else 48f, card.right - 12f, card.bottom - 12f)
    val area = RectF(card.left + 16f, card.top + 16f, card.right - 16f, words.top - 12f)
    val grey = Paint().apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        alpha = 130
    }
    c.saveLayer(null, grey)
    obj(area)
    c.restore()
    if (two) {
        paragraph(line, words, 27f, ink, align = Paint.Align.CENTER)
    } else {
        text(line, card.centerX(), card.bottom - 22f, 27f, room, ink, align = Paint.Align.CENTER)
    }
}

/** The size at which every wheel of a counter prints: the widest digit fits a wheel [width] wide. */
internal fun InstrumentKit.wheelSize(width: Float, height: Float): Float = fit("8", type(96f), width - 10f, 100, height * 0.52f)

/** One digit wheel of a counter, shaded where it curves away above and below; blank while there is no digit. */
internal fun InstrumentKit.wheel(wheel: RectF, digit: String, size: Float) {
    flat(wheel, if (palette.dark) palette.tileBottom else palette.solid, 9f)
    text(digit, wheel.centerX(), wheel.centerY() + capHeight(size, 100) / 2f, size / s.k, wheel.width(), palette.onSolid, step = 100, align = Paint.Align.CENTER, role = TextRole.FIGURE)
    for (i in 0 until 3) {
        val band = wheel.height() * 0.07f
        val shade = (0x70 - i * 0x22) shl 24
        flat(RectF(wheel.left, wheel.top + i * band, wheel.right, wheel.top + (i + 1) * band), shade, 0f)
        flat(RectF(wheel.left, wheel.bottom - (i + 1) * band, wheel.right, wheel.bottom - i * band), shade, 0f)
    }
}

/** A row of wheels reading [number] across [area]; a decimal point takes a narrow gap of its own. */
internal fun InstrumentKit.wheels(number: String, area: RectF) {
    val gap = 5f
    val point = 16f
    val digits = number.count { it != '.' }
    val width = min(66f, (area.width() - gap * (number.length - 1) - point * (number.length - digits)) / digits)
    val size = wheelSize(width, area.height())
    var x = area.centerX() - (width * digits + point * (number.length - digits) + gap * (number.length - 1)) / 2f
    number.forEach {
        if (it == '.') {
            dot(x + point / 2f, area.bottom - 9f, 6f, ink)
            x += point + gap
        } else {
            wheel(RectF(x, area.top, x + width, area.bottom), it.toString(), size)
            x += width + gap
        }
    }
}

/** A unit's size and the gap before it, as shares of the number's size. */
private const val UNIT = 0.45f
private const val UNIT_GAP = 0.12f

/** The size of the number in a [figure] that stays within [maxWidth] and [maxCap]. */
internal fun InstrumentKit.figureSize(number: String, unit: String?, size: Float, maxWidth: Float, maxCap: Float = Float.MAX_VALUE): Float {
    val big = fit(number, type(size), maxWidth, 100, maxCap)
    return big * min(1f, maxWidth / figureWidth(number, unit, big))
}

private fun InstrumentKit.figureWidth(number: String, unit: String?, big: Float) =
    width(number, big, 100) + (unit?.let { big * UNIT_GAP + width(it, big * UNIT) } ?: 0f)

/** A number with its unit on baseline [y], centred on [x] or starting there. */
internal fun InstrumentKit.figure(
    number: String, unit: String?, x: Float, y: Float, size: Float, maxWidth: Float,
    color: Int = ink, centred: Boolean = true, maxCap: Float = Float.MAX_VALUE,
) {
    val big = figureSize(number, unit, size, maxWidth, maxCap)
    val used = width(number, figureType(big), 100)
    val rest = unit?.let { width(it, big * UNIT) } ?: 0f
    val gap = if (unit == null) 0f else big * UNIT_GAP
    val left = if (centred) x - (used + gap + rest) / 2f else x
    text(number, left, y, big / s.k, figureWidth(number, unit, big) + 4f, color, step = 100, role = TextRole.FIGURE)
    if (unit != null) text(unit, left + used + gap, y - figureLift(big, 100), big * UNIT / s.k, rest + 4f, soft)
}

/** Draws from the system's usage log, or shows [rest] with what there is nothing to draw from. */
internal fun InstrumentKit.screenUse(rest: InstrumentKit.(RectF) -> Unit, draw: InstrumentKit.(ScreenUse) -> Unit) {
    val use = s.data.screenUse ?: return resting(
        // Android keeps the log closed until the first unlock after a restart.
        if (Access.USAGE.granted(s.context)) "Unlock your phone once" else "Allow usage access", rest,
    )
    draw(use)
}

/** "3h 12m", or "12 min" under an hour. */
internal fun spent(minutes: Int) = if (minutes < 60) "$minutes min" else "${minutes / 60}h ${"%02d".format(minutes % 60)}m"

/** The radius of a round object that fits [area]. */
internal fun radiusIn(area: RectF) = min(area.width(), area.height()) / 2f
