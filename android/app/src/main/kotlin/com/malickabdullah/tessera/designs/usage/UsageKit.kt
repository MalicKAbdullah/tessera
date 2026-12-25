package com.malickabdullah.tessera.designs.usage

import com.malickabdullah.tessera.data.ScreenUse
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.SceneInputs

internal object UsageKit {
    fun duration(minutes: Int) = when {
        minutes < 60 -> "$minutes min"
        else -> "${minutes / 60} h %02d".format(minutes % 60)
    }

    /** "2:53", for a column too narrow for units. */
    fun clock(minutes: Int) = "${minutes / 60}:%02d".format(minutes % 60)

    fun minuteOfDay(s: SceneInputs) = s.now.hour * 60 + s.now.minute

    fun key(s: SceneInputs) = s.data.screenUse?.let { "${it.today.date}|${it.today.minutes}|${it.today.unlocks.size}" } ?: "none"

    fun LightKit.screenUse(name: String, draw: LightKit.(ScreenUse) -> Unit) {
        val use = s.data.screenUse ?: return if (Access.USAGE.granted(s.context)) {
            // Android keeps the log closed until the first unlock after a restart.
            notice(name, "Waiting for the first unlock", "Then it appears")
        } else {
            notice(name, "Usage access is off", "Tap to allow it")
        }
        draw(use)
    }
}
