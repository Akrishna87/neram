package io.github.akrishna87.screentime

import android.app.usage.UsageEvents.Event
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class UsageTallyTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val date = LocalDate.of(2026, 10, 3)
    private val day = date.toEpochDay()
    private val minute = 60_000L

    private fun at(hour: Int, min: Int) = date.atTime(hour, min).atZone(zone).toInstant().toEpochMilli()
    private fun tally() = UsageTally(at(0, 0), zone, setOf("home"))

    @Test
    fun timeRunsFromResumeToPauseAndSplitsAtTheHour() {
        val t = tally()
        t.add(Event.ACTIVITY_RESUMED, "app", "Main", at(9, 50))
        t.add(Event.ACTIVITY_PAUSED, "app", "Main", at(10, 20))
        val usage = t.finish(at(12, 0)).getValue(day)
        assertEquals(30 * minute, usage.total)
        assertEquals(10 * minute, usage.hourMs[9])
        assertEquals(20 * minute, usage.hourMs[10])
    }

    @Test
    fun aLateStopDoesNotEndANewScreenOfTheSameKind() {
        val t = tally()
        t.add(Event.ACTIVITY_RESUMED, "app", "Video", at(10, 0))
        t.add(Event.ACTIVITY_PAUSED, "app", "Video", at(10, 10))
        t.add(Event.ACTIVITY_RESUMED, "app", "Video", at(10, 10))
        t.add(Event.ACTIVITY_STOPPED, "app", "Video", at(10, 11)) // the first one
        t.add(Event.ACTIVITY_PAUSED, "app", "Video", at(10, 40))
        val usage = t.finish(at(12, 0)).getValue(day)
        assertEquals(40 * minute, usage.total)
        assertEquals(1, usage.opens["app"])
    }

    @Test
    fun aStopWithoutAPauseEndsTheTime() {
        val t = tally()
        t.add(Event.ACTIVITY_RESUMED, "app", "Main", at(10, 0))
        t.add(Event.ACTIVITY_STOPPED, "app", "Main", at(10, 5))
        assertEquals(5 * minute, t.finish(at(12, 0)).getValue(day).total)
    }

    @Test
    fun screenOffEndsTheTimeAndTheHomeScreenIsNotCounted() {
        val t = tally()
        t.add(Event.ACTIVITY_RESUMED, "home", "Launcher", at(9, 0))
        t.add(Event.ACTIVITY_RESUMED, "app", "Main", at(10, 0))
        t.add(Event.SCREEN_NON_INTERACTIVE, "android", "", at(10, 15))
        val usage = t.finish(at(12, 0)).getValue(day)
        assertEquals(mapOf("app" to 15 * minute), usage.foregroundMs.toMap())
    }

    @Test(timeout = 5_000)
    fun aHalfHourClockChangeDoesNotHang() {
        // Lord Howe Island's clocks went back from 2:00 to 1:30 on 5 April 2026.
        val zone = ZoneId.of("Australia/Lord_Howe")
        val from = LocalDateTime.of(2026, 4, 5, 1, 0).atZone(zone).toInstant().toEpochMilli()
        val t = UsageTally(from, zone, emptySet())
        t.add(Event.ACTIVITY_RESUMED, "app", "Main", from)
        t.add(Event.ACTIVITY_PAUSED, "app", "Main", from + 120 * minute)
        assertEquals(120 * minute, t.finish(from + 120 * minute).values.sumOf { it.total })
    }
}
