package com.gymvip.mobile.features.journal

import kotlinx.datetime.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class JournalExperienceLogicTest {
    @Test
    fun weeklyActivityCountsDistinctActiveDaysOnlyWithinTheCurrentWeek() {
        val monday = LocalDate(2026, 11, 23)
        val days = listOf(
            activeDay("2026-11-23"),
            activeDay("2026-11-25"),
            activeDay("2026-11-29"),
            activeDay("2026-11-30"),
            JournalDay("2026-11-24", emptyList(), emptyList())
        )

        assertEquals(3, journalWeeklyActivityCount(days, LocalDate(2026, 11, 26)))
        assertEquals(1, journalWeeklyActivityCount(days, LocalDate(2026, 11, 30)))
    }

    @Test
    fun heatLevelIsZeroWithoutActivityAndCapsAtFourItems() {
        assertEquals(0, journalHeatLevel(null))
        assertEquals(0, journalHeatLevel(JournalDay("2026-11-28", emptyList(), emptyList())))
        assertEquals(1, journalHeatLevel(activeDay("2026-11-28")))
        val busy = JournalDay("2026-11-28", List(5) { entry("id-$it", "2026-11-28") }, emptyList())
        assertEquals(4, journalHeatLevel(busy))
    }

    @Test
    fun achievementsUseDistinctDaysAndSevenDayStreak() {
        val today = LocalDate(2026, 11, 28)
        val days = (0..6).map { offset -> activeDay(today.minus(offset, DateTimeUnit.DAY).toString()) }
        val achievements = journalAchievements(days, today).associateBy { it.id }

        assertTrue(achievements.getValue("first").unlocked)
        assertTrue(achievements.getValue("three-day").unlocked)
        assertTrue(achievements.getValue("streak-seven").unlocked)
        assertFalse(achievements.getValue("ten-days").unlocked)
    }

    private fun activeDay(date: String): JournalDay = JournalDay(date, listOf(entry("entry-$date", date)), emptyList())

    private fun entry(id: String, date: String) = JournalEntry(
        id = id,
        clientSyncId = id,
        date = date,
        startTime = "08:00",
        durationMinutes = 45,
        type = "Fuerza",
        createdAt = "2026-11-28T08:00:00Z",
        updatedAt = "2026-11-28T08:45:00Z"
    )
}
