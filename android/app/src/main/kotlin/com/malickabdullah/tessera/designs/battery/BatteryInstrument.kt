package com.malickabdullah.tessera.designs.battery

import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.designs.instrument.reading
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.TextRole
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The charge as a needle gauge: three quarters of a turn from empty to full. */
object BatteryGaugeInstrument : InstrumentDesign() {
    override val id = "battery.gauge_instrument"
    override val category = Category.BATTERY
    override val name = "Battery gauge"
    override val blurb = "A needle from empty to full, the figure under it."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.label)
    override val signals = setOf(Signal.BATTERY)

    override fun liveKey(scene: SceneInputs) = scene.data.battery.let { "${it.level}|${it.charging}|${it.full}" }

    override fun InstrumentKit.draw() {
        val battery = s.data.battery
        val state = when {
            battery.full -> "Full"
            battery.charging -> "Charging"
            else -> "Battery"
        }
        if (oneRow) return reading("${battery.level}%", state.takeIf { s.flag(Extra.label.key) })
        val r = min(w, h) / 2f - InstrumentKit.EDGE
        disc(midX, midY, r)
        val start = InstrumentKit.TAU * 0.375f
        val sweep = InstrumentKit.TAU * 0.75f
        fun angle(level: Int) = start + sweep * level / 100f
        scale(midX, midY, r - 10f, start, sweep, 50, 5)
        arc(midX, midY, r - 34f, start, sweep, 14f, palette.well)
        if (battery.level > 0) arc(midX, midY, r - 34f, start, sweep * battery.level / 100f, 14f, accent)
        // A small dial has no room for printed numbers between the needle and the arc.
        for (level in if (r < 105f) emptyList() else listOf(25, 50, 75)) {
            numeral("$level", midX + (r - 64f) * cos(angle(level)), midY + (r - 64f) * sin(angle(level)), soft)
        }
        needle(midX, midY, angle(battery.level), r - 44f)
        pivot(midX, midY)
        val titled = s.flag(Extra.label.key) && r >= 105f
        mid("${battery.level}%", midX, midY + r * if (titled) 0.49f else 0.57f, 60f, r * 0.9f, step = 100, maxCap = r * 0.32f, role = TextRole.FIGURE)
        if (titled) mid(state, midX, midY + r * 0.84f, 22f, r * 0.8f, soft)
    }
}
