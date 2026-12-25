package com.malickabdullah.tessera.designs.habits

import android.graphics.Paint
import android.graphics.RectF
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.designs.light.mix
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.WidgetAction
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import kotlin.math.min

/**
 * This week of a habit as a panel of switches, up where it was done. Today's,
 * until it is flipped, is ringed in the accent; a tap on it flips it.
 */
object HabitSwitchesInstrument : InstrumentDesign() {
    override val id = "habits.switches_instrument"
    override val category = Category.HABITS
    override val name = "Habit switches"
    override val blurb = "A switch a day; tap today's when it is done."
    override val sizes = listOf(SizeClass.WIDE)
    private val habitToggle = Toggle.Choice(
        "habit", "Habit",
        listOf("Read", "Exercise", "Walk", "Stretch", "Meditate", "Study", "Write", "Practise", "Tidy", "Sleep early")
            .map { it.lowercase().replace(' ', '_') to it },
        "read",
    )
    override val options = listOf(habitToggle, Extra.label, Extra.weekTotal)
    override val signals = setOf(Signal.MARKS)

    private fun days(s: SceneInputs) = s.data.marks.habits[s.choice(habitToggle.key)].orEmpty()

    override fun liveKey(scene: SceneInputs) = "${scene.now.toLocalDate()}|${scene.choice(habitToggle.key)}|${days(scene).hashCode()}"

    override fun InstrumentKit.draw() {
        val habit = s.choice(habitToggle.key)
        val title = habitToggle.options.first { it.first == habit }.second
        val done = days(s)
        val today = s.now.toLocalDate()
        val week = (0L..6L).map { today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusDays(it) }
        val card = card()
        val titled = s.flag(Extra.label.key)
        val totalled = s.flag(Extra.weekTotal.key)
        val titleBase = card.top + 48f
        var used = 0f
        if (totalled) {
            val count = "${week.count { it in done }} of 7 this week"
            used = text(count, card.right - 24f, titleBase, 28f, card.width() * 0.45f, soft, align = Paint.Align.RIGHT) + 24f
        }
        if (titled) text(title, card.left + 24f, titleBase, 38f, card.width() - used - 48f, step = 100, keep = 0.7f)

        val step = (card.width() - 24f) / 7f
        val dayBase = card.bottom - 18f
        val top = if (titled || totalled) titleBase + 22f else card.top + 20f
        val bottom = dayBase - capHeight(type(24f)) - 16f
        val half = min(32f, step / 2f - 6f)
        week.forEachIndexed { i, day ->
            val x = card.left + 12f + step * (i + 0.5f)
            val slot = RectF(x - half, top, x + half, bottom)
            val on = day in done
            if (slot.height() > half * 2.4f) {
                flat(slot, if (on) accent else palette.well)
                val r = half - 5f
                val waiting = day == today && !on
                if (waiting) ring(slot, accent)
                disc(x, if (on) slot.top + half else slot.bottom - half, r, if (day > today) mix(knobColor, palette.well, 0.45f) else knobColor)
            } else {
                dot(x, slot.centerY(), min(half, slot.height() / 2f), if (on) accent else palette.well)
            }
            val label = day.format(DateTimeFormatter.ofPattern(if (step < 56f) "EEEEE" else "EEE"))
            text(label, x, dayBase, 24f, step - 4f, if (day == today) ink else soft, step = if (day == today) 200 else 0, align = Paint.Align.CENTER)
            if (day == today) {
                tap(RectF(x - step / 2f, top, x + step / 2f, h), WidgetAction.intent(s.context, WidgetAction.Kind.HABIT, habit), "Flip today's $title")
            }
        }
    }
}
