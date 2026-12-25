package com.malickabdullah.tessera

import com.malickabdullah.tessera.designs.clock.SpokenTime
import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenTimeTest {
    private fun said(hour: Int, minute: Int) = SpokenTime.lines(hour, minute).joinToString(" ")

    @Test
    fun timesAreSaidToTheNearestFiveMinutes() {
        assertEquals("Almost half past ten", said(10, 28))
        assertEquals("Just after half past ten", said(10, 31))
        assertEquals("It is ten o'clock", said(10, 0))
        assertEquals("It is twenty five to eleven", said(10, 35))
        assertEquals("Almost noon", said(11, 58))
        assertEquals("It is quarter to midnight", said(23, 45))
        assertEquals("Just after midnight", said(0, 2))
        assertEquals("It is five past twelve", said(0, 5))
        assertEquals("It is half past twelve", said(12, 30))
    }
}
