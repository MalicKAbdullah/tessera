package com.malickabdullah.tessera.designs.battery

import android.graphics.LinearGradient
import android.graphics.PointF
import android.graphics.Shader
import com.malickabdullah.tessera.data.BatteryHistory
import com.malickabdullah.tessera.data.PlugType
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.hourFormatToggle
import com.malickabdullah.tessera.engine.withAlpha
import java.time.Duration
import java.time.ZonedDateTime
import kotlin.math.sin

/** The tile filled with light as high as the battery is full. */
object BatteryLight : LightDesign() {
    override val id = "battery.light"
    override val category = Category.BATTERY
    override val name = "Battery"
    override val blurb = "Light stands as high as your battery is full, with when it will run out or be full."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(hourFormatToggle)
    override val signals = setOf(Signal.BATTERY)

    override fun liveKey(scene: SceneInputs) = "${BatteryKit.key(scene)}|${end(scene)?.let { it.toEpochSecond() / 600 }}"

    override fun LightKit.draw() {
        val level = s.data.battery.level / 100f
        val y = h * (1f - level)
        val points = (0..(w / 20f).toInt() + 2).map { i -> (i - 1) * 20f }.map { x -> PointF(x, y + 1.8f * sin(x * 0.028f)) }
        val strong = if (palette.dark) 0.62f else 0.42f
        val fill = LinearGradient(
            0f, y, 0f, h + 20f,
            intArrayOf(withAlpha(tone.glow, strong), withAlpha(tone.glow, if (palette.dark) 0.2f else 0.17f), withAlpha(tone.glow, 0.02f)),
            null, Shader.TileMode.CLAMP,
        )
        fill(under(points, h), fill)
        glow(midX, y, 170f, 0.55f, w / 200f, 0.36f)
        label("Battery")
        value("${s.data.battery.level}", "%", outlook())
        aroundText { stroke(curve(points)) }
    }

    /** What happens next, or nothing while there is too little history to say. */
    private fun LightKit.outlook(): String? {
        val battery = s.data.battery
        val end = end(s)
        return when {
            battery.full -> "Full"
            end != null && Duration.between(s.now, end) >= Duration.ofDays(1) -> "${Duration.between(s.now, end).toHours()} h left"
            end != null && battery.charging -> "Full at ${time(end.toLocalTime())}"
            end != null -> "to ${time(end.toLocalTime())}"
            battery.charging -> "Charging"
            battery.plug != PlugType.NONE -> "Plugged in"
            else -> null
        }
    }

    /** When the battery is full, by the system's estimate, or empty at the rate it has drained since it was unplugged; to ten minutes. */
    private fun end(s: SceneInputs): ZonedDateTime? {
        val battery = s.data.battery
        val minutes = when {
            battery.full -> null
            battery.charging -> battery.chargeTimeRemainingMs?.div(60_000)
            battery.plug != PlugType.NONE -> null
            else -> BatteryHistory.drainRate(s.data.batteryHistory)?.takeIf { it < 0f }?.let { (battery.level / -it * 60).toLong() }
        } ?: return null
        val at = s.now.plusMinutes(minutes)
        return at.withMinute(at.minute / 10 * 10).withSecond(0).withNano(0)
    }
}
