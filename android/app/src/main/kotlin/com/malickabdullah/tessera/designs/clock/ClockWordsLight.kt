package com.malickabdullah.tessera.designs.clock

import android.graphics.RadialGradient
import android.graphics.Shader
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.common
import com.malickabdullah.tessera.designs.light.dateText
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Cadence
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import kotlin.math.min

/** The time as it is said, to the nearest five minutes. */
internal object SpokenTime {
    private val hours = listOf("twelve", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven")

    /** Lines to read top to bottom; the first says how close the time is, the last names where it is. */
    fun lines(hour: Int, minute: Int): List<String> {
        val nearest = (minute + 2) / 5 * 5
        val lead = when {
            minute < nearest -> "Almost"
            minute > nearest -> "Just after"
            else -> "It is"
        }
        val at = nearest % 60
        // Past the half hour the words count down to the next one.
        val named = (hour + nearest / 60 + if (at > 30) 1 else 0) % 24
        val name = hours[named % 12]
        // Noon and midnight are counted up to, never past: "half past twelve", "quarter to noon".
        val exact = if (at in 1..30) {
            null
        } else when (named) {
            0 -> "midnight"
            12 -> "noon"
            else -> null
        }
        return listOf(lead) + when (at) {
            0 -> if (exact != null) listOf(exact) else listOf(name, "o'clock")
            5 -> listOf("five past", name)
            10 -> listOf("ten past", name)
            15 -> listOf("quarter past", name)
            20 -> listOf("twenty past", name)
            25 -> listOf("twenty five", "past $name")
            30 -> listOf("half past", name)
            35 -> listOf("twenty five", "to ${exact ?: name}")
            40 -> listOf("twenty to", exact ?: name)
            45 -> listOf("quarter to", exact ?: name)
            50 -> listOf("ten to", exact ?: name)
            else -> listOf("five to", exact ?: name)
        }
    }
}

object ClockWordsLight : LightDesign() {
    override val id = "clock.spoken"
    override val category = Category.CLOCK
    override val name = "Words"
    override val blurb = "The time the way you would say it, with the day under it."
    override val sizes = listOf(SizeClass.SMALL)
    override val cadence = Cadence.MINUTE
    override val access = Access.EXACT_ALARM

    override fun liveKey(scene: SceneInputs) =
        "${scene.now.toLocalDate()}|${SpokenTime.lines(scene.now.hour, scene.now.minute)}|${scene.data.exactAlarms}"

    override fun LightKit.draw() {
        if (!s.data.exactAlarms) return notice(name, "Not allowed to keep time", "Tap to allow alarms")
        val lines = SpokenTime.lines(s.now.hour, s.now.minute)
        val room = picture(LightKit.SMALL, label = false)
        val hasFoot = room.height() > 110f
        if (!hasFoot) room.bottom = h - room.top
        val step = min(64f * s.k, room.height() / lines.size)
        val size = min(common(lines, 54f, room.width()), step * 0.86f)
        val top = room.top + capHeight(size)
        val lastY = top + (lines.size - 1) * step
        val x = 70f
        glow(x, lastY - capHeight(size) / 2f, 190f, 0.8f)
        val lit = RadialGradient(x, lastY, 230f, tone.core, ink, Shader.TileMode.CLAMP)
        lines.forEachIndexed { i, line ->
            text(line, LightKit.MARGIN - 2f, top + i * step, size / s.k, room.width(), shader = lit.takeIf { i == lines.lastIndex })
        }
        if (hasFoot) foot(listOf("EEEE", "EEE").map { dateText(s.now, it) })
    }
}
