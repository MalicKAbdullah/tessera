package com.malickabdullah.tessera.designs.habits

import android.graphics.Paint
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Toggle
import java.text.NumberFormat
import kotlin.math.min

/** Today's steps from Health Connect, as a ring towards the user's goal. */
object StepsLight : LightDesign() {
    override val id = "habits.steps_light"
    override val category = Category.HABITS
    override val name = "Steps"
    override val blurb = "Steps so far today and how close that is to your goal. Needs Android 15."
    override val sizes = listOf(SizeClass.SMALL)
    private val goalToggle = Toggle.Choice(
        "goal", "Daily goal", (3..20).map { it * 1000 }.map { "$it" to NumberFormat.getIntegerInstance().format(it) }, "8000",
    )
    override val options = listOf(goalToggle)
    override val signals = setOf(Signal.STEPS)
    override val access = Access.STEPS

    override fun liveKey(scene: SceneInputs) = "${scene.now.toLocalDate()}|${scene.data.steps?.steps}"

    override fun LightKit.draw() {
        val day = s.data.steps
        if (day == null) {
            return if (Access.STEPS.granted(s.context)) {
                notice("Steps", "No reading yet today", "From Health Connect")
            } else {
                notice("Steps", "Steps are not connected", "Tap to connect")
            }
        }
        val steps = day.steps ?: return notice("Steps", "No steps counted yet today", "From Health Connect")
        val goal = s.choice(goalToggle.key).toInt()
        val format = NumberFormat.getIntegerInstance()
        label("Steps")
        value(format.format(steps), null, "of ${format.format(goal)}", brief = format.format(goal))
        val room = picture()
        val radius = min(66f, min(room.height(), room.width()) / 2f - 4f)
        if (radius < 20f) return
        ring(room.centerX(), room.centerY(), radius, min(1f, steps / goal.toFloat()))
        val percent = "${steps * 100 / goal}%"
        val size = radius * 0.48f
        text(percent, room.centerX(), room.centerY() + capHeight(type(size)) / 2f, size, radius * 1.5f, align = Paint.Align.CENTER)
    }
}
