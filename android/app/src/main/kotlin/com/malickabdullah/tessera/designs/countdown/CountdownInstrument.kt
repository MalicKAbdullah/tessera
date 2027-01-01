package com.malickabdullah.tessera.designs.countdown

import android.graphics.Paint
import android.graphics.RectF
import com.malickabdullah.tessera.data.ContentField
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.mix
import java.time.LocalDate
import com.malickabdullah.tessera.engine.Format
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** A date with its year only where that is not this one. */
private fun InstrumentKit.short(date: LocalDate, today: LocalDate): String = s.date(date, year = date.year != today.year)

private fun unit(days: Long) = when {
    days == 1L -> "day to go"
    days > 0 -> "days to go"
    days == 0L -> "is today"
    days == -1L -> "day ago"
    else -> "days ago"
}

/** A mechanical counter: one roller for each figure of the days left. */
object CountdownCounterInstrument : InstrumentDesign() {
    override val id = "countdown.counter_instrument"
    override val category = Category.COUNTDOWN
    override val name = "Day counter"
    override val blurb = "The days to your date on a mechanical counter."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE)
    override val formats = setOf(Format.DATE)
    override val options = listOf(Extra.label, Extra.date)
    override val signals = setOf(Signal.CONTENT)

    override fun liveKey(scene: SceneInputs) =
        "${scene.now.toLocalDate()}|${scene.data.content.countdownTitle}|${scene.data.content.countdownDate}"

    override fun InstrumentKit.draw() {
        val content = s.data.content
        val target = content.countdownDate ?: return notice(name, "No date yet", "Tap to pick one")
        val today = s.now.toLocalDate()
        val days = CountdownMath.days(today, target)
        val card = card()
        val titled = h >= 220f && s.flag(Extra.label.key) && content.countdownTitle.isNotBlank()
        val caption = if (s.flag(Extra.date.key)) {
            val date = short(target, today)
            when {
                days > 1 -> "days to $date"
                days == 1L -> "day to $date"
                days == 0L -> "is $date"
                else -> "${if (days == -1L) "day" else "days"} since $date"
            }
        } else {
            unit(days)
        }
        val figures = abs(days).toString()
        // At least two rollers, so a last week still reads as a counter.
        val rollers = figures.padStart(2, '0')
        // Wide with a title: rollers left, words beside them.
        val beside = h >= 220f && w >= h * 1.4f
        val area = RectF(card.left + 18f, card.top + 16f, card.right - 18f, card.bottom - 16f)
        if (beside) {
            area.right = card.left + card.width() * 0.56f
            val left = area.right + 22f
            val room = card.right - 18f - left
            if (titled) {
                paragraph(content.countdownTitle, RectF(left, card.top + 20f, left + room, midY + 20f), 46f, step = 100, role = TextRole.NAME)
                text(caption, left, midY + 66f, 29f, room, soft)
            } else {
                paragraph(caption, RectF(left, card.top + 20f, left + room, card.bottom - 20f), 50f, step = 100)
            }
        } else {
            if (titled) {
                text(content.countdownTitle, midX, area.top + 28f, 31f, area.width(), step = 100, align = Paint.Align.CENTER, keep = 0.7f, role = TextRole.NAME)
                area.top += 40f
            }
            text(caption, midX, area.bottom - 2f, 27f, area.width(), soft, align = Paint.Align.CENTER)
            area.bottom -= 36f
        }

        val gap = 8f
        val width = min((area.width() - gap * (rollers.length - 1)) / rollers.length, area.height() * 0.72f)
        val height = min(area.height(), width * 2f)
        val left = area.centerX() - (width * rollers.length + gap * (rollers.length - 1)) / 2f
        val y = area.centerY()
        val size = fit("0", 300f, width - 12f, step = 200, maxCap = height * 0.56f)
        rollers.forEachIndexed { i, figure ->
            val r = RectF(left + i * (width + gap), y - height / 2f, left + i * (width + gap) + width, y + height / 2f)
            face(r, palette.solid, 16f)
            // The drum curves away above and below the figure in the window.
            flat(RectF(r.left, r.top, r.right, r.top + height * 0.13f), SHADE, 16f)
            flat(RectF(r.left, r.bottom - height * 0.13f, r.right, r.bottom), SHADE, 16f)
            // A leading zero is printed faint: it is a roller at rest.
            val idle = i < rollers.length - figures.length
            mid("$figure", r.centerX(), y, size / s.k, width, if (idle) palette.mute else palette.onSolid, step = 200, role = TextRole.FIGURE)
        }
        line(left - 6f, y, left + 4f, y, 5f, accent)
        val end = left + width * rollers.length + gap * (rollers.length - 1)
        line(end - 4f, y, end + 6f, y, 5f, accent)
    }

    private const val SHADE = 0x40000000
}

/** A departures board of every date being counted to. */
object CountdownBoardInstrument : InstrumentDesign() {
    override val id = "countdown.board_instrument"
    override val category = Category.COUNTDOWN
    override val name = "Departure board"
    override val blurb = "All your dates in order, with the days to each."
    override val sizes = listOf(SizeClass.WIDE)
    override val formats = setOf(Format.DATE)
    override val asks = listOf(ContentField.DATE, ContentField.EVENTS)
    override val options = listOf(Extra.date)
    override val signals = setOf(Signal.CONTENT)

    private fun items(scene: SceneInputs): List<CountdownMath.Item> {
        val content = scene.data.content
        val own = content.countdownDate?.let { CountdownMath.Item(content.countdownTitle.ifBlank { "Countdown" }, it) }
        return listOfNotNull(own) + content.events.map { CountdownMath.Item(it.title, it.date) }
    }

    override fun liveKey(scene: SceneInputs) = "${scene.now.toLocalDate()}|${items(scene)}"

    override fun InstrumentKit.draw() {
        val all = items(s)
        if (all.isEmpty()) return notice(name, "No dates yet", "Tap to add one")
        val today = s.now.toLocalDate()
        val board = RectF(InstrumentKit.EDGE, InstrumentKit.EDGE, w - InstrumentKit.EDGE, h - InstrumentKit.EDGE)
        face(board, palette.solid)
        // A narrow board gives the dates' room to the titles.
        val dated = s.flag(Extra.date.key) && board.width() >= 520f
        val fits = max(1, ((board.height() - 16f) / ROW).toInt())
        val rows = CountdownMath.upcoming(all, today, fits)
        val step = min(ROW * 1.3f, (board.height() - 16f) / rows.size)
        val figures = rows.map { abs(CountdownMath.days(today, it.date)).toString() }
        val flap = 30f
        val places = figures.maxOf { it.length }
        val flaps = board.right - 16f - places * (flap + 4f)
        val dateRight = flaps - 16f
        val dateWidth = if (dated) 96f else 0f
        val titleLeft = board.left + 22f
        val quiet = mix(palette.solid, palette.onSolid, 0.7f)
        rows.forEachIndexed { i, item ->
            val y = board.top + 8f + step * (i + 0.5f) + (board.height() - 16f - step * rows.size) / 2f
            val days = CountdownMath.days(today, item.date)
            val colour = if (i == 0) accent else palette.onSolid
            if (i > 0) line(titleLeft, y - step / 2f, board.right - 22f, y - step / 2f, 1.4f, palette.mute)
            text(item.title, titleLeft, y + capHeight(type(30f), 100) / 2f, 30f, dateRight - dateWidth - titleLeft - 8f, colour, step = 100, keep = 0.8f, role = TextRole.NAME)
            if (dated) mid(short(item.date, today), dateRight, y, 23f, dateWidth, quiet, align = Paint.Align.RIGHT)
            // Past dates read "ago" where their figures would otherwise pass for days to come.
            val shown = figures[i].padStart(places)
            shown.forEachIndexed { n, figure ->
                val r = RectF(flaps + n * (flap + 4f), y - 22f, flaps + n * (flap + 4f) + flap, y + 22f)
                flat(r, BOARD_FLAP, 6f)
                line(r.left, y, r.right, y, 1.6f, palette.solid)
                mid("$figure", r.centerX(), y, 31f, flap - 4f, if (days < 0) quiet else colour, step = 200)
            }
        }
    }

    private const val ROW = 50f
    private const val BOARD_FLAP = 0x55000000
}
