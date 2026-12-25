package com.malickabdullah.tessera.designs.weather

import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import com.malickabdullah.tessera.data.City
import com.malickabdullah.tessera.data.DayForecast
import com.malickabdullah.tessera.data.HourForecast
import com.malickabdullah.tessera.data.WeatherState
import com.malickabdullah.tessera.designs.TextFit
import com.malickabdullah.tessera.designs.light.tail
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.TextRole
import com.malickabdullah.tessera.designs.light.dateText
import com.malickabdullah.tessera.designs.light.width
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.hourFormatToggle
import com.malickabdullah.tessera.engine.withAlpha
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Designs drawn from the forecast for the user's city, with its missing and out-of-date states. */
abstract class ForecastDesign : LightDesign() {
    final override val category = Category.WEATHER
    final override val signals = setOf(Signal.WEATHER, Signal.CONTENT)

    override fun liveKey(scene: SceneInputs) = WeatherKit.key(scene, "${scene.use24h}")

    protected fun LightKit.forecast(): Pair<City, WeatherState>? {
        val city = s.data.content.city
        val weather = WeatherKit.usable(s)
        when {
            city == null -> notice(name, "No city yet", "Tap to choose one")
            weather != null -> return city to weather
            s.data.weather == null -> notice(name, "Waiting for the forecast", "Needs internet")
            else -> notice(name, "Forecast out of date", "Needs internet")
        }
        return null
    }

    /** How old an offline reading is; nothing while it is fresh. */
    protected fun LightKit.age(weather: WeatherState): String? =
        if (WeatherKit.offline(s, weather)) WeatherMath.ago(WeatherKit.ageMinutes(s, weather)) else null

    /** Forecast hours are whole, so a 12-hour one needs no minutes. */
    protected fun LightKit.hourLabel(time: LocalDateTime): String =
        if (s.use24h) time(time.toLocalTime()) else time.format(DateTimeFormatter.ofPattern("h a"))

    protected fun LightKit.now(weather: WeatherState): LocalDateTime = weather.localTime(s.now.toInstant())
}

/** The next twelve hours of rain as bars. */
object RainLight : ForecastDesign() {
    override val id = "weather.rain_light"
    override val name = "Rain"
    override val blurb = "When rain starts or stops in the next 12 hours, and how much is coming."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(WeatherKit.unitsToggle, hourFormatToggle)

    private const val HOURS = 12

    /** Millimetres an hour from which rain counts as heavy; such an hour fills a bar. */
    private const val HEAVY_MM = 7.6f

    override fun liveKey(scene: SceneInputs) = WeatherKit.key(scene, "${scene.use24h}|${scene.choice("units")}")

    override fun LightKit.draw() {
        val (_, weather) = forecast() ?: return
        val hours = weather.hoursFrom(s.now.toInstant()).take(HOURS)
        val wet = hours.map { it.precipitationMm > 0f }
        val snow = hours.any { it.precipitationMm > 0f && WeatherMath.sky(it.code) == Sky.SNOW }
        label(if (snow) "Snow" else "Rain", age(weather))
        val total = amount(hours.sumOf { it.precipitationMm.toDouble() }.toFloat())
        val starts = wet.indexOf(true)
        val ends = wet.indexOf(false)
        when {
            starts < 0 -> value("Dry", note = "next ${hours.size} h")
            starts > 0 -> value(hourLabel(hours[starts].time), note = total, before = "starts")
            ends < 0 -> value("Now", note = total)
            else -> value(hourLabel(hours[ends].time), note = total, before = "until")
        }
        val room = picture()
        if (room.height() < 40f) return
        val full = max(HEAVY_MM, hours.maxOf { it.precipitationMm })
        // The square root keeps a drizzle visible beside a downpour.
        val heights = hours.map { sqrt(it.precipitationMm / full) }
        val peak = heights.indexOf(heights.max())
        val tallest = room.height() * 0.8f
        bars(heights, room.left, room.bottom, room.width(), tallest) {
            when {
                !wet[it] -> LightKit.Bar.UNLIT
                it == peak -> LightKit.Bar.NOW
                else -> LightKit.Bar.LIT
            }
        }
        if (starts < 0) return
        // Drops over the bars, only when something is coming.
        repeat(9) { i ->
            val x = room.right - 8f - (i * 37) % 100
            val y = room.top + (i * 0.23f % 1f) * (room.height() * 0.34f)
            if (x > room.left && !s.texts.any { it.box.contains(x, y) }) {
                line(x, y, x - 2.4f, y + 10f, 2f, withAlpha(tone.core, 0.3f + 0.45f * ((i * 0.37f) % 1f)))
            }
        }
    }

    private fun LightKit.amount(mm: Float): String = when {
        WeatherKit.fahrenheit(s) -> String.format(Locale.getDefault(), "%.2f in", mm / 25.4f)
        mm < 10f -> String.format(Locale.getDefault(), "%.1f mm", mm)
        else -> "${mm.roundToInt()} mm"
    }
}

/** Today's temperature from midnight to midnight, the light at now. */
object TodayLight : ForecastDesign() {
    override val id = "weather.today_light"
    override val name = "Temperature today"
    override val blurb = "Today's temperature hour by hour, where you are in it, and the high and low."
    override val sizes = listOf(SizeClass.WIDE)
    override val options = listOf(WeatherKit.unitsToggle, hourFormatToggle)

    override fun liveKey(scene: SceneInputs) =
        WeatherKit.key(scene, "${scene.use24h}|${scene.choice("units")}|${scene.now.minute / 15}")

    override fun LightKit.draw() {
        val (_, weather) = forecast() ?: return
        val now = now(weather)
        val start = now.toLocalDate().atStartOfDay()
        val end = start.plusDays(1)
        val day = weather.hourly.filter { !it.time.isBefore(start) && !it.time.isAfter(end) }
        if (day.firstOrNull()?.time != start || day.last().time != end) return notice("Today", "Forecast out of date", "Needs internet")
        val today = weather.daysFrom(s.now.toInstant()).first()
        val high = WeatherKit.deg(s, today.high)
        val low = WeatherKit.deg(s, today.low)
        label("Today", tail("Today", "High $high, low $low", "$high, $low"))

        val room = picture(LightKit.SMALL)
        hourAxis(start)
        if (room.height() < 40f) return
        val temperatureSize = min(type(32f), room.height() * 0.3f)
        val top = room.top + capHeight(temperatureSize) + 16f
        val bottom = room.bottom + 4f
        val lo = day.minOf { it.temperature }
        val hi = day.maxOf { it.temperature }
        val (floor, ceiling) = WeatherMath.niceRange(listOf(lo, hi))
        fun x(hour: Float) = LightKit.MARGIN + hour / (day.size - 1) * (right - LightKit.MARGIN)
        fun y(t: Float) = bottom - (t - floor) / (ceiling - floor) * (bottom - top)
        val points = day.mapIndexed { i, h -> PointF(x(i.toFloat()), y(h.temperature)) }
        val at = Duration.between(start, now).toMinutes() / 60f
        val before = floor(at).toInt().coerceAtMost(day.size - 2)
        val here = day[before].temperature + (day[before + 1].temperature - day[before].temperature) * (at - before)
        val nowX = x(at)
        val nowY = y(here)
        clip(under(points, h)) { glow(nowX, nowY + 16f, 190f, 0.75f, 1.3f, 0.8f) }
        stroke(curve(points), color = palette.line)
        clip(Path().apply { addRect(0f, 0f, nowX, h, Path.Direction.CW) }) {
            stroke(curve(points), LightKit.LINE_WIDTH, ramp(nowX - 190f, 0f, nowX, 0f, from = 0f))
        }
        head(nowX, nowY)
        // A fresh reading is what it is now; an old one is what the forecast said for now.
        val reading = WeatherKit.deg(s, if (WeatherKit.offline(s, weather)) here else weather.temperature)
        val half = width(reading, temperatureSize) / 2f
        val textX = nowX.coerceIn(LightKit.MARGIN + half, right - half)
        // The number clears the curve on both sides of the head.
        val crest = points.filter { it.x in textX - half - 10f..textX + half + 10f }.minOfOrNull { it.y } ?: nowY
        text(reading, textX, min(nowY, crest) - 16f, temperatureSize / s.k, half * 2f + 2f, align = Paint.Align.CENTER)
    }

    /** Hours of [start]'s day along the foot, as many of the quarter days as fit apart. */
    private fun LightKit.hourAxis(start: LocalDateTime) {
        val width = right - LightKit.MARGIN
        fun named(step: Int) = (0..24 step step).map { hour ->
            val time = start.plusHours(hour.toLong())
            if (s.use24h) "%02d".format(time.hour) else time.format(DateTimeFormatter.ofPattern("h a"))
        }
        val size = type(LightKit.SMALL)
        // Neighbours of an end label need half as much room again as the widest name.
        val names = listOf(6, 12).map(::named).firstOrNull { names ->
            names.maxOf { width(it, size, TextRole.SMALL) } * 1.5f + 8f <= width / (names.size - 1)
        } ?: return
        names.forEachIndexed { i, name ->
            val align = if (i == 0) Paint.Align.LEFT else if (i == names.lastIndex) Paint.Align.RIGHT else Paint.Align.CENTER
            val x = LightKit.MARGIN + i / names.lastIndex.toFloat() * width
            text(name, x, baseline, LightKit.SMALL, width(name, size, TextRole.SMALL) + 1f, soft, TextRole.SMALL, align)
        }
    }
}

/** A row per day: the sky, and low to high on the week's own scale. */
object WeekLight : ForecastDesign() {
    override val id = "weather.week_light"
    override val name = "This week"
    override val blurb = "The next days with their lows and highs on one scale."
    override val sizes = listOf(SizeClass.WIDE)
    override val options = listOf(WeatherKit.unitsToggle)

    private const val MOST_DAYS = 5
    private const val ROW = 36f

    override fun liveKey(scene: SceneInputs) = WeatherKit.key(scene, scene.choice("units"))

    override fun LightKit.draw() {
        val (city, weather) = forecast() ?: return
        val state = age(weather) ?: city.name
        val stateRoom = (right - LightKit.MARGIN) - width("This week", type(LightKit.SMALL), TextRole.SMALL) - 14f
        val shortened = TextFit.ellipsize(state, stateRoom) { width(it, type(LightKit.SMALL), TextRole.SMALL) }
        label("This week", shortened.takeIf { it != TextFit.ELLIPSIS && stateRoom > 0f })
        val room = picture(0f)
        room.bottom += 12f
        val ahead = weather.daysFrom(s.now.toInstant())
        val days = ahead.take((room.height() / ROW).toInt().coerceIn(1, min(MOST_DAYS, ahead.size)))
        val step = min(42f, room.height() / days.size)
        val size = min(type(LightKit.SMALL), step * 0.6f)
        val names = days.map { dateText(it.date, "EEE") }
        val lows = days.map { WeatherKit.deg(s, it.low) }
        val highs = days.map { WeatherKit.deg(s, it.high) }
        val nameWidth = names.maxOf { width(it, size, TextRole.STRONG) }
        val lowWidth = lows.maxOf { width(it, size, TextRole.SMALL) }
        val highWidth = highs.maxOf { width(it, size, TextRole.SMALL) }
        // A narrow tile gives up the icons first, then the lows.
        val iconX = LightKit.MARGIN + nameWidth + 40f
        val iconed = iconX + 34f + lowWidth + 10f + highWidth <= right
        val lowRight = if (iconed) iconX + 34f + lowWidth else LightKit.MARGIN + nameWidth + 10f + lowWidth
        val lowed = lowRight + 10f + highWidth <= right
        val from = lowRight + 24f
        val to = right - highWidth - 24f
        val min = days.minOf { it.low } - 1f
        val max = days.maxOf { it.high } + 1f
        fun x(t: Float) = from + (t - min) / (max - min) * (to - from)
        days.forEachIndexed { i, day ->
            val y = room.top + step * (i + 0.5f)
            val first = i == 0
            val base = y + capHeight(size, TextRole.SMALL) / 2f
            val role = if (first) TextRole.STRONG else TextRole.SMALL
            text(names[i], LightKit.MARGIN, base, size / s.k, nameWidth + 2f, if (first) ink else soft, role)
            if (iconed) icon(day, iconX, y, min(1f, step / 42f))
            if (lowed) text(lows[i], lowRight, base, size / s.k, lowWidth + 2f, soft, TextRole.SMALL, Paint.Align.RIGHT)
            text(highs[i], right, base, size / s.k, highWidth + 2f, align = Paint.Align.RIGHT, role = TextRole.SMALL)
            if (to - from < 30f) return@forEachIndexed
            line(from, y, to, y)
            val a = x(day.low)
            val b = x(day.high)
            c.drawLine(
                a, y, b, y,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    strokeWidth = LightKit.LINE_WIDTH
                    strokeCap = Paint.Cap.ROUND
                    shader = ramp(a, y, b, y, from = if (first) 0.3f else 0.2f, to = if (first) 1f else 0.72f)
                },
            )
            val temperature = weather.temperature
            if (first && !WeatherKit.offline(s, weather) && temperature in day.low..day.high) head(x(temperature), y, 6f, 60f)
        }
    }

    private fun LightKit.icon(day: DayForecast, x: Float, y: Float, k: Float) {
        val sky = WeatherMath.sky(day.code)
        if (sky == Sky.CLEAR) return dot(x, y, 9f * k)
        if (sky == Sky.PARTLY) dot(x + 6f * k, y - 5f * k, 7f * k)
        cloud(x - 2f * k, y + 1f * k, 0.28f * k)
        repeat(3) { i ->
            val dx = x + (-8f + i * 8f) * k
            when (sky) {
                Sky.RAIN, Sky.DRIZZLE -> line(dx, y + 13f * k, dx - 2f * k, y + 18f * k, 2f * k, tone.core)
                Sky.SNOW -> dot(dx - 1f * k, y + 16f * k, 1.8f * k)
                Sky.STORM -> if (i == 1) line(dx + 2f * k, y + 11f * k, dx - 3f * k, y + 19f * k, 2.6f * k, tone.head)
                Sky.FOG -> line(dx - 3f * k, y + 15f * k, dx + 2f * k, y + 15f * k, 2f * k, tone.core)
                Sky.CLEAR, Sky.PARTLY, Sky.CLOUDY -> Unit
            }
        }
    }
}

/** The wind as streaks: longer the harder it blows, running the way it goes. */
object WindLight : ForecastDesign() {
    override val id = "weather.wind_light"
    override val name = "Wind"
    override val blurb = "Wind speed, where it comes from and the gusts."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(WeatherKit.unitsToggle)

    /** Wind speed at which Beaufort's scale reaches hurricane force, and a streak the full width. */
    private const val HURRICANE_KMH = 118f

    private val directions = mapOf(
        "N" to "North", "NE" to "North-east", "E" to "East", "SE" to "South-east",
        "S" to "South", "SW" to "South-west", "W" to "West", "NW" to "North-west",
    )

    /** Height, share of the longest length and place along the line of each streak, as fractions. */
    private val streaks = listOf(
        Triple(-1f, 0.9f, 0.05f), Triple(-0.5f, 0.55f, 0.55f), Triple(0f, 1f, 0.3f), Triple(0.5f, 0.7f, 0.85f), Triple(1f, 0.42f, 0.4f),
    )

    override fun liveKey(scene: SceneInputs) = WeatherKit.key(scene, scene.choice("units"))

    override fun LightKit.draw() {
        val (_, weather) = forecast() ?: return
        val imperial = WeatherKit.fahrenheit(s)
        val (speed, unit) = WeatherMath.speed(weather.windKmh, imperial).split(" ")
        val gusts = WeatherMath.speed(weather.gustsKmh, imperial).substringBefore(' ')
        val from = WeatherMath.compass(weather.windDirection)
        label(name, age(weather) ?: directions.getValue(from))
        value(speed, unit, "gusts $gusts")
        val room = picture()
        if (room.height() < 30f) return
        val reach = min(56f, room.height() / 2f - 6f)
        val strength = sqrt((weather.windKmh / HURRICANE_KMH).coerceIn(0f, 1f))
        // The head leads: a wind from the west half of the compass runs rightwards.
        val rightwards = weather.windDirection % 360 >= 180
        streaks.forEachIndexed { i, (dy, share, place) ->
            val y = room.centerY() + dy * reach
            line(room.left, y, room.right, y, 1.4f)
            if (strength == 0f) return@forEachIndexed
            val length = room.width() * strength * share
            val start = place * (room.width() - length)
            val tail = if (rightwards) room.left + start else room.right - start
            val head = if (rightwards) tail + length else tail - length
            val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = LightKit.LINE_WIDTH
                strokeCap = Paint.Cap.ROUND
                shader = ramp(tail, y, head, y, from = 0f)
            }
            c.drawLine(tail, y, head, y, lit)
            if (i == 2) head(head, y, 5f, 56f)
        }
    }
}

/** The UV index on a dial, and until when it stays in its band. */
object UvLight : ForecastDesign() {
    override val id = "weather.uv_light"
    override val name = "UV index"
    override val blurb = "How strong the sun is now and until when."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(hourFormatToggle)

    /** The World Health Organization calls everything from 11 up extreme. */
    private const val TOP = 11

    override fun LightKit.draw() {
        val (_, weather) = forecast() ?: return
        val hours = weather.hoursFrom(s.now.toInstant())
        val uv = hours.first().uv
        val band = WeatherMath.uvLabel(uv)
        val change: HourForecast? = hours.firstOrNull { WeatherMath.uvLabel(it.uv) != band }
        label(name, age(weather))
        foot(listOf(band), change?.let { "until ${hourLabel(it.time)}" })
        dial("${uv.roundToInt()}", uv / TOP, TOP)
    }

    private fun LightKit.dial(number: String, q: Float, ticks: Int) {
        val room = picture(LightKit.SMALL)
        room.bottom += 8f
        // The dial spans from the top of its circle down to the ends of the arc.
        val r = min(88f, min((room.height() - 6f) / 1.45f, room.width() / 2f))
        if (r < 30f) return
        val x = midX
        val y = room.top + (room.height() - r * 1.45f) / 2f + r
        val start = 0.86f * LightKit.TAU / 2
        val sweep = 1.28f * LightKit.TAU / 2
        ring(x, y, r, q.coerceIn(0f, 1f), start = start, sweep = sweep)
        repeat(ticks + 1) {
            val a = start + sweep * it / ticks
            line(
                x + (r - 15f) * kotlin.math.cos(a), y + (r - 15f) * kotlin.math.sin(a),
                x + (r - 11f) * kotlin.math.cos(a), y + (r - 11f) * kotlin.math.sin(a), 2f, palette.mute,
            )
        }
        val size = min(type(LightKit.VALUE), r * 0.8f)
        text(number, x, y + capHeight(size) / 2f + 4f, size / s.k, r * 1.4f, align = Paint.Align.CENTER)
    }
}

/** A field of drops, as many lit as the air is humid. */
object HumidityLight : ForecastDesign() {
    override val id = "weather.humidity_light"
    override val name = "Humidity"
    override val blurb = "How humid it is and what the temperature feels like."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(WeatherKit.unitsToggle)

    override fun liveKey(scene: SceneInputs) = WeatherKit.key(scene, scene.choice("units"))

    /** Column and row of each drop; every other row is shifted half a step and one drop shorter. */
    private val drops = (0 until 5).flatMap { row -> (0 until 9 - row % 2).map { it to row } }

    /** The order drops light up in, scattered over the field. */
    private val order = drops.sortedBy { (column, row) -> (column * 5 + row * 3) % 10 }

    override fun LightKit.draw() {
        val (_, weather) = forecast() ?: return
        label(name, age(weather))
        value("${weather.humidity}", "%", "Feels ${WeatherKit.deg(s, weather.feelsLike)}")
        val room = picture()
        val k = min(1.15f, scaleIn(room, artHeight = 132f, artWidth = 244f))
        if (k < 0.3f) return
        val lit = order.take((drops.size * weather.humidity / 100f).roundToInt()).toSet()
        val left = midX - 4 * 29f * k
        val top = room.centerY() - 2 * 30f * k
        fun x(column: Int, row: Int) = left + (column * 29f + (row % 2) * 14.5f) * k
        fun y(row: Int) = top + row * 30f * k
        lit.forEach { (column, row) -> glow(x(column, row), y(row), 20f * k, 0.5f) }
        drops.forEach { drop ->
            val (column, row) = drop
            if (drop in lit) dot(x(column, row), y(row), 5.2f * k) else dot(x(column, row), y(row), 2f * k, palette.mute)
        }
    }
}
