package com.malickabdullah.tessera.designs.calendar

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.data.CalendarEvent
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.designs.span
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Cadence
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.hourFormatToggle
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private fun firstDayOfWeek() = WeekFields.of(Locale.getDefault()).firstDayOfWeek

/** The month on a wall calendar, today ringed in the accent. */
object CalendarWallInstrument : InstrumentDesign() {
    override val id = "calendar.wall_instrument"
    override val category = Category.CALENDAR
    override val name = "Wall calendar"
    override val blurb = "The whole month, with today marked."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.month, Extra.weekday)

    override fun liveKey(scene: SceneInputs) = "${scene.now.toLocalDate()}"

    override fun InstrumentKit.draw() {
        val card = card()
        val today = s.now.toLocalDate()
        var top = card.top + 14f
        // Too narrow for seven columns: the day of the month alone.
        if (w < 280f) {
            mid("${today.dayOfMonth}", midX, midY + 14f, 120f, card.width() - 24f, step = 200, role = TextRole.FIGURE)
            text(today.format(DateTimeFormatter.ofPattern("MMMM")), midX, card.top + 36f, 28f, card.width() - 20f, soft, align = Paint.Align.CENTER)
            return
        }
        if (s.flag(Extra.month.key)) {
            text(today.format(DateTimeFormatter.ofPattern("MMMM")), midX, top + 28f, 32f, card.width() - 30f, step = 100, align = Paint.Align.CENTER)
            top += 42f
        }
        val first = firstDayOfWeek()
        val step = (card.width() - 16f) / 7f
        fun x(column: Int) = card.left + 8f + step * (column + 0.5f)
        if (s.flag(Extra.weekday.key)) {
            CalendarMath.weekdays(first).forEachIndexed { i, day ->
                mid(day.getDisplayName(TextStyle.NARROW, Locale.getDefault()), x(i), top + 12f, 19f, step, soft)
            }
            top += 26f
        }
        // A low tile shows the week that holds today.
        val weeks = CalendarMath.monthGrid(YearMonth.from(today), first).filter { h >= 250f || today in it }
        val line = (card.bottom - 10f - top) / weeks.size
        weeks.forEachIndexed { row, week ->
            week.forEachIndexed { column, date ->
                if (date != null) {
                    val y = top + line * (row + 0.5f)
                    if (date == today) disc(x(column), y, min(step, line) * 0.55f, accent)
                    val color = if (date == today) onAccent else if (date.isBefore(today)) soft else ink
                    mid("${date.dayOfMonth}", x(column), y, 23f, step - 4f, color, step = if (date == today) 200 else 0, maxCap = line * 0.62f)
                }
            }
        }
    }
}

/** Widgets that read the calendar: without access they say so. */
abstract class InstrumentEvents : InstrumentDesign() {
    final override val category = Category.CALENDAR
    final override val signals = setOf(Signal.CALENDAR)
    final override val access = Access.CALENDAR

    final override fun InstrumentKit.draw() {
        if (!s.data.calendar.granted) return notice(name, "Calendar is not connected", "Tap to connect")
        events()
    }

    protected abstract fun InstrumentKit.events()

    protected fun InstrumentKit.clock(at: Instant): String = time(at.atZone(s.now.zone).toLocalTime())

    /** "Today", "Tomorrow", the weekday within a week, else the date. */
    protected fun InstrumentKit.day(date: LocalDate): String = when (date) {
        s.now.toLocalDate() -> "Today"
        s.now.toLocalDate().plusDays(1) -> "Tomorrow"
        else -> date.format(DateTimeFormatter.ofPattern(if (date.isBefore(s.now.toLocalDate().plusDays(7))) "EEEE" else "d MMM"))
    }
}

/** The week as a planner board: a strip pinned for every event of a day. */
object CalendarBoardInstrument : InstrumentEvents() {
    override val id = "calendar.board_instrument"
    override val name = "Week board"
    override val blurb = "This week with its events marked, and the next ones named."
    override val sizes = listOf(SizeClass.WIDE)
    override val options = listOf(Extra.month, Extra.eventNames, hourFormatToggle)

    /** The events still to come today and tomorrow, or else the next one there is. */
    private fun named(scene: SceneInputs): List<CalendarEvent> {
        val today = scene.now.toLocalDate()
        val ahead = CalendarMath.upcoming(scene.data.calendar.events, scene.now.toInstant())
        val soon = ahead.filter { !CalendarMath.dayOf(it, scene.now.zone, today).isAfter(today.plusDays(1)) }
        return soon.ifEmpty { listOfNotNull(ahead.firstOrNull()) }
    }

    override fun liveKey(scene: SceneInputs): String {
        val listed = if (scene.flag(Extra.eventNames.key)) named(scene).map { it.begin } else emptyList()
        return "${scene.now.toLocalDate()}|${scene.data.calendar.fingerprint}|$listed|${scene.use24h}"
    }

    override fun InstrumentKit.events() {
        val card = card()
        val today = s.now.toLocalDate()
        val days = CalendarMath.eventDays(s.data.calendar.events, s.now.zone)
        var top = card.top + 10f
        if (s.flag(Extra.month.key)) {
            text(today.format(DateTimeFormatter.ofPattern("MMMM")), card.left + 22f, top + 26f, 28f, card.width() - 44f, step = 100)
            top += 34f
        }
        // A low tile has room for the days alone.
        val listed = h >= 250f && s.flag(Extra.eventNames.key)
        // Room for strips or not, the day's events are at least dots under its number.
        val dotted = listed || oneRow
        val bottom = if (listed) top + 98f else card.bottom - 10f
        // A narrow tile shows today and the two days after it.
        val shownDays = if (w < 320f) List(3) { today.plusDays(it.toLong()) } else CalendarMath.week(today, firstDayOfWeek())
        val step = (card.width() - 16f) / shownDays.size
        shownDays.forEachIndexed { i, date ->
            val x = card.left + 8f + step * (i + 0.5f)
            val now = date == today
            if (now) flat(RectF(x - step / 2f + 4f, top, x + step / 2f - 4f, bottom), palette.well, 18f)
            text(date.dayOfWeek.getDisplayName(if (step < 60f) TextStyle.NARROW else TextStyle.SHORT, Locale.getDefault()), x, top + 26f, 23f, step - 10f, if (now) ink else soft, align = Paint.Align.CENTER)
            text("${date.dayOfMonth}", x, top + 70f, 42f, step - 12f, step = 100, align = Paint.Align.CENTER)
            val count = days[date].orEmpty().size
            if (dotted) {
                // Up to three dots: how many there are beyond that is for the list or a taller tile.
                val dots = min(count, 3)
                repeat(dots) { dot(x + (it - (dots - 1) / 2f) * 14f, top + 86f, 5f, accent) }
            } else {
                val from = top + 90f
                val fits = max(0, ((bottom - 8f - from) / 24f).toInt())
                // The last place says how many more there are.
                val strips = if (count <= fits) count else max(0, fits - 1)
                repeat(strips) { n -> flat(RectF(x - step / 2f + 14f, from + n * 24f, x + step / 2f - 14f, from + n * 24f + 16f), accent, 7f) }
                if (count > strips) text("+${count - strips}", x, from + strips * 24f + 17f, 21f, step - 10f, soft, align = Paint.Align.CENTER)
            }
        }
        if (!listed) return
        val from = bottom + 8f
        val room = card.bottom - 8f - from
        val events = named(s)
        if (events.isEmpty()) {
            mid("No events in the next two weeks", card.left + 22f, from + room / 2f, 30f, card.width() - 44f, soft, align = Paint.Align.LEFT)
            return
        }
        val shown = events.take(max(1, (room / 40f).toInt()))
        val line = min(52f, room / shown.size)
        shown.forEachIndexed { i, event ->
            val y = from + (room - line * shown.size) / 2f + line * (i + 0.5f)
            val date = CalendarMath.dayOf(event, s.now.zone, today)
            val hour = if (event.allDay) "All day" else clock(event.begin)
            val stamp = if (date == today) hour else "${day(date)} $hour"
            flat(RectF(card.left + 20f, y - 14f, card.left + 28f, y + 14f), accent, 4f)
            val size = fit(stamp, type(30f), card.width() * 0.5f, step = 100)
            val used = width(stamp, size, 100)
            mid(stamp, card.left + 40f, y, 30f, card.width() * 0.5f, step = 100, align = Paint.Align.LEFT)
            text(event.title, card.left + 56f + used, y + capHeight(type(30f)) / 2f, 30f, card.width() - 76f - used, keep = 0.8f, role = TextRole.NAME)
        }
    }
}

/** The next event as a ticket: its time on the stub, its title on the rest. */
object CalendarTicketInstrument : InstrumentEvents() {
    override val id = "calendar.ticket_instrument"
    override val name = "Next ticket"
    override val blurb = "What is next, when, and how long until it starts."
    override val sizes = listOf(SizeClass.WIDE, SizeClass.SMALL)
    override val cadence = Cadence.MINUTE
    override val options = listOf(Extra.place, Extra.timeLeft, hourFormatToggle)

    /** How long before the start the minutes are counted. */
    private const val LEAD_MINUTES = 60

    override fun liveKey(scene: SceneInputs): String {
        val now = scene.now.toInstant()
        val next = CalendarMath.nextTimed(scene.data.calendar.events, now)
        val counting = next != null && scene.flag(Extra.timeLeft.key) && Duration.between(now, next.begin).toMinutes() < LEAD_MINUTES
        return "${scene.now.toLocalDate()}|${scene.data.calendar.fingerprint}|${next?.begin}|${if (counting) now.epochSecond / 60 else ""}|${scene.use24h}"
    }

    private fun InstrumentKit.countdown(event: CalendarEvent): String? {
        if (!s.flag(Extra.timeLeft.key)) return null
        val now = s.now.toInstant()
        if (!event.begin.isAfter(now)) return "${span((Duration.between(now, event.end).seconds + 59) / 60)} left"
        val until = (Duration.between(now, event.begin).seconds + 59) / 60
        return if (until < LEAD_MINUTES) "In ${span(until)}" else null
    }

    override fun InstrumentKit.events() {
        val event = CalendarMath.nextTimed(s.data.calendar.events, s.now.toInstant())
            ?: return notice(name, "No events in the next two weeks", "Tap to change")
        val date = CalendarMath.dayOf(event, s.now.zone, s.now.toLocalDate())
        val ticket = card()
        val where = event.location.takeIf { it.isNotEmpty() && s.flag(Extra.place.key) }
        val counting = countdown(event)
        if (h < 220f) {
            val room = ticket.width() - 36f
            mid(clock(event.begin), midX, ticket.top + ticket.height() * 0.34f, 62f, room, accentPrint, step = 200, role = TextRole.FIGURE)
            text(event.title, midX, ticket.bottom - 20f, 34f, room, step = 100, align = Paint.Align.CENTER, keep = 0.8f, role = TextRole.NAME)
        } else if (w >= h * 1.4f) {
            val tear = ticket.left + ticket.width() * 0.34f
            perforation(tear, ticket.top, tear, ticket.bottom)
            val stub = tear - ticket.left - 28f
            val x = (ticket.left + tear) / 2f
            mid(clock(event.begin), x, ticket.centerY(), 62f, stub, accentPrint, step = 200, role = TextRole.FIGURE)
            text(day(date), x, ticket.centerY() - 56f, 28f, stub, soft, align = Paint.Align.CENTER)
            text("to ${clock(event.end)}", x, ticket.centerY() + 70f, 28f, stub, soft, align = Paint.Align.CENTER)
            val from = tear + 28f
            val room = ticket.right - 22f - from
            var bottom = ticket.bottom - 22f
            if (where != null) {
                text(where, from, bottom, 26f, room, soft, role = TextRole.NAME)
                bottom -= 42f
            }
            if (counting != null) {
                text(counting, from, bottom, 32f, room, step = 100)
                bottom -= 46f
            }
            paragraph(event.title, RectF(from, ticket.top + 22f, ticket.right - 22f, bottom), 52f, step = 100, role = TextRole.NAME)
        } else {
            val tear = ticket.top + ticket.height() * 0.4f
            perforation(ticket.left, tear, ticket.right, tear)
            val room = ticket.width() - 32f
            mid(clock(event.begin), midX, (ticket.top + tear) / 2f, 70f, room, accentPrint, step = 200, maxCap = (tear - ticket.top) * 0.55f, role = TextRole.FIGURE)
            text(counting ?: day(date), midX, ticket.bottom - 18f, 27f, room, soft, align = Paint.Align.CENTER)
            paragraph(event.title, RectF(ticket.left + 16f, tear + 12f, ticket.right - 16f, ticket.bottom - 52f), 36f, step = 100, align = Paint.Align.CENTER, role = TextRole.NAME)
        }
    }

    /** The row of holes a stub tears along, with a notch in the edge at each end. */
    private fun InstrumentKit.perforation(x0: Float, y0: Float, x1: Float, y1: Float) {
        dot(x0, y0, 16f, palette.tileBottom)
        dot(x1, y1, 16f, palette.tileBottom)
        val length = max(x1 - x0, y1 - y0)
        val count = max(1, ((length - 48f) / 18f).toInt())
        repeat(count + 1) {
            val t = (24f + it * (length - 48f) / count) / length
            dot(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, 3.4f, palette.mute)
        }
    }
}

/** Today's events laid along a day ruler, with a hairline at now. */
object CalendarRulerInstrument : InstrumentEvents() {
    override val id = "calendar.ruler_instrument"
    override val name = "Day ruler"
    override val blurb = "Today's events along the hours, and what comes next."
    override val sizes = listOf(SizeClass.WIDE)
    override val options = listOf(Extra.nextEvent, hourFormatToggle)

    /** The hairline moves once per this many minutes, which is a little over its own width. */
    private const val STEP_MINUTES = 5

    override fun liveKey(scene: SceneInputs) =
        "${scene.now.toLocalDate()}|${scene.data.calendar.fingerprint}|${scene.now.toEpochSecond() / (STEP_MINUTES * 60)}|${scene.use24h}"

    override fun InstrumentKit.events() {
        val today = s.now.toLocalDate()
        val now = s.now.toInstant()
        fun hourOf(at: Instant) = at.atZone(s.now.zone).let { it.hour + it.minute / 60f }
        fun endOf(event: CalendarEvent) = if (event.end.atZone(s.now.zone).toLocalDate() != today) 24f else hourOf(event.end)
        val timed = s.data.calendar.events.filter { !it.allDay && it.begin.atZone(s.now.zone).toLocalDate() == today }
        val card = card()
        val listed = s.flag(Extra.nextEvent.key)
        val bottom = card.bottom - if (!listed) 14f else if (oneRow) 50f else 74f
        // The ruler shows the waking day, and stretches to whatever lies outside it.
        val from = minOf(7, s.now.hour, timed.minOfOrNull { hourOf(it.begin).toInt() } ?: 7)
        val to = maxOf(21, s.now.hour + 1, timed.maxOfOrNull { kotlin.math.ceil(endOf(it)).toInt() } ?: 21)
        val left = card.left + 30f
        val right = card.right - 30f
        fun x(hour: Float) = left + (right - left) * (hour - from) / (to - from)
        val numbers = bottom - 6f
        val rule = numbers - 30f
        for (quarter in from * 4..to * 4) {
            val at = x(quarter / 4f)
            val whole = quarter % 4 == 0
            line(at, rule - if (whole) 16f else 8f, at, rule, if (whole) 3f else 1.6f, if (whole) ink else palette.mute)
            val hour = quarter / 4
            if (whole && (hour - from) % (if (w < 360f) 4 else 2) == 0) mid("${if (s.use24h) hour % 24 else (hour + 11) % 12 + 1}", at, numbers, 22f, 40f, soft)
        }
        val band = RectF(left, card.top + 20f, right, rule - if (oneRow) 20f else 24f)
        val overlapping = timed.zipWithNext().any { (first, second) -> second.begin.isBefore(first.end) }
        val lane = if (overlapping) min(64f, band.height() / 2f) else min(96f, band.height())
        var ends = from.toFloat()
        var row = 0
        timed.forEach { event ->
            val start = hourOf(event.begin)
            val end = endOf(event)
            // Events that overlap take the other lane.
            row = if (start < ends) 1 - row else 0
            ends = max(ends, end)
            val block = RectF(x(start), band.bottom - lane * (row + 1) + 6f, max(x(start) + 12f, x(end) - 2f), band.bottom - lane * row)
            val ahead = event.end.isAfter(now)
            flat(block, if (ahead) accent else palette.well, 9f)
            // One row names what fits whole; a stub of a name says nothing.
            if (block.width() >= 60f && (!oneRow || width(event.title, type(20f)) <= block.width() - 14f)) {
                mid(event.title, block.left + 8f, block.centerY(), 20f, block.width() - 14f, if (ahead) onAccent else ink, align = Paint.Align.LEFT, role = TextRole.NAME)
            }
        }
        val at = x(s.now.hour + s.now.minute / 60f)
        line(at, card.top + 14f, at, rule + 4f, 4f, ink)
        dot(at, card.top + 14f, 8f, ink)
        if (!listed) return
        val event = CalendarMath.nextTimed(s.data.calendar.events, now)
        val base = card.bottom - if (oneRow) 14f else 24f
        if (event == null) {
            text("Nothing more in the next two weeks", card.left + 24f, base, 30f, card.width() - 48f, soft)
            return
        }
        val date = CalendarMath.dayOf(event, s.now.zone, today)
        val stamp = if (date == today) clock(event.begin) else "${day(date)} ${clock(event.begin)}"
        val size = if (oneRow) 29f else 34f
        val used = text(stamp, card.left + 24f, base, size, card.width() * 0.45f, step = 100)
        text(event.title, card.left + 40f + used, base, size, card.width() - 64f - used, keep = 0.7f, role = TextRole.NAME)
    }
}

/** The year as an hourglass: what has run through and what is left. */
object CalendarGlassInstrument : InstrumentDesign() {
    override val id = "calendar.glass_instrument"
    override val category = Category.CALENDAR
    override val name = "Year glass"
    override val blurb = "How much of the year has run through."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.label, Extra.daysLeft)

    override fun liveKey(scene: SceneInputs) = "${scene.now.toLocalDate()}"

    override fun InstrumentKit.draw() {
        val today = s.now.toLocalDate()
        val gone = today.dayOfYear / today.lengthOfYear().toFloat()
        val card = card()
        val half = card.width() * 0.17f
        val x = card.left + 26f + half
        val top = card.top + 30f
        val bottom = card.bottom - 30f
        val waist = (top + bottom) / 2f
        fun bulb(from: Float, to: Float) = Path().apply {
            moveTo(x - half, from)
            lineTo(x + half, from)
            cubicTo(x + half, from + (to - from) * 0.55f, x + 8f, from + (to - from) * 0.68f, x + 8f, to)
            lineTo(x - 8f, to)
            cubicTo(x - 8f, from + (to - from) * 0.68f, x - half, from + (to - from) * 0.55f, x - half, from)
            close()
        }
        val upper = bulb(top, waist)
        val lower = bulb(bottom, waist)
        path(upper, palette.well)
        path(lower, palette.well)
        // Sand: what is left above, what has passed below.
        val sand = bottom - (bottom - waist) * 0.86f * gone
        c.save()
        c.clipPath(upper)
        flat(RectF(x - half, top + (waist - top) * (0.14f + 0.86f * gone), x + half, waist), accent, 0f)
        c.restore()
        c.save()
        c.clipPath(lower)
        flat(RectF(x - half, sand, x + half, bottom), accent, 0f)
        c.restore()
        line(x, waist, x, sand, 3f, accent)
        for (y in listOf(top - 14f, bottom)) face(RectF(x - half - 10f, y, x + half + 10f, y + 14f), if (palette.dark) palette.mute else palette.solid, 7f)

        val left = x + half + 22f
        val room = card.right - 12f - left
        val at = left + room / 2f
        val days = today.lengthOfYear() - today.dayOfYear
        mid("${(gone * 100).toInt()}%", at, waist, 90f, room, step = 200, role = TextRole.FIGURE)
        if (h < 250f) return
        if (s.flag(Extra.label.key)) text("${today.year}", at, waist - 60f, 30f, room, soft, align = Paint.Align.CENTER)
        if (s.flag(Extra.daysLeft.key)) {
            text("$days", at, waist + 70f, 34f, room, step = 100, align = Paint.Align.CENTER)
            text(if (days == 1) "day left" else "days left", at, waist + 102f, 24f, room, soft, align = Paint.Align.CENTER)
        }
    }
}
