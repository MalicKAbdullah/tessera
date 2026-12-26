package com.malickabdullah.tessera.engine

import android.content.Context
import android.content.res.Configuration
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.format.DateFormat
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Measures live clock text the way the launcher's TextClock lays it out. A
 * line wider than the view wraps, and with maxLines=1 only its first part is
 * shown ("10" reads "1"), so a clock's size has to fit every string its
 * format can ever produce.
 *
 * Two faces can draw the same RemoteViews: the bundled one (this app's own
 * window, and launchers before Android 12) and the system default (Android 12+
 * launchers inflate with a restricted context, which does not load font
 * resources). A size fits only if it fits both.
 */
class ClockText(private val context: Context, face: FontFace) {
    private val density = context.resources.displayMetrics.density
    private val typefaces = listOf(Fonts.typeface(context, face), systemTypeface())

    /** Whether every string of [formats] fits on one line in a box [widthDp] wide at [sizeDp]. */
    fun fitsWidth(formats: Collection<String>, caps: Boolean, sizeDp: Float, widthDp: Float): Boolean =
        width(formats, caps, sizeDp) <= pixels(widthDp)

    /** Widest line, in dp on a whole pixel, that [formats] can produce at [sizeDp]. */
    fun widthDp(formats: Collection<String>, caps: Boolean, sizeDp: Float): Float = width(formats, caps, sizeDp) / density

    /** Height of the tallest face's line at [sizeDp], in dp. */
    fun lineHeightDp(sizeDp: Float): Float = typefaces.maxOf { face ->
        val fm = paint(face, sizeDp * density).fontMetrics
        fm.descent - fm.ascent
    } / density

    private fun pixels(dp: Float): Int = floor(dp * density + FLOAT_ERROR).toInt()

    private fun width(formats: Collection<String>, caps: Boolean, sizeDp: Float): Int = typefaces.maxOf { face ->
        val paint = paint(face, sizeDp * density)
        formats.distinct().maxOf { format -> widest(format, caps, face, paint) }
    }

    /**
     * The widest string of [format] as [paint] sets it. Hinting moves each
     * glyph's advance by less than a pixel, so only strings whose scaled
     * outline width is within a pixel per glyph of the widest can win; only
     * those are measured at the real size.
     */
    private fun widest(format: String, caps: Boolean, face: Typeface, paint: Paint): Int {
        val outlines = outlines(format, caps, face)
        val ratio = paint.textSize / OUTLINE_SIZE
        val floor = outlines.maxOf { (text, width) -> width * ratio - text.length }
        return ceil(outlines.filter { (text, width) -> width * ratio + text.length >= floor }.maxOf { (text, _) -> paint.measureText(text) }).toInt()
    }

    private fun outlines(format: String, caps: Boolean, face: Typeface): List<Pair<String, Float>> =
        synchronized(cache) {
            cache.getOrPut(Key(format, caps, face, Locale.getDefault())) {
                val paint = paint(face, OUTLINE_SIZE).apply { flags = flags or Paint.LINEAR_TEXT_FLAG or Paint.SUBPIXEL_TEXT_FLAG }
                strings(format).map { if (caps) it.uppercase() else it }.map { it to paint.measureText(it) }
            }
        }

    /** A TextView's own paint: anti-aliased, hinted, whole-pixel advances. */
    private fun paint(face: Typeface, sizePx: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face
        textSize = sizePx
    }

    /** The default face as TextView draws it, including the "bold text" accessibility setting. */
    private fun systemTypeface(): Typeface {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return Typeface.DEFAULT
        val adjustment = context.resources.configuration.fontWeightAdjustment
        if (adjustment == Configuration.FONT_WEIGHT_ADJUSTMENT_UNDEFINED || adjustment == 0) return Typeface.DEFAULT
        return Typeface.create(Typeface.DEFAULT, (Typeface.DEFAULT.weight + adjustment).coerceIn(1, 1000), false)
    }

    private data class Key(val format: String, val caps: Boolean, val face: Typeface, val locale: Locale)

    companion object {
        private const val OUTLINE_SIZE = 1000f

        /** Absorbs dp → px round trips such as 37 / 2.625 * 2.625 = 36.999996. */
        private const val FLOAT_ERROR = 0.001f

        private val cache = HashMap<Key, List<Pair<String, Float>>>()

        /** Every distinct string [format] can show, in the current locale. */
        fun strings(format: String): Set<String> {
            val letters = format.replace(Regex("'[^']*'"), "")
            val date = letters.any { it in "EcdMLy" }
            val time = letters.any { it in "hHkKma" }
            val seconds = 's' in letters
            check(listOf(date, time, seconds).count { it } == 1) { "Clock format \"$format\" must show a date, a time or seconds" }
            val calendar: Calendar = GregorianCalendar(TimeZone.getTimeZone(ZoneOffset.UTC))
            calendar.clear()
            calendar.set(2024, Calendar.JANUARY, 1)
            val (field, steps) = when {
                // The Gregorian weekday/date pattern repeats every 28 years.
                date -> Calendar.DAY_OF_MONTH to (LocalDate.of(2052, 1, 1).toEpochDay() - LocalDate.of(2024, 1, 1).toEpochDay()).toInt()
                time -> Calendar.MINUTE to 24 * 60
                else -> Calendar.SECOND to 60
            }
            return buildSet {
                repeat(steps) {
                    add(DateFormat.format(format, calendar).toString())
                    calendar.add(field, 1)
                }
            }
        }

        /** The largest size up to [max] that [fits]; [fits] must hold for every size below one it holds for. */
        fun largest(max: Float, fits: (Float) -> Boolean): Float {
            if (fits(max)) return max
            var lo = 0f
            var hi = max
            while (hi - lo > 0.1f) {
                val mid = (lo + hi) / 2f
                if (fits(mid)) lo = mid else hi = mid
            }
            return lo
        }
    }
}
