package com.malickabdullah.tessera.designs.battery

import com.malickabdullah.tessera.data.BatteryHistory
import com.malickabdullah.tessera.data.PlugType
import java.time.ZonedDateTime
import com.malickabdullah.tessera.designs.Kit
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.SceneInputs

internal object BatteryKit {
    const val LOW = 20
    private const val WARNING = 0xFFFF5A4F.toInt()

    fun key(s: SceneInputs): String {
        val b = s.data.battery
        return "${b.level}|${b.charging}|${b.full}|${b.plug}|${b.chargeTimeRemainingMs?.div(600_000)}"
    }

    /** Accent, or a warning red when low and unplugged. */
    fun levelColor(s: Scene): Int {
        val b = s.data.battery
        return if (b.level <= LOW && b.plug == PlugType.NONE) WARNING else s.accent
    }

    fun status(s: Scene): String {
        val b = s.data.battery
        return when {
            b.full -> "Charged"
            b.charging -> "Charging · ${b.plug.label}"
            b.plug != PlugType.NONE -> "Plugged in · ${b.plug.label}"
            else -> "On battery"
        }
    }

    /** One line that always says something useful: time to full, time left, or temperature. */
    fun estimate(s: Scene): String {
        val b = s.data.battery
        b.chargeTimeRemainingMs?.let { return "Full in ${Kit.duration(it)}" }
        if (b.charging) return "Charging"
        val rate = BatteryHistory.drainRate(s.data.batteryHistory)
        if (rate != null && rate < -0.2f) return "≈ ${Kit.duration((b.level / -rate * 3_600_000).toLong())} left"
        return s.sensorTemperature(b.temperatureC)
    }

    /** When the battery is full, by the system's estimate, or empty at the rate it has drained since it was unplugged; to ten minutes. */
    fun end(s: SceneInputs): ZonedDateTime? {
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
