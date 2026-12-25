package com.malickabdullah.tessera.designs.photo

import com.malickabdullah.tessera.engine.WidgetDesign

/** Photo designs in gallery order; the first of a collection that fits a slot is its default there. */
val photoDesigns: List<WidgetDesign> = listOf(
    PhotoLight,
    PhotoFull,
    PhotoShape,
    PhotoPolaroid,
    PhotoShuffle,
    PhotoDots,
    PhotoDuotone,
    PhotoFrameInstrument,
)
