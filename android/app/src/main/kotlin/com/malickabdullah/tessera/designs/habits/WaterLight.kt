package com.malickabdullah.tessera.designs.habits

import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.art
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.WidgetAction
import kotlin.math.ceil

/** A glass for each of the day's goal; a tap on the glasses fills one, a tap below takes it back. */
object WaterLight : LightDesign() {
    override val id = "habits.water_light"
    override val category = Category.HABITS
    override val name = "Water"
    override val blurb = "Tap for each glass you drink. Tap the number to take one back."
    override val sizes = listOf(SizeClass.SMALL)
    private val goalToggle = Toggle.Choice("goal", "Glasses a day", (4..12).map { "$it" to "$it" }, "8")
    override val options = listOf(goalToggle)
    override val signals = setOf(Signal.MARKS)

    private fun glasses(s: SceneInputs) = s.data.marks.water[s.now.toLocalDate()] ?: 0

    override fun liveKey(scene: SceneInputs) = "${scene.now.toLocalDate()}|${glasses(scene)}"

    override fun LightKit.draw() {
        val goal = s.choice(goalToggle.key).toInt()
        val drunk = glasses(s)
        label("Water")
        value("$drunk", null, "of $goal glasses")
        val room = picture()
        val columns = ceil(goal / 2f).toInt()
        art(room, 120f, columns * 62f) {
            for (i in 0 until goal) {
                val x = (i % columns - (columns - 1) / 2f) * 62f
                val y = -60f + (i / columns) * 68f
                val glass = Path().apply {
                    moveTo(x - 15, y); lineTo(x + 17, y); lineTo(x + 12, y + 48)
                    quadTo(x + 11.5f, y + 52, x + 8, y + 52); lineTo(x - 6, y + 52)
                    quadTo(x - 9.5f, y + 52, x - 10, y + 48); close()
                }
                if (i < drunk) {
                    if (i == drunk - 1) glow(x + 1, y + 26, 70f, 0.9f)
                    clip(glass) {
                        c.save()
                        c.clipRect(x - 20, y + 9, x + 20, y + 60)
                        fill(glass, ramp(0f, y + 52, 0f, y, from = 0.35f))
                        c.restore()
                    }
                }
                stroke(glass, 2.2f, if (i < drunk) tone.core else palette.mute)
            }
        }
        val split = room.bottom + 10f
        tap(RectF(0f, room.top, w, split), WidgetAction.intent(s.context, WidgetAction.Kind.DRINK), "Add a glass")
        tap(RectF(0f, split, w, h), WidgetAction.intent(s.context, WidgetAction.Kind.UNDRINK), "Take a glass back")
    }
}
