package com.malickabdullah.tessera.designs.light

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import com.malickabdullah.tessera.designs.DotText
import com.malickabdullah.tessera.designs.TextFit
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import android.text.format.DateFormat
import kotlin.math.max
import kotlin.math.min

/** Width of [text] set at [size] units, at exactly that size. */
fun LightKit.width(text: String, size: Float, role: TextRole = TextRole.HERO): Float =
    DotText.measure(text, paint(size, role = role), s.style.font)

/** [date] written by a skeleton such as "dMMM", in the order the user's language puts it. */
fun dateText(date: java.time.temporal.TemporalAccessor, skeleton: String): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton)).format(date)

/** A length of time, as "1 h 07", "2 h" or "32 min"; from two days on, in days. */
fun duration(minutes: Long): String = when {
    minutes < 60 -> "$minutes min"
    minutes >= 2 * 24 * 60 -> "${minutes / (24 * 60)} days"
    minutes % 60 == 0L -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${(minutes % 60).toString().padStart(2, '0')}"
}

/**
 * [text] wrapped into [area] from its top, as large as fits between [least]
 * and [size] (both before the user's text size); what still does not fit ends
 * in an ellipsis. Returns the baseline of the last line.
 */
fun LightKit.paragraph(
    text: String,
    x: Float,
    area: RectF,
    size: Float,
    least: Float,
    color: Int = ink,
    shader: Shader? = null,
    centred: Boolean = false,
    leading: Float = 1.22f,
): Float {
    val top = type(size)
    val bottom = min(type(least), top)
    val width = area.width()
    val fitted = TextFit.fitSize(text, width, area.height(), leading, bottom, top) { t, z -> width(t, z) }
    val measure = { t: String -> width(t, fitted) }
    val room = max(1, (area.height() / (fitted * leading)).toInt())
    val lines = TextFit.clamp(TextFit.wrap(text, width, measure), room, width, measure)
    var y = area.top + capHeight(fitted)
    lines.forEachIndexed { i, line ->
        if (i > 0) y += fitted * leading
        text(line, x, y, fitted / s.k, width, color, TextRole.HERO, align = if (centred) Paint.Align.CENTER else Paint.Align.LEFT, shader = shader)
    }
    return y
}

/** The largest size up to [size] (before the user's text size) at which every one of [texts] is at most [maxWidth] wide. */
fun LightKit.common(texts: List<String>, size: Float, maxWidth: Float, role: TextRole = TextRole.HERO): Float =
    texts.minOf { fit(it, type(size), maxWidth, role) }

/** [date] as "6 Jan", with its year once that is not [today]'s. */
fun shortDate(date: LocalDate, today: LocalDate): String = dateText(date, if (date.year == today.year) "dMMM" else "dMMMyyyy")

/** The first of [tails], longest first, that leaves [lead] its room on the foot line; none when not even the shortest does. */
fun LightKit.tail(lead: String, vararg tails: String): String? {
    val size = type(LightKit.SMALL)
    val room = right - LightKit.MARGIN - width(lead, size, TextRole.SMALL) - 14f
    return tails.firstOrNull { width(it, size, TextRole.SMALL) <= room }
}

/**
 * A list line: [content] at its set size, ending in an ellipsis where it is too
 * long, so the rows of a list stay one size.
 */
fun LightKit.entry(
    content: String,
    x: Float,
    y: Float,
    size: Float,
    maxWidth: Float,
    color: Int = ink,
    role: TextRole = if (size < 27f) TextRole.SMALL else TextRole.HERO,
) {
    text(TextFit.ellipsize(content, maxWidth) { width(it, type(size), role) }, x, y, size, maxWidth, color, role)
}
