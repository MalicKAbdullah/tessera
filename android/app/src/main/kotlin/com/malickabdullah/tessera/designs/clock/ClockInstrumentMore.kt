package com.malickabdullah.tessera.designs.clock

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.data.Astronomy
import com.malickabdullah.tessera.data.SunAltitude
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.designs.instrument.joined
import com.malickabdullah.tessera.designs.instrument.reading
import com.malickabdullah.tessera.designs.span
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.dateFormatToggle
import com.malickabdullah.tessera.engine.hourFormatToggle
import com.malickabdullah.tessera.engine.mix
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The angle of [turn] of a full circle, clockwise from twelve o'clock. */
private fun angle(turn: Float) = turn * InstrumentKit.TAU - InstrumentKit.TAU / 4

private fun hourTurn(t: ZonedDateTime) = (t.hour % 12 + t.minute / 60f) / 12f

/** A desk clock with a segment display, the minutes in the accent. */
object ClockLcdInstrument : InstrumentClock() {
    override val id = "clock.lcd_instrument"
    override val name = "Digital"
    override val blurb = "A segment display, hours over minutes."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.date, dateFormatToggle, Extra.nextAlarmOff, hourFormatToggle)

    override fun liveKey(scene: SceneInputs): String {
        val alarm = if (scene.flag(Extra.nextAlarmOff.key)) "|${scene.data.nextAlarm?.at}" else ""
        return "${super.liveKey(scene)}|${scene.use24h}$alarm"
    }

    /** Which of the segments (top, upper right, lower right, bottom, lower left, upper left, middle) each figure lights. */
    private val segments = listOf("1111110", "0110000", "1101101", "1111001", "0110011", "1011011", "1011111", "1110000", "1111111", "1111011")

    override fun InstrumentKit.clock() {
        val card = card()
        val screen = RectF(card.left + 8f, card.top + 8f, card.right - 8f, card.bottom - 8f)
        val glass = mix(palette.well, palette.face, if (palette.dark) 0.8f else 0.55f)
        flat(screen, glass, 22f)
        val dated = s.flag(Extra.date.key) && h >= 220f
        val rings = s.data.nextAlarm?.takeIf { s.flag(Extra.nextAlarmOff.key) && h >= 220f }
        // The line under the figures: the date, and the half of the day on a 12-hour clock.
        val under = listOfNotNull(
            if (dated) s.now.format(DateTimeFormatter.ofPattern(s.datePattern("EEE d MMM"))) else null,
            if (s.use24h) null else half(),
        ).joinToString("  ")
        val lines = listOfNotNull(under.ifEmpty { null }, rings?.let { "Alarm ${time(it.at.atZone(s.now.zone).toLocalTime())}" })
        val step = capHeight(type(28f)) + 16f
        val bottom = if (lines.isEmpty()) screen.bottom - 14f else screen.bottom - max(46f, capHeight(type(28f)) + 28f) - step * (lines.size - 1)
        val top = screen.top + 14f
        val hours = s.now.format(DateTimeFormatter.ofPattern(if (s.use24h) "HH" else "h")).padStart(2, ' ')
        val minutes = s.now.format(DateTimeFormatter.ofPattern("mm"))
        if (oneRow && w >= h * 1.4f) return line(hours, minutes, screen, glass)
        val gap = 14f
        val height = (bottom - top - gap) / 2f
        val width = min(height * 0.9f, (screen.width() - 68f) / 2f)
        listOf(hours to ink, minutes to accent).forEachIndexed { row, (figures, color) ->
            val y = top + row * (height + gap)
            figureShapes(midX, y + height / 2f, height) {
                figures.forEachIndexed { i, figure ->
                    val x = midX - width - 17f + i * (width + 34f)
                    digit(figure.digitToIntOrNull(), RectF(x, y, x + width, y + height), color, mix(glass, palette.ink, 0.05f))
                }
            }
        }
        lines.forEachIndexed { i, line ->
            text(line, midX, screen.bottom - 16f - step * (lines.size - 1 - i), 28f, screen.width() - 24f, soft, align = Paint.Align.CENTER)
        }
    }

    private fun InstrumentKit.half() = s.now.format(DateTimeFormatter.ofPattern("a"))

    /** One row: hours and minutes side by side round a colon. */
    private fun InstrumentKit.line(hours: String, minutes: String, screen: RectF, glass: Int) {
        val aside = if (s.use24h) 0f else 52f
        val gap = 20f
        val colon = 34f
        val height = min(screen.height() - 28f, 150f)
        val width = min(height * 0.56f, (screen.width() - aside - 32f - 2 * gap - colon) / 4f)
        val centre = screen.centerX() - aside / 2f
        val off = mix(glass, palette.ink, 0.05f)
        figureShapes(centre, midY, height) {
            var x = centre - (4 * width + 2 * gap + colon) / 2f
            for ((figures, color) in listOf(hours to ink, minutes to accent)) {
                for (figure in figures) {
                    digit(figure.digitToIntOrNull(), RectF(x, midY - height / 2f, x + width, midY + height / 2f), color, off)
                    x += width + gap
                }
                x += colon - gap
            }
            for (side in listOf(-1, 1)) dot(centre, midY + side * height * 0.18f, 6f, ink)
        }
        if (!s.use24h) text(half(), screen.right - 14f, midY - height / 2f + 18f, 22f, aside - 4f, soft, align = Paint.Align.RIGHT)
    }

    /** One figure in [r]; [value] null leaves every segment unlit. */
    private fun InstrumentKit.digit(value: Int?, r: RectF, color: Int, off: Int) {
        val half = min(r.width(), r.height() * 0.72f) * 0.1f
        val middle = r.centerY()
        val lines = listOf(
            floatArrayOf(r.left, r.top, r.right, r.top),
            floatArrayOf(r.right, r.top, r.right, middle),
            floatArrayOf(r.right, middle, r.right, r.bottom),
            floatArrayOf(r.left, r.bottom, r.right, r.bottom),
            floatArrayOf(r.left, middle, r.left, r.bottom),
            floatArrayOf(r.left, r.top, r.left, middle),
            floatArrayOf(r.left, middle, r.right, middle),
        )
        lines.forEachIndexed { i, (x0, y0, x1, y1) ->
            val lit = value != null && segments[value][i] == '1'
            // A bar with pointed ends, so neighbours meet on a diagonal.
            val bar = Path().apply {
                if (y0 == y1) {
                    moveTo(x0 + 2f, y0)
                    lineTo(x0 + 2f + half, y0 - half)
                    lineTo(x1 - 2f - half, y0 - half)
                    lineTo(x1 - 2f, y0)
                    lineTo(x1 - 2f - half, y0 + half)
                    lineTo(x0 + 2f + half, y0 + half)
                } else {
                    moveTo(x0, y0 + 2f)
                    lineTo(x0 + half, y0 + 2f + half)
                    lineTo(x0 + half, y1 - 2f - half)
                    lineTo(x0, y1 - 2f)
                    lineTo(x0 - half, y1 - 2f - half)
                    lineTo(x0 - half, y0 + 2f + half)
                }
                close()
            }
            path(bar, if (lit) color else off)
        }
    }
}

/** A slide rule: hours and minutes run past one fixed cursor that reads them. */
object ClockRulerInstrument : InstrumentClock() {
    override val id = "clock.ruler_instrument"
    override val name = "Slide rule"
    override val blurb = "The hour and the minute, read under one cursor."
    override val sizes = listOf(SizeClass.WIDE)
    override val options = listOf(hourFormatToggle)

    override fun liveKey(scene: SceneInputs) = "${super.liveKey(scene)}|${scene.use24h}"

    override fun InstrumentKit.clock() {
        val edge = InstrumentKit.EDGE
        val gap = 14f
        val height = (h - 2 * edge - gap) / 2f
        val top = RectF(edge, edge, w - edge, edge + height)
        val bottom = RectF(edge, top.bottom + gap, w - edge, h - edge)
        val window = min(160f, w * 0.34f)
        strip(top, window, s.now.hour + s.now.minute / 60f, 130f, 4) { n -> "${if (s.use24h) Math.floorMod(n, 24) else Math.floorMod(n - 1, 12) + 1}" }
        strip(bottom, window, s.now.minute / 5f, 130f, 5) { n -> (Math.floorMod(n, 12) * 5).toString().padStart(2, '0') }
        // The cursor: one frame over both strips, its figures the time.
        val cursor = RectF(midX - window / 2f, top.top - 6f, midX + window / 2f, bottom.bottom + 6f)
        face(cursor, accent)
        val shown = listOf(s.now.format(DateTimeFormatter.ofPattern(if (s.use24h) "HH" else "h")), s.now.format(DateTimeFormatter.ofPattern("mm")))
        val size = fit("00", 120f, window - 24f, step = 100, maxCap = height * 0.62f)
        listOf(top, bottom).zip(shown).forEach { (strip, figures) ->
            mid(figures, midX, strip.centerY(), size / s.k, window - 16f, onAccent, step = 100, role = TextRole.FIGURE)
        }
    }

    /** A paper strip showing [value] at the middle, [step] units apart per numbered mark with [parts] spaces between. */
    private fun InstrumentKit.strip(r: RectF, window: Float, value: Float, step: Float, parts: Int, label: (Int) -> String) {
        face(r)
        c.save()
        c.clipRect(r.left + 10f, r.top, r.right - 10f, r.bottom)
        val from = floor((value - w / 2f / step) * parts).toInt()
        val to = floor((value + w / 2f / step) * parts).toInt() + 1
        for (mark in from..to) {
            val x = midX + (mark.toFloat() / parts - value) * step
            val major = Math.floorMod(mark, parts) == 0
            line(x, r.top + 10f, x, r.top + if (major) 36f else 24f, if (major) 3.6f else 1.8f, if (major) ink else palette.mute)
            if (major) {
                val figure = label(mark / parts)
                val reach = width(figure, fit(figure, type(38f), step - 14f, maxCap = r.height() * 0.3f)) / 2f
                // A figure is printed only where the whole of it shows: clear of the ends and of the cursor.
                if (x - reach > r.left + 12f && x + reach < r.right - 12f && abs(x - midX) - reach > window / 2f + 8f) {
                    mid(figure, x, r.bottom - r.height() * 0.3f, 38f, step - 14f, maxCap = r.height() * 0.3f)
                }
            }
        }
        c.restore()
    }
}

/** One turn a day: noon at the top, daylight marked round the rim, the time at the hub. */
object ClockDayInstrument : InstrumentClock() {
    override val id = "clock.day_instrument"
    override val name = "Day dial"
    override val blurb = "The whole day in one turn, with your city's daylight."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.daylight, hourFormatToggle)

    override fun liveKey(scene: SceneInputs): String {
        val place = if (scene.flag(Extra.daylight.key)) scene.data.skyPlace else null
        return "${super.liveKey(scene)}|${scene.use24h}|${place?.latitude}|${place?.longitude}"
    }

    override fun InstrumentKit.clock() {
        val r = min(w, h) / 2f - InstrumentKit.EDGE
        disc(midX, midY, r)
        // Midnight at the bottom, noon at the top.
        fun at(hour: Float) = angle(hour / 24f + 0.5f)
        scale(midX, midY, r - 8f, at(0f), InstrumentKit.TAU, 96, 4)
        s.data.skyPlace?.takeIf { s.flag(Extra.daylight.key) }?.let { place ->
            val day = Astronomy.sunDay(s.now.toLocalDate(), place.latitude, place.longitude)
            val rise = day.sunrise?.atZone(s.now.zone)
            val set = day.sunset?.atZone(s.now.zone)
            if (rise != null && set != null) {
                val length = Duration.between(rise, set).toMinutes() / 60f
                arc(midX, midY, r - 34f, at(rise.hour + rise.minute / 60f), InstrumentKit.TAU * length / 24f, 12f, accent)
                // The hand is printed in ink so it stays apart from the daylight it crosses.
            }
        }
        val hub = r * 0.48f
        val now = at(s.now.hour + s.now.minute / 60f)
        // The hours stand between the daylight and the hub, once there is room for them.
        val rim = r - 42f
        val room = rim - hub - 6f
        if (room >= 18f) {
            val size = fit("18", type(InstrumentKit.NUMERAL), room)
            val out = (hub + rim) / 2f
            for (hour in listOf(0, 6, 12, 18)) {
                val a = at(hour.toFloat())
                // The hour the hand would run through is left out; the hand points at its mark.
                if (cos(a - now) > 0f && out * abs(sin(a - now)) < room / 2f + 7f) continue
                mid("$hour", midX + out * cos(a), midY + out * sin(a), size / s.k, room, soft)
            }
        }
        disc(midX, midY, hub, palette.solid)
        line(midX + (hub + 4f) * cos(now), midY + (hub + 4f) * sin(now), midX + (r - 12f) * cos(now), midY + (r - 12f) * sin(now), 9f, ink)
        mid(s.now.format(DateTimeFormatter.ofPattern(if (s.use24h) "HH:mm" else "h:mm")), midX, midY, 50f, hub * 1.74f, palette.onSolid, step = 100, role = TextRole.FIGURE)
    }
}

/** Three small dials, pale while the city's sun is up and dark at night. */
object ClockWorldInstrument : InstrumentClock() {
    override val id = "clock.world_instrument"
    override val name = "World clocks"
    override val blurb = "Three cities on three dials, dark where it is night."
    override val sizes = listOf(SizeClass.WIDE)

    private val choices = worldPlaces.map { it.zone to it.name }
    override val options = listOf(
        Extra.figures,
        Extra.difference,
        hourFormatToggle,
        Toggle.Choice("first", "First city", choices, "Europe/Istanbul"),
        Toggle.Choice("second", "Second city", choices, "Europe/London"),
        Toggle.Choice("third", "Third city", choices, "Asia/Tokyo"),
    )

    private fun chosen(s: SceneInputs) = listOf("first", "second", "third").map { key -> worldPlaces.first { it.zone == s.choice(key) } }

    override fun liveKey(scene: SceneInputs) = "${super.liveKey(scene)}|${scene.use24h}"

    override fun InstrumentKit.clock() {
        val card = card()
        // Too narrow for three dials: the cities are listed with their times.
        if (w < 320f) {
            val line = (card.height() - 16f) / 3f
            chosen(s).forEachIndexed { i, city ->
                val y = card.top + 8f + line * (i + 0.5f)
                val used = width(time(s.now.withZoneSameInstant(ZoneId.of(city.zone)).toLocalTime()), fit("00:00", type(38f), card.width() * 0.5f, step = 100), 100)
                mid(city.name, card.left + 14f, y, 27f, card.width() - used - 40f, soft, align = Paint.Align.LEFT)
                mid(time(s.now.withZoneSameInstant(ZoneId.of(city.zone)).toLocalTime()), card.right - 14f, y, 38f, card.width() * 0.5f, step = 100, align = Paint.Align.RIGHT)
            }
            return
        }
        if (oneRow) {
            // Too low for the dials: the times stand alone over their cities.
            val width = card.width() / 3f
            chosen(s).forEachIndexed { i, city ->
                val left = card.left + i * width
                reading(
                    time(s.now.withZoneSameInstant(ZoneId.of(city.zone)).toLocalTime()), city.name,
                    room = RectF(left, card.top, left + width, card.bottom), size = 80f,
                )
            }
            return
        }
        val figured = s.flag(Extra.figures.key)
        val apart = s.flag(Extra.difference.key)
        val column = card.width() / 3f
        val room = column - 16f
        var base = card.bottom - 16f
        val offsetBase = base
        if (apart) base -= 30f
        val nameBase = base
        base -= 34f
        val timeBase = base
        if (figured) base -= capHeight(type(40f), 100) + 14f
        val r = min(column / 2f - 16f, (base - card.top - 14f) / 2f)
        val y = (card.top + 6f + base) / 2f
        chosen(s).forEachIndexed { i, city ->
            val x = card.left + column * (i + 0.5f)
            val local = s.now.withZoneSameInstant(ZoneId.of(city.zone))
            if (r >= 24f) dial(city, local, x, y, r)
            if (figured) text(time(local.toLocalTime()), x, timeBase, 40f, room, step = 100, align = Paint.Align.CENTER)
            text(city.name, x, nameBase, 27f, room, align = Paint.Align.CENTER)
            if (apart) text(difference(local), x, offsetBase, 22f, room, soft, align = Paint.Align.CENTER)
        }
    }

    /** How far a city's clock is from the phone's. */
    private fun InstrumentKit.difference(local: ZonedDateTime): String {
        val minutes = (local.offset.totalSeconds - s.now.offset.totalSeconds) / 60
        if (minutes == 0) return "Same time"
        val hours = abs(minutes) / 60
        val rest = abs(minutes) % 60
        val span = if (rest == 0) "$hours h" else "$hours:${rest.toString().padStart(2, '0')} h"
        return "$span ${if (minutes > 0) "ahead" else "behind"}"
    }

    private fun InstrumentKit.dial(city: WorldPlace, local: ZonedDateTime, x: Float, y: Float, r: Float) {
        val day = Astronomy.sunPosition(s.now.toInstant(), city.latitude, city.longitude).altitude > SunAltitude.HORIZON
        val paper = if (day) knobColor else (if (palette.dark) 0xFF0C0B0A.toInt() else palette.solid)
        val print = if (day) 0xFF23211D.toInt() else palette.onSolid
        disc(x, y, r, paper)
        repeat(12) {
            val a = angle(it / 12f)
            val from = r - if (it % 3 == 0) 16f else 10f
            line(x + from * cos(a), y + from * sin(a), x + (r - 5f) * cos(a), y + (r - 5f) * sin(a), if (it % 3 == 0) 3.6f else 1.8f, print)
        }
        needle(x, y, angle(hourTurn(local)), r * 0.5f, 10f, print)
        needle(x, y, angle(local.minute / 60f), r * 0.74f, 8f, print)
        dot(x, y, 8f, accent)
    }
}

/** A twin-bell alarm clock showing when it will ring. */
object ClockAlarmInstrument : InstrumentClock() {
    override val id = "clock.alarm_instrument"
    override val name = "Alarm"
    override val blurb = "When your next alarm rings, and how long is left."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.weekday, Extra.timeLeft, hourFormatToggle)
    override val signals = setOf(Signal.ALARM)

    private fun minutesLeft(s: SceneInputs): Long? =
        s.data.nextAlarm?.let { (Duration.between(s.now.toInstant(), it.at).seconds + 59) / 60 }?.takeIf { it >= 0 }

    override fun liveKey(scene: SceneInputs): String {
        val counting = if (scene.flag(Extra.timeLeft.key)) minutesLeft(scene) else null
        return "${scene.now.toLocalDate()}|${scene.data.nextAlarm?.at}|$counting|${scene.use24h}|${scene.data.exactAlarms}"
    }

    override fun InstrumentKit.clock() {
        val minutes = minutesLeft(s)
        val at = s.data.nextAlarm?.takeIf { minutes != null }?.at?.atZone(s.now.zone)
        val size = min(w, h)
        val x = midX
        val y = midY + size * 0.035f
        val r = size * 0.355f
        val bell = if (at == null) palette.well else accent
        val weekday = if (at != null && s.flag(Extra.weekday.key)) at.format(DateTimeFormatter.ofPattern("EEEE")) else null
        val left = if (at != null && s.flag(Extra.timeLeft.key)) "in ${span(checkNotNull(minutes))}" else null
        if (oneRow) return if (at == null) reading("No alarm", color = soft) else reading(time(at.toLocalTime()), joined(weekday, left))
        // Legs, then the bells and the hammer between them, then the case over their roots.
        for (side in listOf(-1, 1)) line(x + side * r * 0.62f, y + r * 0.75f, x + side * r * 0.86f, y + r * 1.14f, 16f, palette.mute)
        for (side in listOf(-1, 1)) {
            val a = angle(side * 0.115f)
            val bx = x + r * 1.04f * cos(a)
            val by = y + r * 1.04f * sin(a)
            val br = r * 0.36f
            val dome = Path().apply {
                addArc(RectF(bx - br, by - br, bx + br, by + br), 180f + side * 41f, 180f)
                close()
            }
            path(dome, bell)
        }
        line(x, y - r, x, y - r * 1.2f, 8f, palette.mute)
        dot(x, y - r * 1.22f, 9f, palette.mute)
        disc(x, y, r, palette.solid)
        disc(x, y, r - 13f)
        val room = (r - 20f) * 1.8f
        if (at == null) {
            mid("No alarm", x, y, 34f, room, soft)
            return
        }
        mid(time(at.toLocalTime()), x, y, 62f, room, step = 100, role = TextRole.FIGURE)
        if (weekday != null) mid(weekday, x, y - r * 0.42f, 24f, room * 0.8f, soft)
        if (left != null) mid(left, x, y + r * 0.42f, 24f, room * 0.8f, soft)
    }
}

/** A station clock: bold bars for hours, no figures, the date in a window. */
object ClockStationInstrument : InstrumentClock() {
    override val id = "clock.station_instrument"
    override val name = "Station clock"
    override val blurb = "Bold bars and hands, the date in a window."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.date)

    override fun InstrumentKit.clock() {
        val r = min(w, h) / 2f - InstrumentKit.EDGE
        disc(midX, midY, r)
        repeat(60) {
            val a = angle(it / 60f)
            val hour = it % 5 == 0
            val from = r - if (hour) 40f else 22f
            line(
                midX + from * cos(a), midY + from * sin(a), midX + (r - 12f) * cos(a), midY + (r - 12f) * sin(a),
                if (hour) 11f else 2.4f, if (hour) ink else palette.mute, Paint.Cap.BUTT,
            )
        }
        if (s.flag(Extra.date.key) && r >= 90f) {
            val window = RectF(midX + r * 0.26f, midY - 20f, midX + r * 0.62f, midY + 20f)
            flat(window, accent, 9f)
            mid("${s.now.dayOfMonth}", window.centerX(), midY, 28f, window.width() - 6f, onAccent, step = 100)
        }
        fun hand(turn: Float, length: Float, width: Float) {
            val a = angle(turn)
            line(midX - 22f * cos(a), midY - 22f * sin(a), midX + length * cos(a), midY + length * sin(a), width, ink, Paint.Cap.BUTT)
        }
        hand(hourTurn(s.now), r * 0.54f, 20f)
        hand(s.now.minute / 60f, r - 20f, 13f)
        pivot(midX, midY)
    }
}

/** The time spelled out by the letters that light up. */
object ClockWordsInstrument : InstrumentClock() {
    override val id = "clock.words_instrument"
    override val name = "Word clock"
    override val blurb = "The time in words, with a dot for each minute past them."
    override val sizes = listOf(SizeClass.SMALL)

    override fun InstrumentKit.clock() {
        val panel = RectF(InstrumentKit.EDGE, InstrumentKit.EDGE, w - InstrumentKit.EDGE, h - InstrumentKit.EDGE)
        face(panel, palette.solid)
        val words = WordGrid.words(s.now.hour, s.now.minute)
        // Too small for the grid's letters to be read: the lit words alone.
        if (min(w, h) < 250f) {
            val spoken = words.drop(2).joinToString(" ") { it.text }
            paragraph(spoken, RectF(panel.left + 12f, panel.top + 10f, panel.right - 12f, panel.bottom - 10f), 60f, palette.onSolid, step = 100, align = Paint.Align.CENTER, role = TextRole.FIGURE)
            return
        }
        val step = (panel.width() - 32f) / WordGrid.rows.first().length
        val line = (panel.height() - 50f) / WordGrid.rows.size
        val size = fit("W", 40f, step - 2f, step = 100, maxCap = min(line * 0.64f, step * 0.86f))
        val unlit = mix(palette.solid, palette.onSolid, 0.2f)
        WordGrid.rows.forEachIndexed { row, letters ->
            val y = panel.top + 18f + line * (row + 0.5f)
            letters.forEachIndexed { column, letter ->
                val lit = words.any { it.row == row && column >= it.column && column < it.column + it.length }
                mid("$letter", panel.left + 16f + step * (column + 0.5f), y, size / s.k, step, if (lit) accent else unlit, step = 100, role = if (lit) TextRole.WORDS else TextRole.TEXTURE)
            }
        }
        repeat(4) { dot(midX + (it - 1.5f) * 22f, panel.bottom - 20f, 5.5f, if (it < s.now.minute % 5) accent else unlit) }
    }
}
