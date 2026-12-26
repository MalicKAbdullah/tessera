package com.malickabdullah.tessera.engine

import android.graphics.Paint
import android.graphics.Typeface
import android.text.format.DateFormat
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/**
 * Times and dates set by an Android clock pattern. A clock's size has to fit
 * every string its pattern can ever produce, or it would change from one
 * minute to the next.
 */
object ClockText {
    private data class Key(val pattern: String, val caps: Boolean, val face: Typeface?, val spacing: Float, val size: Float, val locale: Locale)

    private val cache = HashMap<Key, Float>()

    fun format(pattern: String, at: ZonedDateTime, caps: Boolean): String =
        cased(DateFormat.format(pattern, GregorianCalendar.from(at)).toString(), caps)

    /** The width of the widest string [pattern] can show in [p]. */
    fun widest(pattern: String, caps: Boolean, p: Paint): Float = synchronized(cache) {
        cache.getOrPut(Key(pattern, caps, p.typeface, p.letterSpacing, p.textSize, Locale.getDefault())) {
            strings(pattern).maxOf { p.measureText(cased(it, caps)) }
        }
    }

    private fun cased(text: String, caps: Boolean) = if (caps) text.uppercase() else text

    /** Every distinct string [pattern] can show, in the current locale. */
    fun strings(pattern: String): Set<String> {
        val letters = pattern.replace(Regex("'[^']*'"), "")
        val date = letters.any { it in "EcdMLy" }
        val time = letters.any { it in "hHkKma" }
        val seconds = 's' in letters
        check(listOf(date, time, seconds).count { it } == 1) { "Clock pattern \"$pattern\" must show a date, a time or seconds" }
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
                add(DateFormat.format(pattern, calendar).toString())
                calendar.add(field, 1)
            }
        }
    }
}
