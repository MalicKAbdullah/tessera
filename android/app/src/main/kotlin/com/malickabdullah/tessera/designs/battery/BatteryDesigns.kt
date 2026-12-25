package com.malickabdullah.tessera.designs.battery

import com.malickabdullah.tessera.engine.WidgetDesign

/** Battery designs in gallery order; the first of a collection that fits a slot is its default there. */
val batteryDesigns: List<WidgetDesign> = listOf(
    BatteryLight,
    BatteryDay,
    BatteryAll,
    BatteryCell,
    BatteryRing,
    BatterySegments,
    BatteryNumeric,
    BatteryHistoryChart,
    BatteryCellInstrument,
    BatteryMeterInstrument,
    BatteryRecorderInstrument,
    BatteryCellsInstrument,
)
