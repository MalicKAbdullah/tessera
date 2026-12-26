package com.malickabdullah.tessera.designs.habits

import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Toggle
import java.time.LocalDate

/** The habit a widget follows. Widgets of one habit share its days, whatever their design. */
internal val habitChoice = Toggle.Choice(
    "habit", "Habit",
    listOf("Read", "Exercise", "Walk", "Stretch", "Meditate", "Study", "Write", "Practise", "Tidy", "Sleep early")
        .map { it.lowercase().replace(' ', '_') to it },
    "read",
)

/** The days the chosen habit was done. */
internal fun SceneInputs.habitDays(): Set<LocalDate> = data.marks.habits[choice(habitChoice.key)].orEmpty()
