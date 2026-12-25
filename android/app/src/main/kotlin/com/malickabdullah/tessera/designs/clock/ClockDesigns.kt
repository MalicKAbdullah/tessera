package com.malickabdullah.tessera.designs.clock

import com.malickabdullah.tessera.engine.WidgetDesign

/** Clock designs in gallery order; the first of a collection that fits a slot is its default there. */
val clockDesigns: List<WidgetDesign> = listOf(
    ClockLight,
    ClockMatrix,
    ClockStack,
    ClockDial,
    ClockWords,
    ClockDual,
    ClockMinimal,
)
