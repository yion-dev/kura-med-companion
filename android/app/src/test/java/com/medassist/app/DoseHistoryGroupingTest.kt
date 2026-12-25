package com.medassist.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class DoseHistoryGroupingTest {

    @Test
    fun groupsPreviousDaysCleanlyAndMarksCurrentWeekDays() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 23, 14, 0, 0) // Wednesday
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = cal.timeInMillis
        val oneDayMs = 24L * 60L * 60L * 1000L

        val history = listOf(
            DoseLogEntry("1", "Paracetamol", "500 mg", "Morning", nowMs - 4 * 3600_000L), // Today
            DoseLogEntry("1", "Paracetamol", "500 mg", "Evening", nowMs - oneDayMs), // Yesterday (Tue)
            DoseLogEntry("2", "Ibuprofen", "400 mg", "Morning", nowMs - oneDayMs - 6 * 3600_000L), // Yesterday (Tue)
            DoseLogEntry("2", "Ibuprofen", "400 mg", "Morning", nowMs - 2 * oneDayMs), // Mon, Dec 21
        )

        val groups = DoseHistoryHelper.groupByDay(history, nowMs)
        assertEquals(3, groups.size)
        assertEquals("Today", groups[0].displayLabel)
        assertEquals(1, groups[0].entries.size)
        assertEquals("Yesterday", groups[1].displayLabel)
        assertEquals(2, groups[1].entries.size)
        assertEquals("Mon, Dec 21", groups[2].displayLabel)

        val weekDays = DoseHistoryHelper.currentWeekDaysWithLogs(history, nowMs)
        // Mon=1, Tue=2, Wed=3
        assertTrue(1 in weekDays && 2 in weekDays && 3 in weekDays)

        val shared = DoseHistoryHelper.buildShareableLogText(history, "Yion", nowMs)
        assertTrue(shared.contains("Yesterday"))
        assertTrue(shared.contains("Ibuprofen (400 mg)"))
        assertTrue(shared.contains("Mon, Dec 21"))
    }
}
