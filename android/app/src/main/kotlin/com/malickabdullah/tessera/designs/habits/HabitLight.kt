package com.malickabdullah.tessera.designs.habits

import android.graphics.RectF
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.circle
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.WidgetAction
import com.malickabdullah.tessera.engine.withAlpha
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.min

/** Four weeks of lamps, one per day, lit where the habit was done. A tap on them ticks today. */
object HabitLight : LightDesign() {
    override val id = "habits.habit_light"
    override val category = Category.HABITS
    override val name = "Habit"
    override val blurb = "Tap once a day when it is done, and keep the run going."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE)
    private val habitToggle = Toggle.Choice(
        "habit", "Habit",
        listOf("Read", "Exercise", "Walk", "Stretch", "Meditate", "Study", "Write", "Practise", "Tidy", "Sleep early")
            .map { it.lowercase().replace(' ', '_') to it },
        "read",
    )
    override val options = listOf(habitToggle)
    override val signals = setOf(Signal.MARKS)

    private const val WEEKS = 4

    private fun days(s: SceneInputs) = s.data.marks.habits[s.choice(habitToggle.key)].orEmpty()

    /** Days in a row up to today, or up to yesterday while today is still open. */
    fun streak(done: Set<LocalDate>, today: LocalDate): Int {
        val last = if (today in done) today else today.minusDays(1)
        return generateSequence(last) { it.minusDays(1) }.takeWhile { it in done }.count()
    }

    override fun liveKey(scene: SceneInputs) = "${scene.now.toLocalDate()}|${scene.choice(habitToggle.key)}|${days(scene).hashCode()}"

    override fun LightKit.draw() {
        val habit = s.choice(habitToggle.key)
        val name = habitToggle.options.first { it.first == habit }.second
        val done = days(s)
        val today = s.now.toLocalDate()
        val first = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(WEEKS - 1L)
        val streak = streak(done, today)
        val inARow = if (streak == 1) "1 day in a row" else "$streak days in a row"
        if (wide) {
            label(name, inARow.takeIf { streak > 0 })
            // Counted from the first day this habit was ever ticked, within the lamps shown.
            val since = done.minOrNull()?.let { maxOf(it, first) }
            val tally = since?.let { from -> "${done.count { it in from..today }} of ${ChronoUnit.DAYS.between(from, today) + 1}" }
            foot(if (today in done) "Done today" else "Tap when done", tally)
        } else {
            label(name)
            value("$streak", if (streak == 1) "day" else "days", if (today in done) "in a row" else "tap today")
        }

        val columns = if (wide) 14 else 7
        val rows = WEEKS * 7 / columns
        val room = picture(if (wide) LightKit.SMALL else LightKit.VALUE)
        val across = room.width() / columns
        val down = min(if (wide) 58f else 37f, room.height() / rows)
        if (down < 9f) return
        val radius = min(if (wide) 11f else 9.5f, min(across, down) * 0.3f)
        val top = room.centerY() - rows * down / 2f
        for (i in 0 until WEEKS * 7) {
            val day = first.plusDays(i.toLong())
            val x = room.left + (i % columns + 0.5f) * across
            val y = top + (i / columns + 0.5f) * down
            when {
                day == today && day in done -> head(x, y, radius + 3.5f, 80f)
                day == today -> {
                    glow(x, y, 60f, 0.7f)
                    stroke(circle(x, y, radius + 1f), 2.6f, tone.core)
                }
                day > today -> stroke(circle(x, y, radius - 1f), 1.8f, palette.mute)
                day in done -> {
                    glow(x, y, radius * 2.6f, 0.35f)
                    dot(x, y, radius, withAlpha(tone.core, 0.4f + 0.5f * i / (WEEKS * 7)))
                }
                else -> dot(x, y, radius * 0.3f, palette.mute)
            }
        }
        tap(RectF(0f, room.top, w, h), WidgetAction.intent(s.context, WidgetAction.Kind.HABIT, habit), "Tick $name for today")
    }
}
