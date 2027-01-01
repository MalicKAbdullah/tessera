package com.malickabdullah.tessera.engine

import android.content.Context
import android.text.format.DateFormat
import com.malickabdullah.tessera.security.Vault
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAccessor
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt

private const val PHONE_HOURS = "system"
private const val DAY_FIRST = "design"
private const val MONTH_FIRST = "month"
private const val PHONE_WEEK = "region"
private const val METRIC = "c"

/**
 * What the user words once for the whole app and may word otherwise on any
 * widget. [key] and the values are stored with placed widgets, so they never
 * change. [default] is the app's value until the user picks one.
 */
enum class Format(val key: String, val label: String, val options: List<Pair<String, String>>, val default: String) {
    TIME("hours", "Hour format", listOf(PHONE_HOURS to "System", "12" to "12-hour", "24" to "24-hour"), PHONE_HOURS),

    /** Dates in words, day or month first, or in figures; the figured values are clock patterns. */
    DATE(
        "dateFormat",
        "Date format",
        listOf(
            DAY_FIRST to "31 Dec",
            MONTH_FIRST to "Dec 31",
            "yyyy/MM/dd" to "2026/12/31",
            "MM/dd/yyyy" to "12/31/2026",
            "dd/MM/yyyy" to "31/12/2026",
            "dd.MM.yyyy" to "31.12.2026",
            "yyyy-MM-dd" to "2026-12-31",
        ),
        DAY_FIRST,
    ),
    WEEK(
        "week",
        "Week starts on",
        listOf(PHONE_WEEK to "Phone's region", "monday" to "Monday", "sunday" to "Sunday", "saturday" to "Saturday"),
        PHONE_WEEK,
    ),
    UNITS("units", "Units", listOf(METRIC to "°C and km/h", "f" to "°F and mph"), METRIC),
    ;

    /** A widget's own choice: the app's, or one of [options]. */
    val toggle: Toggle.Choice get() = Toggle.Choice(key, label, listOf(SAME_AS_APP to "Same as app") + options, SAME_AS_APP)

    private val doc get() = "format.$key"

    /** The app's value. */
    fun get(context: Context): String = Vault.readText(context, doc) ?: default

    /** Sets the app's value, which every widget without a choice of its own follows. */
    fun set(context: Context, value: String) {
        require(options.any { it.first == value }) { "$key has no option $value" }
        Vault.writeText(context, doc, value)
        Engine.renderAll(context)
        PickerPreviews.sync(context)
    }

    companion object {
        const val SAME_AS_APP = "app"

        fun of(key: String): Format = entries.first { it.key == key }

        /** The app's value of each. */
        fun all(context: Context): Map<Format, String> = entries.associateWith { it.get(context) }
    }
}

/** The one way a design words times, dates, weeks and measures. */
interface Formatting {
    val context: Context

    /** The value in effect: the widget's own, or else the app's. */
    fun chosen(format: Format): String

    /** Whether time reads as 24-hour. */
    val use24h: Boolean
        get() = when (chosen(Format.TIME)) {
            "24" -> true
            "12" -> false
            else -> DateFormat.is24HourFormat(context)
        }

    /** The clock pattern for the hour format in use. */
    fun timePattern(h12: String, h24: String): String = if (use24h) h24 else h12

    /** [at] by the clock, in the design's wording for each hour format. */
    fun time(at: TemporalAccessor, h12: String = "h:mm a", h24: String = "HH:mm"): String = name(at, timePattern(h12, h24))

    /** A time for a design that sets the half of the day apart: "09:30" with no suffix, or "9:30" and "AM". */
    fun clockParts(t: LocalTime): Pair<String, String> = if (use24h) {
        "%02d:%02d".format(t.hour, t.minute) to ""
    } else {
        "${(t.hour + 11) % 12 + 1}:%02d".format(t.minute) to if (t.hour < 12) "AM" else "PM"
    }

    /** An hour on an axis: "08", or "8a". */
    fun hourMark(hour: Int): String =
        if (use24h) "%02d".format(hour) else "${(hour + 11) % 12 + 1}${if (hour < 12) "a" else "p"}"

    /** Whether the user asked for dates in figures. */
    val figuredDates: Boolean get() = chosen(Format.DATE).let { it != DAY_FIRST && it != MONTH_FIRST }

    /**
     * The pattern for a date, from the parts the design words it with:
     * [weekday] with what separates it from the rest, [day], [month] unless the
     * design shows none, and the [year]. Figures replace all of them, after
     * [figured], the weekday a design keeps beside them.
     */
    fun datePattern(weekday: String = "", day: String = "d", month: String? = "MMM", year: Boolean = false, figured: String = ""): String {
        val order = chosen(Format.DATE)
        return when (order) {
            DAY_FIRST -> weekday + listOfNotNull(day, month, "yyyy".takeIf { year }).joinToString(" ")
            MONTH_FIRST -> weekday + listOfNotNull(month, day).joinToString(" ") + if (year) ", yyyy" else ""
            else -> figured + order
        }
    }

    /** [at] as a date, see [datePattern]. */
    fun date(at: TemporalAccessor, weekday: String = "", day: String = "d", month: String? = "MMM", year: Boolean = false, figured: String = ""): String =
        name(at, datePattern(weekday, day, month, year, figured))

    /** [at] by a [pattern] no choice of the user's changes: a month's or a weekday's name, or one part of a time. */
    fun name(at: TemporalAccessor, pattern: String): String = DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(at)

    val firstDayOfWeek: DayOfWeek
        get() = when (chosen(Format.WEEK)) {
            "monday" -> DayOfWeek.MONDAY
            "sunday" -> DayOfWeek.SUNDAY
            "saturday" -> DayOfWeek.SATURDAY
            else -> WeekFields.of(Locale.getDefault()).firstDayOfWeek
        }

    /** The first day of the week [date] is in. */
    fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))

    val imperial: Boolean get() = chosen(Format.UNITS) != METRIC

    /** [celsius] on the scale in use. */
    fun degrees(celsius: Float): Float = if (imperial) celsius * 9f / 5f + 32f else celsius

    /** A whole number of degrees, as weather is told. */
    fun temperature(celsius: Float): String = "${degrees(celsius).roundToInt()}°"

    /** A tenth of a degree with its scale, as a thermometer in the phone reads. */
    fun sensorTemperature(celsius: Float): String = "%.1f°%s".format(degrees(celsius), if (imperial) "F" else "C")

    fun speed(kmh: Float): String = if (imperial) "${(kmh / 1.609f).roundToInt()} mph" else "${kmh.roundToInt()} km/h"

    /** A depth of rain and its unit. */
    fun rain(mm: Float): Pair<String, String> =
        if (imperial) String.format(Locale.getDefault(), "%.2f", mm / 25.4f) to "in" else "${mm.roundToInt()}" to "mm"

    /** Air pressure and its unit. */
    fun pressure(hPa: Float): Pair<String, String> =
        if (imperial) String.format(Locale.getDefault(), "%.2f", hPa * 0.02953f) to "inHg" else "${hPa.roundToInt()}" to "hPa"

    /** What [format] puts on the tile; it moves with the phone's settings where the choice follows them. */
    fun inEffect(format: Format): String = when (format) {
        Format.TIME -> "$use24h"
        Format.WEEK -> firstDayOfWeek.name
        Format.DATE, Format.UNITS -> chosen(format)
    }
}
