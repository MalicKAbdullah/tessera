package com.malickabdullah.tessera.designs.device

import com.malickabdullah.tessera.engine.WidgetDesign

/** Device designs in gallery order; the first of a collection that fits a slot is its default there. */
val deviceDesigns: List<WidgetDesign> = listOf(
    StorageBarInstrument,
    MemoryModuleInstrument,
    UptimeCounterInstrument,
    SwitchKeysInstrument,
    FlashlightInstrument,
    DeviceSystem,
    DeviceStorage,
    DeviceMemory,
    DeviceNetwork,
    DeviceUptime,
)
