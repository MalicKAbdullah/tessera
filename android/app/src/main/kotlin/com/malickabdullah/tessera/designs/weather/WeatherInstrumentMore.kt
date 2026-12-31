package com.malickabdullah.tessera.designs.weather

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.data.HourForecast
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
import com.malickabdullah.tessera.engine.hourFormatToggle
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Below this height in units a tile has room for the reading and little else. */
private const val LOW_TILE = 250f

/** Below this width in units there is no room for an instrument beside its figure. */
private const val NARROW_TILE = 280f

/** An hour of the city's day as a short label. */
private fun InstrumentKit.hourLabel(at: LocalDateTime): String =
    at.format(DateTimeFormatter.ofPattern(if (s.use24h) "HH:mm" else "h a"))

/** The next day of temperatures, drawn by a recorder's pen on squared paper. */
object RecorderInstrument : InstrumentForecast() {
    override val id = "weather.recorder_instrument"
    override val name = "Temperature recorder"
    override val blurb = "The next 24 hours traced on chart paper."
    override val sizes = listOf(SizeClass.WIDE)
    override val extras = listOf(Extra.highLow, Extra.city, hourFormatToggle)

    override fun liveKey(scene: SceneInputs) = "${super.liveKey(scene)}|${scene.use24h}"

    override fun InstrumentKit.forecast(weather: WeatherState) {
        val card = card()
        val hours = weather.hoursFrom(s.now.toInstant()).take(25)
        val today = weather.daysFrom(s.now.toInstant()).first()
        val ranged = if (s.flag(Extra.highLow.key)) "High ${shown(today.high)}° Low ${shown(today.low)}°" else null
        if (oneRow) {
            // The reading stands beside its trace, or alone on a narrow tile.
            val beside = if (w < 560f) card.right else card.left + card.width() * 0.36f
            reading("${shown(weather.temperature)}°", ranged, room = RectF(card.left, card.top, beside, card.bottom))
            if (beside < card.right) trace(hours, RectF(beside + 16f, card.top + 14f, card.right - 24f, card.bottom - 44f), card.bottom - 14f)
            return
        }
        val head = card.top + 66f
        val used = text("${shown(weather.temperature)}°", card.left + 24f, head, 64f, card.width() * 0.3f, step = 100, role = TextRole.FIGURE)
        // A narrow tile has the reading and its trace.
        val aside = if (w < 320f) emptyList() else listOfNotNull(
            place(weather)?.let { it to TextRole.NAME },
            ranged?.let { it to TextRole.WORDS },
        )
        aside.forEachIndexed { i, (line, role) ->
            text(line, card.right - 24f, head - 30f * (aside.size - 1 - i), 27f, card.width() - used - 72f, soft, align = Paint.Align.RIGHT, role = role)
        }
        trace(hours, RectF(card.left + 24f, head + 22f, card.right - 24f, card.bottom - 46f), card.bottom - 16f)
    }

    /** The pen's line over [hours] on squared [paper], the hours printed on baseline [foot]. */
    private fun InstrumentKit.trace(hours: List<HourForecast>, paper: RectF, foot: Float) {
        val step = paper.width() / (hours.size - 1)
        val (low, high) = WeatherMath.niceRange(hours.map { it.temperature })
        fun x(i: Int) = paper.left + step * i
        fun y(t: Float) = paper.bottom - 8f - (paper.height() - 40f) * (t - low) / (high - low)
        repeat(4) { val at = paper.top + paper.height() * it / 3f; line(paper.left, at, paper.right, at, 1.6f, palette.well) }
        for (i in hours.indices step 3) line(x(i), paper.top, x(i), paper.bottom, 1.6f, palette.well)
        val readings = hours.map { it.temperature }
        val slopes = monotoneSlopes(readings)
        val trace = Path().apply {
            moveTo(x(0), y(readings.first()))
            for (i in 1 until readings.size) {
                cubicTo(
                    x(i - 1) + step / 3f, y(readings[i - 1] + slopes[i - 1] / 3f),
                    x(i) - step / 3f, y(readings[i] - slopes[i] / 3f),
                    x(i), y(readings[i]),
                )
            }
        }
        c.drawPath(
            trace,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 6f
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                color = accent
            },
        )
        dot(x(0), y(hours.first().temperature), 11f, ink)
        for (i in (if (w < 360f) IntProgression.fromClosedRange(1, 0, 1) else 6 until hours.size step 6)) {
            dot(x(i), y(hours[i].temperature), 7f, ink)
            val room = step * 6f
            text("${shown(hours[i].temperature)}°", x(i), y(hours[i].temperature) - 16f, 24f, room, step = 100, align = if (i == hours.lastIndex) Paint.Align.RIGHT else Paint.Align.CENTER)
            text(hourLabel(hours[i].time), x(i), foot, 22f, room, soft, align = if (i == hours.lastIndex) Paint.Align.RIGHT else Paint.Align.CENTER)
        }
        if (w >= 360f) text("Now", x(0), foot, 22f, step * 4f, ink, step = 100)
    }
}

/** A rain gauge filled with what the next twelve hours will bring. */
object RainGaugeInstrument : InstrumentForecast() {
    override val id = "weather.rain_instrument"
    override val name = "Rain gauge"
    override val blurb = "How much rain the next 12 hours bring, and when."
    override val sizes = listOf(SizeClass.SMALL)
    override val extras = listOf(Extra.rainTimes, Extra.city, hourFormatToggle)

    override fun liveKey(scene: SceneInputs) = "${super.liveKey(scene)}|${scene.use24h}"

    private const val HOURS = 12

    override fun InstrumentKit.forecast(weather: WeatherState) {
        val card = card()
        val hours = weather.hoursFrom(s.now.toInstant()).take(HOURS)
        val total = hours.sumOf { it.precipitationMm.toDouble() }.toFloat()
        val imperial = WeatherKit.fahrenheit(s)
        val amount = if (imperial) String.format(Locale.getDefault(), "%.2f", total / 25.4f) else "${total.roundToInt()}"
        val unit = if (imperial) "in of rain" else "mm of rain"

        if (w < NARROW_TILE) {
            mid(amount, midX, midY - 16f, 100f, card.width() - 24f, step = 100, role = TextRole.FIGURE)
            text(unit, midX, card.bottom - 18f, 26f, card.width() - 20f, soft, align = Paint.Align.CENTER)
            return
        }
        // The tube reads millimetres in whole fives, at least one five of them.
        val full = max(1, ceil(total / 5f).toInt()) * 5
        val tube = RectF(card.left + 24f, card.top + 24f, card.left + 92f, card.bottom - 24f)
        flat(tube, palette.well, 18f)
        if (total > 0f) {
            val level = tube.bottom - tube.height() * total / full
            c.save()
            c.clipPath(Path().apply { addRoundRect(tube, 18f, 18f, Path.Direction.CW) })
            flat(RectF(tube.left, level, tube.right, tube.bottom), InstrumentPalette.WATER, 0f)
            c.restore()
        }
        repeat(11) {
            val at = tube.bottom - tube.height() * it / 10f
            val major = it % 5 == 0
            line(tube.right + 8f, at, tube.right + if (major) 24f else 16f, at, if (major) 3.6f else 1.8f, if (major) ink else palette.mute)
        }

        val left = tube.right + 40f
        val room = card.right - 16f - left
        if (h < LOW_TILE) {
            mid(amount, left, midY - 18f, 100f, room, step = 100, align = Paint.Align.LEFT, role = TextRole.FIGURE)
            text(unit, left, card.bottom - 16f, 25f, room, soft)
            return
        }
        val where = place(weather)
        if (where == null && !s.flag(Extra.rainTimes.key)) {
            // Alone, the amount takes the middle of the space beside the tube.
            mid(amount, left + room / 2f, midY - 20f, 150f, room, step = 100, role = TextRole.FIGURE)
            text(unit, left + room / 2f, midY + 84f, 30f, room, soft, align = Paint.Align.CENTER)
            return
        }
        text(amount, left, card.top + 100f, 100f, room, step = 100, role = TextRole.FIGURE)
        text(unit, left, card.top + 134f, 25f, room, soft)
        var base = card.bottom - 20f
        where?.let {
            text(it, left, base, 24f, room, soft, role = TextRole.NAME)
            base -= 40f
        }
        if (s.flag(Extra.rainTimes.key)) {
            val (word, at) = change(hours)
            if (at == null) {
                text(word, left, base, 28f, room, step = 100)
            } else {
                text(hourLabel(at), left, base, 34f, room, step = 100)
                text(word, left, base - 36f, 24f, room, soft)
            }
        }
    }

    /** What the rain does next and when; no time where nothing changes within the hours shown. */
    private fun change(hours: List<HourForecast>): Pair<String, LocalDateTime?> {
        val wet = hours.first().precipitationMm > 0f
        val turn = hours.firstOrNull { (it.precipitationMm > 0f) != wet }
        return when {
            turn != null -> (if (wet) "Stops at" else "Starts at") to turn.time
            wet -> "All 12 hours" to null
            else -> "Dry for 12 h" to null
        }
    }
}

/** A compass with the arrow running the way the wind blows, the speed at its hub. */
object CompassInstrument : InstrumentForecast() {
    override val id = "weather.compass_instrument"
    override val name = "Wind compass"
    override val blurb = "Which way the wind blows and how hard."
    override val sizes = listOf(SizeClass.SMALL)
    override val extras = listOf(Extra.gusts)

    override fun InstrumentKit.forecast(weather: WeatherState) {
        val imperial = WeatherKit.fahrenheit(s)
        val (speed, unit) = WeatherMath.speed(weather.windKmh, imperial).split(" ")
        val r = min(w, h) / 2f - InstrumentKit.EDGE
        // One row is too low for a figure inside the dial: the dial stands left and the figure beside it.
        val beside = oneRow && w >= h * 1.4f
        val midX = if (beside) InstrumentKit.EDGE + r else midX
        disc(midX, midY, r)
        fun angle(degrees: Float) = degrees / 360f * InstrumentKit.TAU - InstrumentKit.TAU / 4
        scale(midX, midY, r - 8f, angle(0f), InstrumentKit.TAU, 72, 9)
        val lettered = r >= 100f
        if (lettered) {
            val heading = weather.windDirection + 180f
            listOf("N", "E", "S", "W").forEachIndexed { i, letter ->
                val a = angle(i * 90f)
                // A letter the arrow or its tail runs over is left out; the others give the bearing.
                val off = Math.floorMod((heading - i * 90f).roundToInt(), 180)
                if (min(off, 180 - off) < 22) return@forEachIndexed
                mid(letter, midX + (r - 42f) * cos(a), midY + (r - 42f) * sin(a), 27f, 40f, if (i == 0) accentPrint else soft, step = 200)
            }
        }
        val hub = if (beside) 6f else r * 0.48f
        val to = angle(weather.windDirection + 180f)
        // Head and tail stand outside the hub, so neither crosses the figure.
        fun px(along: Float, across: Float) = midX + along * cos(to) - across * sin(to)
        fun py(along: Float, across: Float) = midY + along * sin(to) + across * cos(to)
        val tip = r - 20f
        path(
            Path().apply {
                moveTo(px(tip, 0f), py(tip, 0f))
                lineTo(px(hub + 2f, 26f), py(hub + 2f, 26f))
                lineTo(px(hub + 2f, -26f), py(hub + 2f, -26f))
                close()
            },
            accent,
        )
        line(px(-hub - 2f, 0f), py(-hub - 2f, 0f), px(-tip + 8f, 0f), py(-tip + 8f, 0f), 12f, accent)
        val gusts = if (s.flag(Extra.gusts.key)) "gusts ${WeatherMath.speed(weather.gustsKmh, imperial).substringBefore(' ')}" else null
        if (beside) {
            reading(speed, gusts?.replaceFirstChar(Char::uppercase) ?: "Wind", unit, room = RectF(midX + r, InstrumentKit.EDGE, w - InstrumentKit.EDGE, h - InstrumentKit.EDGE))
            return
        }
        disc(midX, midY, hub, knobColor)
        val print = InstrumentPalette.LIGHT.ink
        val quiet = InstrumentPalette.LIGHT.soft
        if (r < 70f) {
            mid(speed, midX, midY, 58f, hub * 1.7f, print, step = 200, role = TextRole.FIGURE)
            return
        }
        val gusted = r >= 100f && gusts != null
        mid(speed, midX, midY - if (gusted) 14f else 8f, 58f, hub * 1.5f, print, step = 200, role = TextRole.FIGURE)
        mid(unit, midX, midY + if (gusted) 20f else 30f, 21f, hub * 1.5f, quiet)
        if (gusted) mid(checkNotNull(gusts), midX, midY + 42f, 18f, hub * 1.3f, quiet)
    }
}

/** An exposure meter: eleven bars lit up to the UV index. */
object UvMeterInstrument : InstrumentForecast() {
    override val id = "weather.uv_instrument"
    override val name = "UV meter"
    override val blurb = "How strong the sun is now and until when."
    override val sizes = listOf(SizeClass.SMALL)
    override val extras = listOf(Extra.label, Extra.until, hourFormatToggle)

    override fun liveKey(scene: SceneInputs) = "${super.liveKey(scene)}|${scene.use24h}"

    /** The World Health Organization calls everything from 11 up extreme. */
    private const val BARS = 11

    override fun InstrumentKit.forecast(weather: WeatherState) {
        val card = card()
        val hours = weather.hoursFrom(s.now.toInstant())
        val uv = hours.first().uv
        val reading = uv.roundToInt()
        val band = WeatherMath.uvLabel(uv)
        if (w < NARROW_TILE) {
            mid("$reading", midX, midY - 16f, 100f, card.width() - 24f, step = 200, role = TextRole.FIGURE)
            text("UV $band", midX, card.bottom - 18f, 26f, card.width() - 20f, step = 100, align = Paint.Align.CENTER)
            return
        }
        val step = (card.height() - 40f) / BARS
        repeat(BARS) { i ->
            val bottom = card.bottom - 20f - step * i
            val wide = 44f + 56f * i / (BARS - 1)
            flat(RectF(card.left + 22f, bottom - step + 6f, card.left + 22f + wide, bottom), if (i < reading) accent else palette.well, 6f)
        }
        val left = card.left + 140f
        val room = card.right - 14f - left
        if (h < LOW_TILE) {
            mid("$reading", left + room / 2f, midY - 18f, 100f, room, step = 200, role = TextRole.FIGURE)
            text(band, left + room / 2f, card.bottom - 16f, 28f, room, step = 100, align = Paint.Align.CENTER)
            return
        }
        val titled = s.flag(Extra.label.key)
        val timed = s.flag(Extra.until.key)
        if (titled) text("UV index", left, card.top + 46f, 25f, room, soft)
        mid("$reading", left + room / 2f, midY - 14f, 130f, room, step = 200, role = TextRole.FIGURE)
        text(band, left + room / 2f, midY + 68f, 30f, room, step = 100, align = Paint.Align.CENTER)
        val change = hours.firstOrNull { WeatherMath.uvLabel(it.uv) != band }
        if (timed && change != null) {
            text("until ${hourLabel(change.time)}", left + room / 2f, card.bottom - 22f, 24f, room, soft, align = Paint.Align.CENTER)
        }
    }
}

/** A hygrometer: a needle over a half dial from dry to saturated. */
object HygrometerInstrument : InstrumentForecast() {
    override val id = "weather.hygrometer_instrument"
    override val name = "Hygrometer"
    override val blurb = "How humid it is and what it feels like."
    override val sizes = listOf(SizeClass.SMALL)
    override val extras = listOf(Extra.label, Extra.feelsLike)

    override fun InstrumentKit.forecast(weather: WeatherState) {
        val titled = s.flag(Extra.label.key)
        val felt = s.flag(Extra.feelsLike.key)
        if (oneRow) return reading("${weather.humidity}%", if (titled) "Humidity" else null)
        val card = card()
        // The lines under the dial are placed first; the dial takes what is left.
        var base = card.bottom - 14f
        val feltBase = base
        if (felt) base -= 30f
        val labelBase = base
        if (titled) base -= 30f
        val figureBase = base - 2f
        val r = min(card.width() / 2f - 16f, figureBase - card.top - 92f)
        val pivotY = card.top + 18f + r + max(0f, figureBase - card.top - 92f - r) / 2f
        val start = InstrumentKit.TAU / 2
        val sweep = InstrumentKit.TAU / 2
        scale(midX, pivotY, r, start, sweep, 20, 5)
        for (value in listOf(0, 50, 100)) {
            // The end numbers stand above the needle at rest on them.
            val lift = if (value == 50) 0f else 12f
            // A number the needle would run through is left out; the needle points at its mark.
            if (abs(value - weather.humidity) <= 10 && lift < capHeight(type(InstrumentKit.NUMERAL)) / 2f + 3f) continue
            val a = start + sweep * value / 100f
            numeral("$value", midX + (r - 34f) * cos(a), pivotY + (r - 34f) * sin(a) - lift, soft)
        }
        needle(midX, pivotY, start + sweep * weather.humidity / 100f, r - 20f)
        pivot(midX, pivotY)
        text("${weather.humidity}%", midX, figureBase, 70f, card.width() - 40f, step = 200, align = Paint.Align.CENTER, maxCap = figureBase - pivotY - 18f, role = TextRole.FIGURE)
        if (titled) text("Humidity", midX, labelBase, 23f, card.width() - 30f, soft, align = Paint.Align.CENTER)
        if (felt) text("Feels ${WeatherKit.deg(s, weather.feelsLike)}", midX, feltBase, 25f, card.width() - 30f, step = 100, align = Paint.Align.CENTER)
    }
}

/** An aneroid barometer with the three words such dials carry. */
object BarometerInstrument : InstrumentForecast() {
    override val id = "weather.barometer_instrument"
    override val name = "Barometer"
    override val blurb = "Air pressure over your city on a barometer dial."
    override val sizes = listOf(SizeClass.SMALL)
    override val extras = listOf(Extra.dialWords)

    /** The ends of the dial in hectopascals, as barometers are made; the needle rests against them. */
    private const val LOW = 960f
    private const val HIGH = 1060f

    override fun InstrumentKit.forecast(weather: WeatherState) {
        val imperial = WeatherKit.fahrenheit(s)
        val figure = if (imperial) String.format(Locale.getDefault(), "%.2f", weather.pressureHpa * 0.02953f) else "${weather.pressureHpa.roundToInt()}"
        val unit = if (imperial) "inHg" else "hPa"
        if (oneRow) return reading(figure, "Air pressure", unit)
        val r = min(w, h) / 2f - InstrumentKit.EDGE
        disc(midX, midY, r)
        val start = InstrumentKit.TAU * 0.375f
        val sweep = InstrumentKit.TAU * 0.75f
        fun angle(hpa: Float) = start + sweep * (hpa.coerceIn(LOW, HIGH) - LOW) / (HIGH - LOW)
        scale(midX, midY, r - 8f, start, sweep, 50, 5)
        if (s.flag(Extra.dialWords.key) && r >= 100f) {
            // Where these words stand on household barometers.
            listOf("Rain" to 982f, "Change" to 1010f, "Fair" to 1038f).forEach { (word, hpa) ->
                val a = angle(hpa)
                turned(midX + (r - 46f) * cos(a), midY + (r - 46f) * sin(a), a + InstrumentKit.TAU / 4f) { mid(word, 0f, 0f, 22f, 90f, soft) }
            }
        }
        // The smallest dial has no room for a needle beside its figure.
        if (r >= 70f) {
            needle(midX, midY, angle(weather.pressureHpa), r - 62f)
            pivot(midX, midY)
        }
        if (r < 70f) {
            mid(figure, midX, midY, 52f, r * 1.4f, step = 200, role = TextRole.FIGURE)
            return
        }
        mid(figure, midX, midY + r * 0.48f, 52f, r * 1.0f, step = 200, role = TextRole.FIGURE)
        mid(unit, midX, midY + r * 0.76f, 22f, r * 0.7f, soft)
    }
}

/** A radio's tuning window for the air: the pointer stands at the index, over its named ranges. */
object AirTunerInstrument : InstrumentDesign() {
    override val id = "weather.tuner_instrument"
    override val category = Category.WEATHER
    override val name = "Air tuner"
    override val blurb = "The air over your city this hour, on the US or European index."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.label, Toggle.Choice("scale", "Index", AirScale.entries.map { it.id to it.label }, AirScale.US.id))
    override val signals = setOf(Signal.WEATHER, Signal.CONTENT, Signal.AIR)

    override fun liveKey(scene: SceneInputs): String {
        val hour = scene.data.air?.at(scene.now.toInstant())
        return "${scene.data.content.city?.key}|${hour?.time}|${hour?.us}|${hour?.european}|${scene.choice("scale")}"
    }

    override fun InstrumentKit.draw() {
        if (s.data.content.city == null) return notice(name, "No city yet", "Tap to choose one")
        val air = s.data.air ?: return notice(name, "Waiting for the forecast", "Needs internet", opensEditor = false)
        val hour = air.at(s.now.toInstant()) ?: return notice(name, "Forecast out of date", "Needs internet", opensEditor = false)
        val kind = AirScale.entries.first { it.id == s.choice("scale") }
        val index = kind.of(hour)
        if (oneRow) return reading("$index", kind.name(index))
        val card = card()
        val titled = s.flag(Extra.label.key)
        val window = RectF(card.left + 16f, card.bottom - 92f, card.right - 16f, card.bottom - 16f)
        val room = card.width() - 32f
        if (titled) text(kind.label, midX, card.top + 42f, 24f, room, soft, align = Paint.Align.CENTER)
        val top = card.top + if (titled) 52f else 16f
        val named = window.top - 12f
        val figure = named - 36f
        mid("$index", midX, (top + figure) / 2f, 130f, room, step = 200, maxCap = figure - top, role = TextRole.FIGURE)
        text(kind.name(index), midX, named, 30f, room, step = 100, align = Paint.Align.CENTER)

        face(window, palette.solid, 18f)
        // Each named range has the same length of the scale, whatever numbers it spans.
        val ranges = kind.bands.size + 1
        val step = (window.width() - 24f) / ranges
        val range = kind.bands.indexOfFirst { index <= it.first }.let { if (it < 0) kind.bands.size else it }
        val from = if (range == 0) 0 else kind.bands[range - 1].first
        val to = kind.bands.getOrNull(range)?.first ?: (from * 2)
        val left = window.left + 12f
        repeat(ranges * 4 + 1) {
            val x = left + step * it / 4f
            val major = it % 4 == 0
            line(x, window.top + 16f, x, window.top + if (major) 40f else 30f, if (major) 3.4f else 1.6f, palette.onSolid)
        }
        repeat(ranges) {
            val x = left + step * it
            flat(RectF(x + 3f, window.bottom - 28f, x + step - 3f, window.bottom - 16f), if (it == range) accent else palette.mute)
        }
        val at = left + step * (range + ((index - from) / (to - from).toFloat()).coerceIn(0.05f, 0.95f))
        line(at, window.top + 6f, at, window.bottom - 6f, 6f, accent)
    }
}
