package com.malickabdullah.tessera.designs.weather

import android.graphics.Paint
import android.graphics.RectF
import com.malickabdullah.tessera.data.WeatherState
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.designs.instrument.InstrumentPalette
import com.malickabdullah.tessera.designs.instrument.reading
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.Format
import kotlin.math.min
import kotlin.math.roundToInt

abstract class InstrumentForecast : InstrumentDesign() {
    final override val category = Category.WEATHER
    /** The lines this design can do without. */
    open val extras: List<Toggle> get() = emptyList()

    final override val options: List<Toggle> get() = extras
    override val formats = setOf(Format.UNITS)
    final override val signals = setOf(Signal.WEATHER, Signal.CONTENT)

    override fun liveKey(scene: SceneInputs) = WeatherKit.key(scene)

    final override fun InstrumentKit.draw() {
        if (s.data.content.city == null) return notice(name, "No city yet", "Tap to choose one")
        val weather = WeatherKit.usable(s) ?: return notice(name, "Waiting for the forecast", "Needs internet", opensEditor = false)
        forecast(weather)
    }

    protected abstract fun InstrumentKit.forecast(weather: WeatherState)

    /** How old the reading is, once it is too old to pass as now. */
    private fun InstrumentKit.age(weather: WeatherState): String? =
        if (WeatherKit.offline(s, weather)) WeatherMath.ago(WeatherKit.ageMinutes(s, weather)) else null

    /** The [words] under a figure, which give way to the reading's [age]. Every figure measured now carries them. */
    protected fun InstrumentKit.under(weather: WeatherState, words: String?): String? = age(weather) ?: words

    /** The city where wanted, or the reading's [age]. */
    protected fun InstrumentKit.place(weather: WeatherState): String? = when {
        age(weather) != null -> "Updated ${age(weather)}"
        s.flag(Extra.city.key) -> weather.city
        else -> null
    }

    /** A temperature in the unit shown. */
    protected fun InstrumentKit.shown(celsius: Float) = s.degrees(celsius).roundToInt()
}

/** The temperature as a thermometer, marked at today's high and low. */
object ThermometerInstrument : InstrumentForecast() {
    override val id = "weather.thermometer_instrument"
    override val name = "Thermometer"
    override val blurb = "The temperature now between today's high and low."
    override val sizes = listOf(SizeClass.SMALL)
    override val extras = listOf(Extra.highLow, Extra.city)

    override fun InstrumentKit.forecast(weather: WeatherState) {
        val edge = InstrumentKit.EDGE
        val today = weather.daysFrom(s.now.toInstant()).first()
        val now = shown(weather.temperature)
        val high = shown(today.high)
        val low = shown(today.low)
        if (oneRow || w < 250f) {
            // No room for a scale beside the figure.
            return reading("$now°", under(weather, if (s.flag(Extra.highLow.key)) "High $high° Low $low°" else null))
        }
        // The scale runs in whole fives round everything it has to show.
        val from = (minOf(now, low) - 2).floorDiv(5) * 5
        val to = -(-(maxOf(now, high) + 2)).floorDiv(5) * 5

        val body = RectF(edge, edge, edge + 108f, h - edge)
        face(body, radius = 54f)
        val x = body.left + 32f
        val bulb = body.bottom - 40f
        val top = body.top + 30f
        val zero = bulb - 34f
        fun y(value: Int) = zero - (zero - top) * (value - from) / (to - from)
        flat(RectF(x - 9f, top - 9f, x + 9f, bulb), palette.well)
        flat(RectF(x - 9f, y(now) - 9f, x + 9f, bulb), accent)
        dot(x, bulb, 22f, accent)
        for (value in from..to) {
            if (value % 5 == 0) {
                line(x + 18f, y(value), x + 34f, y(value), 3.6f, ink)
                // A scale that spans far prints every other five.
                if (to - from <= 25 || value % 10 == 0) mid("$value", x + 54f, y(value), 20f, 34f, soft)
            } else {
                line(x + 18f, y(value), x + 26f, y(value), 1.8f, palette.mute)
            }
        }

        val left = body.right + 20f
        val room = w - left - edge
        val where = place(weather)
        val ranged = s.flag(Extra.highLow.key)
        val base = h - edge - 8f
        where?.let { text(it, left, base, 26f, room, soft, role = TextRole.NAME) }
        if (!ranged && where == null) {
            // Alone, the figure fills the space beside the thermometer, drawn taller like the figures on a flip card.
            val size = fit("$now°", 190f, room + 2f, step = 100, maxCap = h * 0.4f)
            val stretch = min(1.3f, h * 0.38f / capHeight(size, 100))
            c.save()
            c.scale(1f, stretch, midX, midY)
            mid("$now°", left - 6f + room / 2f, midY, size / s.k, room + 2f, step = 100, role = TextRole.FIGURE)
            c.restore()
            return
        }
        val big = fit("$now°", 130f, room + 4f, step = 100, maxCap = h * 0.29f)
        // Alone, the figure sits level with the middle of the thermometer.
        val figureBase = if (ranged || where != null) edge + 18f + capHeight(big, 100) else midY + capHeight(big, 100) / 2f
        text("$now°", left, figureBase, big / s.k, room + 4f, step = 100, role = TextRole.FIGURE)
        if (!ranged) return
        val lowBase = if (where == null) base else base - 44f
        text("Low $low°", left, lowBase, 32f, room, soft)
        text("High $high°", left, lowBase - 44f, 32f, room, step = 100)
    }
}

/** A week of temperature ranges as a mixing desk: one slider a day. */
object SlidersInstrument : InstrumentForecast() {
    override val id = "weather.sliders_instrument"
    override val name = "Week sliders"
    override val blurb = "Each day's low to high on its own slider; wet days run blue and carry a drop."
    override val sizes = listOf(SizeClass.WIDE)
    override val extras = listOf(Extra.rainChance)

    private val wet = setOf(Sky.DRIZZLE, Sky.RAIN, Sky.STORM)

    override fun InstrumentKit.forecast(weather: WeatherState) {
        val edge = InstrumentKit.EDGE
        val days = weather.daysFrom(s.now.toInstant())
        val count = min(days.size, ((w - 2 * edge) / 80f).toInt())
        val week = days.take(count)
        val card = card()
        val warmest = week.maxOf { it.high }
        val coldest = week.minOf { it.low }
        val step = (card.width() - 16f) / count
        val highBase = card.top + 46f
        val dayBase = card.bottom - 18f
        val lowBase = dayBase - 34f
        val top = highBase + 24f
        val bottom = lowBase - capHeight(type(30f)) - 22f
        val marked = s.flag(Extra.rainChance.key)
        fun y(t: Float) = if (warmest == coldest) (top + bottom) / 2f else bottom - (bottom - top) * (t - coldest) / (warmest - coldest)
        week.forEachIndexed { i, day ->
            val x = card.left + 8f + step * (i + 0.5f)
            val room = step - 6f
            text("${shown(day.high)}°", x, highBase, 34f, room, step = 100, align = Paint.Align.CENTER)
            if (bottom - top > 20f) {
                flat(RectF(x - 8f, top - 8f, x + 8f, bottom + 8f), palette.well)
                val colour = if (WeatherMath.sky(day.code) in wet) InstrumentPalette.WATER else accent
                flat(RectF(x - 8f, y(day.high), x + 8f, y(day.low)), colour, 0f)
                for (at in listOf(y(day.high), y(day.low))) {
                    face(RectF(x - 19f, at - 8f, x + 19f, at + 8f), knobColor, 7f)
                    line(x - 11f, at, x + 11f, at, 2.4f, InstrumentPalette.LIGHT.ink)
                }
            }
            val low = "${shown(day.low)}°"
            // Blue says nothing by itself: a wet day also carries a drop beside its low.
            if (marked && WeatherMath.sky(day.code) in wet) {
                val tall = capHeight(type(30f))
                val used = width(low, fit(low, type(30f), room - 18f))
                val left = x - (used + 17f) / 2f
                drop(left + 6f, lowBase - tall, tall)
                text(low, left + 17f, lowBase, 30f, room - 18f, soft)
            } else {
                text(low, x, lowBase, 30f, room, soft, align = Paint.Align.CENTER)
            }
            val today = day.date == weather.localTime(s.now.toInstant()).toLocalDate()
            val label = if (today) "Today" else s.name(day.date, "EEE")
            text(label, x, dayBase, 24f, room, if (today) ink else soft, step = if (today) 200 else 0, align = Paint.Align.CENTER)
        }
    }
}
