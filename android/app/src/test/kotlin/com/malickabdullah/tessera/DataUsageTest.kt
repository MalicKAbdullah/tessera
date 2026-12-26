package com.malickabdullah.tessera

import com.malickabdullah.tessera.data.DataUsage
import com.malickabdullah.tessera.data.TrafficCounters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DataUsageTest {
    private val zone = ZoneId.of("Asia/Karachi")
    private val nine = ZonedDateTime.of(2026, 12, 26, 9, 10, 0, 0, zone)
    private val start = DataUsage.advance(null, TrafficCounters(4, 900_000_000, 100_000_000), nine)

    private fun total(ledger: DataUsage.Ledger, at: ZonedDateTime) = ledger.history.on(at.toLocalDate()).sumOf { it.bytes }

    @Test
    fun trafficFromBeforeTheFirstReadingIsNotClaimed() {
        assertEquals(0, total(start, nine))
        assertFalse(start.history.covers(nine.toLocalDate(), zone))
        assertTrue(start.history.covers(nine.toLocalDate().plusDays(1), zone))
    }

    @Test
    fun trafficLandsInItsHourAndSmallAmountsWaitToBeCounted() {
        val same = DataUsage.advance(start, TrafficCounters(4, 900_300_000, 100_000_000), nine.plusMinutes(1))
        assertSame(start, same)
        val more = DataUsage.advance(same, TrafficCounters(4, 905_000_000, 101_000_000), nine.plusMinutes(2))
        val later = DataUsage.advance(more, TrafficCounters(4, 925_000_000, 101_000_000), nine.plusHours(1))
        assertEquals(listOf(9 to 5_000_000L, 10 to 20_000_000L), later.history.hours.map { it.start.hour to it.bytes })
        assertEquals(1_000_000, later.history.hours.sumOf { it.mobileBytes })
    }

    @Test
    fun aRestartStartsTheCountersAgain() {
        val after = DataUsage.advance(start, TrafficCounters(5, 7_000_000, 0), nine.plusMinutes(5))
        assertEquals(7_000_000, total(after, nine))
        // Even when the new counters have already passed the old ones.
        val far = DataUsage.advance(start, TrafficCounters(5, 950_000_000, 0), nine.plusMinutes(5))
        assertEquals(950_000_000, total(far, nine))
    }

    @Test
    fun oldDaysAreForgotten() {
        val day1 = DataUsage.advance(start, TrafficCounters(4, 910_000_000, 100_000_000), nine)
        val day4 = DataUsage.advance(day1, TrafficCounters(4, 920_000_000, 100_000_000), nine.plusDays(3))
        assertEquals(listOf(10_000_000L), day4.history.hours.map { it.bytes })
    }
}
