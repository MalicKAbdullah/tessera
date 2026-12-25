package com.malickabdullah.tessera.designs.network

import com.malickabdullah.tessera.engine.WidgetDesign

/** Network designs in gallery order; the first of a collection that fits a slot is its default there. */
val networkDesigns: List<WidgetDesign> = listOf(
    SpeedMeterInstrument,
    DataTodayInstrument,
    DataTapeInstrument,
    WifiFanInstrument,
    SignalPegsInstrument,
)
