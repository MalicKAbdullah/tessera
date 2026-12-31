package com.malickabdullah.tessera.designs.habits

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.designs.figure
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.designs.instrument.InstrumentPalette
import com.malickabdullah.tessera.designs.instrument.message
import com.malickabdullah.tessera.designs.instrument.reading
import com.malickabdullah.tessera.designs.shows
import com.malickabdullah.tessera.designs.title
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.WidgetAction
import com.malickabdullah.tessera.engine.mix
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

private fun SceneInputs.habitKey() = "${now.toLocalDate()}|${choice(habitChoice.key)}|${habitDays().hashCode()}"

private fun InstrumentKit.habitTitle() = habitChoice.options.first { it.first == s.choice(habitChoice.key) }.second

/** A clip-on pedometer: today's steps in its window and, with a goal, how far along they are. */
object PedometerInstrument : InstrumentDesign() {
    override val id = "habits.pedometer_instrument"
    override val category = Category.HABITS
    override val name = "Pedometer"
    override val blurb = "Steps so far today. Needs Android 15."
    override val sizes = listOf(SizeClass.SMALL)
    private val goalChoice = Toggle.Choice(
        "goal", "Daily goal", (3..20).map { it * 1000 }.map { "$it" to NumberFormat.getIntegerInstance().format(it) }, "8000",
    )
    override val options = listOf(Extra.goal, goalChoice)
    override val signals = setOf(Signal.STEPS)
    override val access = Access.STEPS

    override fun liveKey(scene: SceneInputs) = "${scene.data.steps}"

    override fun InstrumentKit.draw() {
        val day = s.data.steps
        val steps = day?.steps
        // What stands between the pedometer and a count, shown in its window.
        val missing = when {
            steps != null -> null
            Access.STEPS.permissions.isEmpty() -> "Needs Android 15"
            !Access.STEPS.granted(s.context) -> "Allow step access"
            day == null -> "Waiting for steps"
            else -> "No steps yet today"
        }
        val format = NumberFormat.getIntegerInstance()
        val goal = if (shows(Extra.goal)) s.choice(goalChoice.key).toInt() else null
        if (oneRow) {
            if (steps == null) return message(checkNotNull(missing), name)
            return reading(format.format(steps), goal?.let { "of ${format.format(it)}" }, "steps")
        }
        val card = RectF(InstrumentKit.EDGE, InstrumentKit.EDGE + 18f, w - InstrumentKit.EDGE, h - InstrumentKit.EDGE)
        // The belt clip that makes it a pedometer.
        face(RectF(midX - 54f, InstrumentKit.EDGE - 4f, midX + 54f, card.top + 30f), if (palette.dark) palette.mute else palette.solid, 16f)
        face(card, radius = 54f)
        if (steps == null) {
            val window = RectF(card.left + 18f, card.top + 22f, card.right - 18f, card.bottom - 70f)
            flat(window, palette.well, 30f)
            text("steps", window.centerX(), window.centerY() + 12f, 40f, window.width() - 24f, soft, step = 100, align = Paint.Align.CENTER)
            text(checkNotNull(missing), card.centerX(), card.bottom - 28f, 27f, card.width() - 40f, ink, align = Paint.Align.CENTER, keep = 0.8f)
            return
        }
        var bottom = card.bottom - 24f
        goal?.let {
            val base = card.bottom - 22f
            text("of ${format.format(it)}", card.centerX(), base, 26f, card.width() - 60f, soft, align = Paint.Align.CENTER)
            val y = base - capHeight(type(26f)) - 22f
            val rail = RectF(card.left + 34f, y - 7f, card.right - 34f, y + 7f)
            flat(rail, palette.well)
            val share = min(1f, steps / it.toFloat())
            if (share > 0f) flat(RectF(rail.left, rail.top, rail.left + maxOf(rail.height(), rail.width() * share), rail.bottom), accent)
            bottom = rail.top - 18f
        }
        val window = RectF(card.left + 18f, card.top + 22f, card.right - 18f, bottom)
        flat(window, palette.well, 30f)
        val unitBase = window.bottom - 20f
        text("steps", window.centerX(), unitBase, 27f, window.width() - 24f, ink, align = Paint.Align.CENTER)
        val room = unitBase - capHeight(type(27f)) - 12f
        figure(
            format.format(steps), null, window.centerX(), (window.top + room + capHeight(type(72f), 100)) / 2f, 72f,
            window.width() - 24f, maxCap = room - window.top - 16f,
        )
    }
}

/** An abacus of glasses: each tap slides a bead across, and a tap below slides it back. */
object WaterAbacusInstrument : InstrumentDesign() {
    override val id = "habits.abacus_instrument"
    override val takesEveryTap = true
    override val category = Category.HABITS
    override val name = "Water beads"
    override val blurb = "Slide a bead for every glass. Tap the figure to take one back."
    override val sizes = listOf(SizeClass.SMALL)
    private val goalChoice = Toggle.Choice("goal", "Glasses a day", (4..12).map { "$it" to "$it" }, "8")
    override val options = listOf(Extra.label, Extra.goal, goalChoice)
    override val signals = setOf(Signal.MARKS)

    private const val PER_WIRE = 4

    private fun glasses(s: SceneInputs) = s.data.marks.water[s.now.toLocalDate()] ?: 0

    override fun liveKey(scene: SceneInputs) = "${scene.now.toLocalDate()}|${glasses(scene)}"

    override fun InstrumentKit.draw() {
        val goal = s.choice(goalChoice.key).toInt()
        val drunk = glasses(s)
        val card = card()
        val title = if (shows(Extra.label)) "Water" else null
        val caption = if (shows(Extra.goal)) "of $goal" else if (drunk == 1) "glass" else "glasses"
        if (oneRow) return tally(card, drunk, caption, title)
        val top = title(card, title, Paint.Align.CENTER)
        val base = card.bottom - 20f
        figure("$drunk", caption, card.centerX(), base, 56f, card.width() - 36f)

        val floor = base - capHeight(type(56f), 100) - 20f
        val wires = ceil(goal / PER_WIRE.toFloat()).toInt()
        val left = card.left + 22f
        val right = card.right - 22f
        val frame = if (palette.dark) palette.mute else palette.solid
        for (x in listOf(left, right - 10f)) flat(RectF(x, top + 2f, x + 10f, floor), frame, 4f)
        val row = (floor - top - 2f) / wires
        val bead = 36f
        for (wire in 0 until wires) {
            val y = top + 2f + row * (wire + 0.5f)
            line(left + 8f, y, right - 8f, y, 3.5f, palette.mute)
            val here = min(PER_WIRE, goal - wire * PER_WIRE)
            for (i in 0 until here) {
                val done = wire * PER_WIRE + i < drunk
                // Drunk beads rest at the left, the rest at the right.
                val x = if (done) left + 14f + bead * (i + 0.5f) else right - 14f - bead * (here - i - 0.5f)
                val half = min(30f, row * 0.42f)
                face(RectF(x - bead / 2f + 2f, y - half, x + bead / 2f - 2f, y + half), if (done) accent else knobColor, bead / 2f)
            }
        }
        val split = floor + 8f
        tap(RectF(0f, 0f, w, split), WidgetAction.intent(s.context, WidgetAction.Kind.DRINK), "Add a glass")
        tap(RectF(0f, split, w, h), WidgetAction.intent(s.context, WidgetAction.Kind.UNDRINK), "Take a glass back")
    }

    /** One row: a tap anywhere adds a glass, and the minus button takes one back. */
    private fun InstrumentKit.tally(card: RectF, drunk: Int, caption: String, title: String?) {
        val r = 32f
        val x = card.right - 20f - r
        reading("$drunk", title, caption, room = RectF(card).apply { right = x - r })
        disc(x, midY, r, knobColor)
        line(x - 12f, midY, x + 12f, midY, 6f, InstrumentPalette.LIGHT.ink)
        val split = x - r - 10f
        tap(RectF(0f, 0f, split, h), WidgetAction.intent(s.context, WidgetAction.Kind.DRINK), "Add a glass")
        tap(RectF(split, 0f, w, h), WidgetAction.intent(s.context, WidgetAction.Kind.UNDRINK), "Take a glass back")
    }
}

/** A pegboard with a hole for every day; a peg stands where the habit was done. */
object PegboardInstrument : InstrumentDesign() {
    override val id = "habits.pegboard_instrument"
    override val category = Category.HABITS
    override val name = "Habit pegboard"
    override val blurb = "Weeks of a habit at a glance; tap today's hole when it is done."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE)
    override val options = listOf(habitChoice, Extra.count, Extra.weekday)
    override val signals = setOf(Signal.MARKS)

    private const val MOST_WEEKS = 4

    override fun liveKey(scene: SceneInputs) = scene.habitKey()

    override fun InstrumentKit.draw() {
        val done = s.habitDays()
        val today = s.now.toLocalDate()
        val card = card()
        // The board starts at the habit's first week and holds the latest four, or in one row two that a finger can hit.
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val first = done.minOrNull()?.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weeks = if (first == null) 1 else min(if (oneRow) 2 else MOST_WEEKS, ChronoUnit.WEEKS.between(first, monday).toInt() + 1)
        val start = monday.minusWeeks(weeks - 1L)
        val days = (0L until weeks * 7L).map { start.plusDays(it) }
        val count = days.count { it in done && it <= today }
        val top = title(card, habitTitle())
        if (shows(Extra.count)) {
            text(if (count == 1) "1 day" else "$count days", card.right - 20f, card.top + 36f, 24f, card.width() * 0.34f, soft, align = Paint.Align.RIGHT)
        }
        val weekdays = shows(Extra.weekday)
        val head = if (weekdays) capHeight(type(24f)) + 14f else 0f
        val left = card.left + 12f
        val width = (card.width() - 24f) / 7f
        val height = (card.bottom - 10f - top - head) / weeks
        val r = min(width * 0.4f, min(height * 0.42f, 44f))
        // A short board stands in the middle of its room, its weekdays right above it.
        val row = min(height, max(r * 2.7f, height.takeIf { weeks > 1 } ?: 0f))
        val block = head + row * weeks
        val from = top + (card.bottom - 10f - top - block) / 2f
        days.forEachIndexed { i, day ->
            val x = left + width * (i % 7 + 0.5f)
            val y = from + head + row * (i / 7 + 0.5f)
            val now = day == today
            when {
                day in done && day <= today -> disc(x, y, r, accent)
                day > today -> dot(x, y, r * 0.28f, palette.well)
                else -> dot(x, y, r * 0.8f, palette.well)
            }
            if (i < 7 && weekdays) {
                val here = day.dayOfWeek == today.dayOfWeek
                val label = day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
                text(label, x, from + head - 8f, 24f, width, if (here) accentPrint else soft, step = if (here) 200 else 0, align = Paint.Align.CENTER)
            }
            if (now) {
                arc(x, y, r + 4f, 0f, InstrumentKit.TAU, 5f, ink)
                tap(
                    RectF(x - width, y - row, x + width, y + row),
                    WidgetAction.intent(s.context, WidgetAction.Kind.HABIT, s.choice(habitChoice.key)), "Flip today's ${habitTitle()}",
                )
            }
        }
    }
}

/** A push button for today: press it when the habit is done, and it shows the run of days behind it. */
object HabitButtonInstrument : InstrumentDesign() {
    override val id = "habits.button_instrument"
    override val category = Category.HABITS
    override val name = "Habit button"
    override val blurb = "One press when it is done, and the days in a row."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(habitChoice, Extra.weekTotal)
    override val signals = setOf(Signal.MARKS)

    override fun liveKey(scene: SceneInputs) = scene.habitKey()

    override fun InstrumentKit.draw() {
        val done = s.habitDays()
        val today = s.now.toLocalDate()
        // A run still stands until today is over.
        val from = if (today in done) today else today.minusDays(1)
        val run = generateSequence(from) { it.minusDays(1) }.takeWhile { it in done }.count()
        val pressed = today in done
        val card = card()
        if (oneRow) return button(card, run, pressed)
        val top = title(card, habitTitle(), Paint.Align.CENTER)
        var base = card.bottom - 16f
        if (shows(Extra.weekTotal)) {
            val monday: LocalDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val week = (0L..6L).count { monday.plusDays(it) in done }
            text("$week of 7 this week", card.centerX(), base, 25f, card.width() - 32f, soft, align = Paint.Align.CENTER)
            base -= capHeight(type(25f)) + 13f
        }
        val floor = base
        val x = card.centerX()
        val r = min((floor - top) / 2f, card.width() / 2f - 14f)
        val y = (top + floor) / 2f
        dot(x, y, r, palette.well)
        if (pressed) {
            dot(x, y, r - 9f, accent)
        } else {
            disc(x, y - 3f, r - 11f, knobColor)
        }
        val face = if (pressed) y else y - 3f
        val print = if (pressed) onAccent else if (palette.dark) 0xFF23211D.toInt() else ink
        mid("$run", x, face - r * 0.15f, 96f, r * 1.3f, print, step = 100, maxCap = r * 0.68f, role = TextRole.FIGURE)
        mid("in a row", x, face + r * 0.48f, 26f, r * 1.3f, print, maxCap = r * 0.2f)
        tap(
            RectF(x - r, y - r, x + r, y + r), WidgetAction.intent(s.context, WidgetAction.Kind.HABIT, s.choice(habitChoice.key)),
            if (pressed) "Mark ${habitTitle()} not done" else "Mark ${habitTitle()} done",
        )
    }

    /** One row: the button at the left with a tick once it is pressed, the run and the habit's name beside it. */
    private fun InstrumentKit.button(card: RectF, run: Int, pressed: Boolean) {
        val r = min(card.height() / 2f - 20f, 56f)
        val x = card.left + 20f + r
        dot(x, midY, r, palette.well)
        if (pressed) {
            dot(x, midY, r - 7f, accent)
            line(x - r * 0.34f, midY + r * 0.04f, x - r * 0.08f, midY + r * 0.3f, 9f, onAccent)
            line(x - r * 0.08f, midY + r * 0.3f, x + r * 0.38f, midY - r * 0.28f, 9f, onAccent)
        } else {
            disc(x, midY - 3f, r - 8f, knobColor)
        }
        val split = x + r
        reading("$run", habitTitle(), "in a row", room = RectF(split, card.top, card.right, card.bottom))
        tap(
            RectF(0f, 0f, split, h), WidgetAction.intent(s.context, WidgetAction.Kind.HABIT, s.choice(habitChoice.key)),
            if (pressed) "Mark ${habitTitle()} not done" else "Mark ${habitTitle()} done",
        )
    }
}
