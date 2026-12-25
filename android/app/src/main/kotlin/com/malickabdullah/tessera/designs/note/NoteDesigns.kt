package com.malickabdullah.tessera.designs.note

import com.malickabdullah.tessera.engine.WidgetDesign

/** Note designs in gallery order; the first of a collection that fits a slot is its default there. */
val noteDesigns: List<WidgetDesign> = listOf(
    NoteSticky,
    NoteQuote,
    NoteChecklist,
    NoteMarquee,
    NoteDaily,
    NoteClassic,
)
