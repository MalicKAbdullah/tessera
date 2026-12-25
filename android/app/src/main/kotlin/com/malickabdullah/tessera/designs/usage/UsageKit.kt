package com.malickabdullah.tessera.designs.usage

import com.malickabdullah.tessera.engine.SceneInputs

internal object UsageKit {
    /** "2:53", for a column too narrow for units. */
    fun clock(minutes: Int) = "${minutes / 60}:%02d".format(minutes % 60)

    fun minuteOfDay(s: SceneInputs) = s.now.hour * 60 + s.now.minute

    fun key(s: SceneInputs) = s.data.screenUse?.let { "${it.today.date}|${it.today.minutes}|${it.today.unlocks.size}" } ?: "none"
}
