package com.malickabdullah.tessera.designs.device

import com.malickabdullah.tessera.engine.WidgetDesign

/** Device designs in gallery order; the first of a collection that fits a slot is its default there. */
val deviceDesigns: List<WidgetDesign> = listOf(
    StorageLight,
    MemoryLight,
    UptimeLight,
    QuickSwitches,
    DeviceSystem,
    DeviceStorage,
    DeviceMemory,
    DeviceNetwork,
    DeviceUptime,
    StorageBarInstrument,
    MemoryModuleInstrument,
    UptimeCounterInstrument,
    SwitchKeysInstrument,
    FlashlightInstrument,
)
