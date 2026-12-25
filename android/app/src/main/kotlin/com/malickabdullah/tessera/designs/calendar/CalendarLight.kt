package com.malickabdullah.tessera.designs.calendar

import android.graphics.Paint
import android.graphics.RectF
import com.malickabdullah.tessera.data.CalendarEvent
import com.malickabdullah.tessera.designs.TextFit
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.TextRole
import com.malickabdullah.tessera.designs.light.dateText
import com.malickabdullah.tessera.designs.light.duration
import com.malickabdullah.tessera.designs.light.entry
import com.malickabdullah.tessera.designs.light.mix
import com.malickabdullah.tessera.designs.light.paragraph
import com.malickabdullah.tessera.designs.light.tail
import com.malickabdullah.tessera.designs.light.width
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Cadence
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.hourFormatToggle
import java.time.Duration
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private fun weekOfYear(date: LocalDate) = date.get(WeekFields.of(Locale.getDefault()).weekOfWeekBasedYear())

/** The weekday above today's number, set as large as the tile takes. */
object CalendarDate : LightDesign() {
    override val id = "calendar.date"
    override val category = Category.CALENDAR
    override val name = "Date"
    override val blurb = "Today's date, large, with the weekday, month and week."
    override val sizes = listOf(SizeClass.SMALL)

    override fun liveKey(scene: SceneInputs) = scene.now.toLocalDate().toString()

    override fun LightKit.draw() {
        val today = s.now.toLocalDate()
        label(dateText(today, "EEEE"))
        foot(listOf(dateText(today, "LLLL"), dateText(today, "LLL")), "Week ${weekOfYear(today)}")
        val room = picture(LightKit.SMALL)
        room.top -= 6f
        room.bottom += 8f
        val number = "${today.dayOfMonth}"
        val size = min(fit(number, type(176f), room.width()), 176f * s.k * min(1f, room.height() / capHeight(type(176f))))
        glow(midX, room.centerY(), 190f, 0.85f)
        val color = if (palette.dark) tone.core else mix(tone.core, 0xFF000000.toInt(), 0.3f)
        text(number, midX, room.centerY() + capHeight(size) / 2f, size / s.k, room.width(), color, align = Paint.Align.CENTER)
    }
}

/** The month as a field of numbers with the light on today. */
object CalendarMonthLight : LightDesign() {
    override val id = "calendar.month_light"
    override val category = Category.CALENDAR
    override val name = "Month"
    override val blurb = "This month at a glance, today lit."
    override val sizes = listOf(SizeClass.SMALL)

    override fun liveKey(scene: SceneInputs) = scene.now.toLocalDate().toString()

    override fun LightKit.draw() {
        val today = s.now.toLocalDate()
        label(dateText(today, "LLLL"), dateText(today, "EEEE"))
        val weeks = CalendarMath.monthGrid(java.time.YearMonth.from(today), CalendarKit.firstDay)
        val room = RectF(LightKit.MARGIN - 8f, picture(0f).top - 6f, w - LightKit.MARGIN + 8f, h - 20f)
        val column = room.width() / 7f
        val row = min(46f, room.height() / weeks.size)
        // Below this the numbers would run into each other: today alone says more.
        if (row < 22f) {
            val number = "${today.dayOfMonth}"
            head(midX, room.centerY(), min(room.height() / 2f, 24f))
            text(number, midX, room.centerY() + capHeight(type(24f)) / 2f, 24f, column * 3f, tone.on, align = Paint.Align.CENTER)
            return
        }
        val size = min(19f * s.k, row * 0.66f)
        fun x(i: Int) = room.left + column * (i + 0.5f)
        fun y(week: Int) = room.top + row * (week + 0.5f)
        val todayWeek = weeks.indexOfFirst { today in it }
        val lit = x(weeks[todayWeek].indexOf(today)) to y(todayWeek)
        val r = min(18.5f, min(row, column) * 0.5f)
        glow(lit.first, lit.second, 120f, 0.95f)
        weeks.forEachIndexed { week, days ->
            days.forEachIndexed { i, date ->
                if (date == null) return@forEachIndexed
                val number = "${date.dayOfMonth}"
                val color = if (date == today) {
                    dot(x(i), y(week), r, tone.head)
                    tone.on
                } else {
                    val near = max(0f, 1f - hypot(x(i) - lit.first, y(week) - lit.second) / (110f * reach))
                    mix(if (date < today) palette.mute else ink, tone.core, if (palette.dark) near * 0.9f else 0f)
                }
                val fitted = fit(number, size, column - 4f, TextRole.SMALL)
                text(number, x(i), y(week) + capHeight(fitted, TextRole.SMALL) / 2f, fitted / s.k, column, color, TextRole.SMALL, Paint.Align.CENTER)
            }
        }
    }
}

/** Designs that need the calendar: without it they say so. */
abstract class EventDesign : LightDesign() {
    final override val category = Category.CALENDAR
    final override val sizes = listOf(SizeClass.WIDE)
    final override val signals = setOf(Signal.CALENDAR)
    final override val access = Access.CALENDAR
    override val options: List<Toggle> get() = listOf(hourFormatToggle)

    /** False, with the notice drawn, while there is no calendar to read. */
    protected fun LightKit.connected(): Boolean {
        if (s.data.calendar.granted) return true
        notice(name, "Calendar is not connected", "Tap to connect")
        return false
    }

    protected fun LightKit.clock(event: CalendarEvent, at: java.time.Instant = event.begin): String = time(at.atZone(s.now.zone).toLocalTime())

    /** "Today", "Tomorrow" or the weekday of [date]. */
    protected fun LightKit.day(date: LocalDate): String = when (date) {
        s.now.toLocalDate() -> "Today"
        s.now.toLocalDate().plusDays(1) -> "Tomorrow"
        else -> dateText(date, if (date.isBefore(s.now.toLocalDate().plusDays(7))) "EEEE" else "dMMM")
    }
}

/** The next event, with the hour before it running down to its start. */
object CalendarNextLight : EventDesign() {
    override val id = "calendar.next_light"
    override val name = "Next event"
    override val blurb = "What is next, when, and how long until it starts."
    override val cadence = Cadence.MINUTE

    private const val LEAD_MINUTES = 60f

    override fun liveKey(scene: SceneInputs): String {
        val now = scene.now.toInstant()
        val next = CalendarMath.nextTimed(scene.data.calendar.events, now) ?: return "${scene.now.toLocalDate()}|${scene.data.calendar.fingerprint}"
        // The minute matters only while the widget counts.
        val counting = Duration.between(now, next.begin).toMinutes() < LEAD_MINUTES
        return "${scene.now.toLocalDate()}|${scene.data.calendar.fingerprint}|${if (counting) now.epochSecond / 60 else ""}|${scene.use24h}"
    }

    override fun LightKit.draw() {
        if (!connected()) return
        val now = s.now.toInstant()
        val event = CalendarMath.nextTimed(s.data.calendar.events, now)
            ?: return notice("Next", "No events in the next two weeks", "Tap to change")
        val started = !event.begin.isAfter(now)
        val date = CalendarMath.dayOf(event, s.now.zone, s.now.toLocalDate())
        val place = event.location.takeIf { it.isNotEmpty() }
            ?.let { TextFit.ellipsize(it, (right - LightKit.MARGIN) * 0.6f) { t -> width(t, type(LightKit.SMALL), TextRole.SMALL) } }
        label("Next", place)
        val until = (Duration.between(now, event.begin).seconds + 59) / 60
        val left = (Duration.between(now, event.end).seconds + 59) / 60
        val lead = when {
            started -> "${duration(left)} left"
            until < LEAD_MINUTES -> "Starts in ${duration(until)}"
            else -> day(date)
        }
        foot(lead, tail(lead, "${clock(event)} to ${clock(event, event.end)}", clock(event)))
        val room = picture(LightKit.SMALL)
        val barY = room.bottom - (room.height() * 0.3f).coerceIn(12f, 52f)
        val q = when {
            started -> Duration.between(event.begin, now).seconds / Duration.between(event.begin, event.end).seconds.toFloat()
            else -> (1f - until / LEAD_MINUTES).coerceAtLeast(0f)
        }
        val title = RectF(LightKit.MARGIN - 2f, room.top + (room.height() * 0.1f).coerceAtMost(16f), right, barY - 22f)
        if (title.height() >= 20f) {
            paragraph(event.title, title.left, title, min(50f, title.height() / 0.75f), 28f)
            track(LightKit.MARGIN, right, barY, q, glow = 120f)
            // Where the bar ends is the start, or the end of an event under way.
            line(right, barY - 12f, right, barY + 12f, LightKit.LINE_WIDTH, ink)
        } else {
            paragraph(event.title, title.left, room, 34f, 20f)
        }
    }
}

/** The next events in order down a rail, the current or next one lit. */
object CalendarAgendaLight : EventDesign() {
    override val id = "calendar.agenda_light"
    override val name = "Agenda"
    override val blurb = "Your next events in order, the current one lit."

    override fun liveKey(scene: SceneInputs): String {
        val upcoming = CalendarMath.upcoming(scene.data.calendar.events, scene.now.toInstant())
        return "${scene.now.toLocalDate()}|${scene.data.calendar.fingerprint}|${upcoming.size}|${scene.use24h}"
    }

    override fun LightKit.draw() {
        if (!connected()) return
        val today = s.now.toLocalDate()
        val events = CalendarMath.upcoming(s.data.calendar.events, s.now.toInstant())
        if (events.isEmpty()) return notice(name, "No events in the next two weeks", "Tap to change")
        fun dayOf(e: CalendarEvent) = CalendarMath.dayOf(e, s.now.zone, today)
        val first = dayOf(events.first())
        val count = events.count { dayOf(it) == first }
        label(day(first), if (count == 1) "1 event" else "$count events")
        val room = picture(0f)
        room.top += 2f
        room.bottom += 8f
        val rows = events.take((room.height() / 52f).toInt().coerceIn(1, events.size.coerceAtMost(5)))
        val step = min(70f, room.height() / rows.size)
        val times = rows.map { if (it.allDay) "All day" else clock(it) }
        val rail = LightKit.MARGIN + 6f
        val timeX = LightKit.MARGIN + 34f
        val timeWidth = min(times.maxOf { width(it, type(20f), TextRole.SMALL) }, (right - LightKit.MARGIN) * 0.3f)
        val titleX = timeX + timeWidth + 22f
        fun y(i: Int) = room.top + step * (i + 0.5f)
        if (rows.size > 1) line(rail, y(0), rail, y(rows.lastIndex), 2f)
        rows.forEachIndexed { i, event ->
            val lit = i == 0
            if (lit) {
                head(rail, y(i), 7f, 90f)
            } else {
                dot(rail, y(i), 7f, palette.tileBottom)
                ringMark(rail, y(i), 6f)
            }
            val length = Duration.between(event.begin, event.end).toMinutes()
            val tail = when {
                dayOf(event) != first -> day(dayOf(event))
                event.allDay -> ""
                else -> duration(length)
            }
            val tailWidth = if (tail.isEmpty()) 0f else min(width(tail, type(19f), TextRole.SMALL), (right - titleX) * 0.35f)
            text(times[i], timeX, y(i) + 7f, 20f, timeWidth, if (lit) ink else soft, TextRole.SMALL)
            entry(event.title, titleX, y(i) + 9f, 27f, right - titleX - tailWidth - 16f)
            if (tail.isNotEmpty()) text(tail, right, y(i) + 7f, 19f, tailWidth, soft, align = Paint.Align.RIGHT)
        }
    }

    private fun LightKit.ringMark(x: Float, y: Float, r: Float) =
        stroke(android.graphics.Path().apply { addCircle(x, y, r, android.graphics.Path.Direction.CW) }, 2.4f, palette.mute)
}

/** Seven days side by side, a mark for each event still to come. */
object CalendarWeekLight : EventDesign() {
    override val id = "calendar.week_light"
    override val name = "Week"
    override val blurb = "This week, with a mark for each event from today on."
    override val options: List<Toggle> get() = emptyList()

    private const val MOST_MARKS = 3

    override fun liveKey(scene: SceneInputs) = CalendarKit.key(scene)

    override fun LightKit.draw() {
        if (!connected()) return
        val today = s.now.toLocalDate()
        label(dateText(today, "LLLL"), "Week ${weekOfYear(today)}")
        val days = CalendarMath.week(today, CalendarKit.firstDay)
        val marks = CalendarMath.eventDays(s.data.calendar.events, s.now.zone)
        val room = picture(0f)
        val top = room.top + 6f
        val bottom = room.bottom
        val column = (w - 2 * LightKit.MARGIN) / 7f
        val height = bottom - top
        val pill = RectF(0f, top + height * 0.08f, 0f, top + height * 0.74f)
        days.forEachIndexed { i, date ->
            val x = LightKit.MARGIN + column * (i + 0.5f)
            val lit = date == today
            if (lit) {
                glow(x, pill.centerY(), 120f, 0.9f)
                val half = min(32f, column / 2f - 3f)
                c.drawRoundRect(x - half, pill.top, x + half, pill.bottom, half, half, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tone.head })
            }
            val name = dateText(date, "EEE")
            val number = "${date.dayOfMonth}"
            val color = if (lit) tone.on else if (date < today) soft else ink
            val nameSize = fit(name, min(type(19f), height * 0.16f), column - 8f, TextRole.SMALL)
            val numberSize = fit(number, min(type(38f), height * 0.26f), column - 8f)
            val nameBase = pill.top + pill.height() * 0.3f + capHeight(nameSize, TextRole.SMALL) / 2f
            val numberBase = pill.top + pill.height() * 0.68f + capHeight(numberSize) / 2f
            text(name, x, nameBase, nameSize / s.k, column - 4f, if (lit) tone.on else soft, TextRole.SMALL, Paint.Align.CENTER)
            text(number, x, numberBase, numberSize / s.k, column - 4f, color, TextRole.HERO, Paint.Align.CENTER)
            // The calendar is read from today on, so days gone by carry no marks.
            val count = if (date < today) 0 else min(MOST_MARKS, marks[date]?.size ?: 0)
            repeat(count) {
                dot(x - (count - 1) * 5f + it * 10f, pill.bottom + (bottom - pill.bottom) * 0.62f, 3f, if (lit) tone.core else palette.mute)
            }
        }
    }
}

/** Every day of the year as a dot, lit up to today. */
object CalendarYearLight : LightDesign() {
    override val id = "calendar.year_light"
    override val category = Category.CALENDAR
    override val name = "Year"
    override val blurb = "Every day of the year, lit up to today, and how much is left."
    override val sizes = listOf(SizeClass.WIDE)

    override fun liveKey(scene: SceneInputs) = scene.now.toLocalDate().toString()

    override fun LightKit.draw() {
        val today = s.now.toLocalDate()
        val length = today.lengthOfYear()
        val left = length - today.dayOfYear
        label("${today.year}", if (left == 1) "1 day left" else "$left days left")
        val first = today.withDayOfYear(1)
        // Columns are weeks, starting on the user's first day of the week.
        val lead = (first.dayOfWeek.value - CalendarKit.firstDay.value + 7) % 7
        val columns = (lead + length + 6) / 7
        val room = picture(LightKit.SMALL)
        room.bottom += 10f
        val step = (w - 2 * LightKit.MARGIN) / columns
        val row = min(21f, room.height() / 7f)
        val top = room.top + (room.height() - row * 7f) / 2f + row / 2f
        fun x(i: Int) = LightKit.MARGIN + (i / 7) * step + step / 2f
        fun y(i: Int) = top + (i % 7) * row
        val scale = min(1f, min(step / 11.4f, row / 19f))
        val now = lead + today.dayOfYear - 1
        glow(x(now), y(now), 120f, 0.95f)
        for (day in 1..length) {
            val i = lead + day - 1
            when {
                day < today.dayOfYear -> {
                    val age = day / today.dayOfYear.toFloat()
                    dot(x(i), y(i), 3.6f * scale, com.malickabdullah.tessera.engine.withAlpha(tone.core, 0.22f + 0.62f * age * age))
                }
                day == today.dayOfYear -> dot(x(i), y(i), 6.5f * scale, tone.head)
                else -> dot(x(i), y(i), 2.6f * scale, palette.mute)
            }
        }
        val percent = "${today.dayOfYear * 100 / length}%"
        val size = type(LightKit.SMALL)
        var taken = right - width(percent, size, TextRole.SMALL) - 16f
        text(percent, right, baseline, LightKit.SMALL, 100f, ink, align = Paint.Align.RIGHT)
        var free = LightKit.MARGIN
        listOf(1, 4, 7, 10).forEach { month ->
            val date = first.withMonth(month)
            val name = dateText(date, "LLL")
            val at = LightKit.MARGIN + ((lead + date.dayOfYear - 1) / 7) * step
            val end = at + width(name, size, TextRole.SMALL)
            if (at >= free && end <= taken) {
                text(name, at, baseline, LightKit.SMALL, end - at + 1f, soft)
                free = end + 12f
            }
        }
    }
}
