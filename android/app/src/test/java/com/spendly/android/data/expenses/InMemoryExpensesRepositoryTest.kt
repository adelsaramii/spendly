package com.spendly.android.data.expenses

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Confirms the day-label resolution inside `sampleExpenseList` respects the
 * injected [Clock], which is the contract scr_explist1 relies on for
 * "Today" / "Yesterday" to stay deterministic in snapshot + unit tests.
 */
class InMemoryExpensesRepositoryTest {

    private val fixedClock: Clock = Clock.fixed(
        // Tuesday 2026-11-24, noon UTC.
        Instant.parse("2026-11-24T12:00:00Z"),
        ZoneId.of("UTC"),
    )

    @Test
    fun `sampleExpenseList day labels respect injected clock`() {
        val groups = InMemoryExpensesRepository.sampleExpenseList(fixedClock)

        // Three groups: today, yesterday, a week ago.
        assertEquals(3, groups.size)
        assertEquals(DayLabel.Today, groups[0].dayLabel)
        assertEquals("2026-11-24", groups[0].dateIso)
        assertEquals(DayLabel.Yesterday, groups[1].dayLabel)
        assertEquals("2026-11-23", groups[1].dateIso)
        // One week earlier was Tuesday 2026-11-17.
        assertEquals(DayLabel.Absolute("Tue 17 Nov"), groups[2].dayLabel)
        assertEquals("2026-11-17", groups[2].dateIso)
    }

    @Test
    fun `sampleExpenseList groups contain non-empty expense lists`() {
        val groups = InMemoryExpensesRepository.sampleExpenseList(fixedClock)
        groups.forEach { group ->
            assert(group.expenses.isNotEmpty()) {
                "Expected group ${group.dateIso} to have expenses"
            }
        }
    }
}
