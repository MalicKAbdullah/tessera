package com.malickabdullah.tessera

import com.malickabdullah.tessera.designs.clock.WordGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordGridTest {
    private fun spoken(hour: Int, minute: Int) = WordGrid.words(hour, minute).joinToString(" ") { it.text }

    @Test
    fun `spells the time to the five minutes`() {
        assertEquals("IT IS NINE OCLOCK", spoken(9, 0))
        assertEquals("IT IS TWENTY TO TEN", spoken(9, 41))
        assertEquals("IT IS HALF PAST TWELVE", spoken(0, 34))
        assertEquals("IT IS TWENTY FIVE TO ONE", spoken(12, 35))
        assertEquals("IT IS QUARTER PAST ELEVEN", spoken(23, 19))
        assertEquals("IT IS FIVE TO TWELVE", spoken(23, 59))
    }

    @Test
    fun `words never run off a row and light in reading order`() {
        assertTrue(WordGrid.rows.all { it.length == WordGrid.rows.first().length })
        for (hour in 0..23) for (minute in 0..59 step 5) {
            val words = WordGrid.words(hour, minute)
            val places = words.map { it.row * 100 + it.column }
            assertEquals("$hour:$minute", places.sorted(), places)
        }
    }
}
