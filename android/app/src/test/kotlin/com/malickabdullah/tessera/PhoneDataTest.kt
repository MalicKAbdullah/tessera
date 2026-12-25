package com.malickabdullah.tessera

import android.app.usage.UsageEvents.Event
import com.malickabdullah.tessera.data.ScreenUseSource
import com.malickabdullah.tessera.data.UseEvent
import com.malickabdullah.tessera.designs.habits.HabitLight
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneDataTest {
    private val start = ZonedDateTime.of(2026, 9, 30, 0, 0, 0, 0, ZoneId.of("Europe/Berlin"))

    private fun at(hour: Int, minute: Int) = start.withHour(hour).withMinute(minute).toInstant().toEpochMilli()

    private fun resumed(app: String, time: Long, activity: String = "a") = UseEvent(Event.ACTIVITY_RESUMED, time, app, activity)

    private fun paused(app: String, time: Long, activity: String = "a") = UseEvent(Event.ACTIVITY_PAUSED, time, app, activity)

    private fun summarize(vararg events: UseEvent) = ScreenUseSource.summarize(events.toList(), start, start.plusDays(1), setOf("home"))

    @Test
    fun appTimeFallsIntoItsQuarterHours() {
        val (day, apps) = summarize(resumed("mail", at(9, 10)), paused("mail", at(9, 35)))
        assertEquals(25, day.minutes)
        assertEquals(5 * 60, day.quarters[36])
        assertEquals(15 * 60, day.quarters[37])
        assertEquals(5 * 60, day.quarters[38])
        assertEquals(25 * 60_000L, apps["mail"])
        assertEquals(20, day.minutesBy(9 * 60 + 15))
    }

    @Test
    fun movingBetweenScreensOfOneAppCountsOnce() {
        val (day, apps) = summarize(
            resumed("mail", at(9, 0), "list"),
            resumed("mail", at(9, 5), "message"),
            paused("mail", at(9, 5), "list"),
            paused("mail", at(9, 10), "message"),
        )
        assertEquals(10, day.minutes)
        assertEquals(10 * 60_000L, apps["mail"])
    }

    @Test
    fun homeScreenIsNotCountedAndTheScreenGoingDarkEndsUse() {
        val (day, apps) = summarize(
            resumed("home", at(8, 0)),
            resumed("maps", at(10, 0)),
            UseEvent(Event.SCREEN_NON_INTERACTIVE, at(10, 7)),
        )
        assertEquals(7, day.minutes)
        assertEquals(setOf("maps"), apps.keys)
    }

    @Test
    fun useThatCrossesMidnightCountsOnlyAfterIt() {
        val (day, _) = summarize(resumed("video", at(0, 0) - 10 * 60_000), paused("video", at(0, 20)))
        assertEquals(20, day.minutes)
    }

    @Test
    fun unlocksKeepTheirMinute() {
        val (day, _) = summarize(UseEvent(Event.KEYGUARD_HIDDEN, at(7, 30)), UseEvent(Event.KEYGUARD_HIDDEN, at(12, 0)))
        assertEquals(listOf(450, 720), day.unlocks)
        assertEquals(1, day.unlocksBy(9 * 60))
    }

    @Test
    fun aStreakStandsUntilTheDayIsOver() {
        val today = LocalDate.of(2026, 9, 30)
        val done = setOf(today.minusDays(1), today.minusDays(2), today.minusDays(4))
        assertEquals(2, HabitLight.streak(done, today))
        assertEquals(3, HabitLight.streak(done + today, today))
        assertEquals(0, HabitLight.streak(done, today.plusDays(1)))
    }
}
