package com.spendly.android.data.expenses

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `getExpense Success returns the seeded expense`() = runTest {
        val repo = InMemoryExpensesRepository(clock = fixedClock)
        repo.refreshList()
        val result = repo.getExpense("exp_001")
        assertTrue(result is GetExpenseResult.Success)
        val found = (result as GetExpenseResult.Success).expense
        assertEquals("exp_001", found.id)
        assertEquals(1_650L, found.amountCents)
        assertEquals("cat_dining", found.categoryId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `getExpense returns NotFound when id is unknown`() = runTest {
        val repo = InMemoryExpensesRepository(clock = fixedClock)
        repo.refreshList()
        val result = repo.getExpense("exp_unknown")
        assertEquals(GetExpenseResult.NotFound, result)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `getExpense NetworkError seed short-circuits regardless of list state`() = runTest {
        val repo = InMemoryExpensesRepository(
            clock = fixedClock,
            initialGetSeed = InMemoryExpensesRepository.GetSeed.NetworkError,
        )
        assertEquals(GetExpenseResult.NetworkError, repo.getExpense("exp_001"))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `updateExpense Success replaces row in the day group`() = runTest {
        val repo = InMemoryExpensesRepository(clock = fixedClock)
        repo.refreshList()

        val result = repo.updateExpense(
            id = "exp_001",
            draft = NewExpenseDraft(
                amountCents = 9_999L,
                currencyCode = "USD",
                categoryId = "cat_dining",
                dateIso = "2026-11-24",
                note = "Updated note",
            ),
        )
        assertTrue(result is UpdateExpenseResult.Success)

        val data = (repo.expenses() as kotlinx.coroutines.flow.StateFlow<ExpenseListResult>)
            .value as ExpenseListResult.Data
        val updated = data.groups.flatMap { it.expenses }.first { it.id == "exp_001" }
        assertEquals(9_999L, updated.amountCents)
        assertEquals("Updated note", updated.note)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `updateExpense NetworkError leaves the list untouched`() = runTest {
        val repo = InMemoryExpensesRepository(
            clock = fixedClock,
            initialUpdateSeed = InMemoryExpensesRepository.UpdateSeed.NetworkError,
        )
        repo.refreshList()
        val draft = NewExpenseDraft(
            amountCents = 9_999L,
            currencyCode = "USD",
            categoryId = "cat_dining",
            dateIso = "2026-11-24",
            note = "Would-be update",
        )
        val result = repo.updateExpense("exp_001", draft)
        assertEquals(UpdateExpenseResult.NetworkError, result)

        val data = (repo.expenses() as kotlinx.coroutines.flow.StateFlow<ExpenseListResult>)
            .value as ExpenseListResult.Data
        val row = data.groups.flatMap { it.expenses }.first { it.id == "exp_001" }
        assertEquals("original amount should be unchanged", 1_650L, row.amountCents)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `deleteExpense Success drops the row from its day group`() = runTest {
        val repo = InMemoryExpensesRepository(clock = fixedClock)
        repo.refreshList()

        val result = repo.deleteExpense("exp_001")
        assertEquals(DeleteExpenseResult.Success, result)

        val data = (repo.expenses() as kotlinx.coroutines.flow.StateFlow<ExpenseListResult>)
            .value as ExpenseListResult.Data
        val allIds = data.groups.flatMap { it.expenses }.map { it.id }
        assertFalse(allIds.contains("exp_001"))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `deleteExpense leaves zero-length groups out of the list`() = runTest {
        val repo = InMemoryExpensesRepository(clock = fixedClock)
        repo.refreshList()
        val data = (repo.expenses() as kotlinx.coroutines.flow.StateFlow<ExpenseListResult>)
            .value as ExpenseListResult.Data
        // Third group has three rows; delete all of them and the group should vanish.
        val third = data.groups[2]
        third.expenses.forEach { repo.deleteExpense(it.id) }

        val after = (repo.expenses() as kotlinx.coroutines.flow.StateFlow<ExpenseListResult>)
            .value as ExpenseListResult.Data
        assertEquals(2, after.groups.size)
        assertNull(after.groups.firstOrNull { it.dateIso == third.dateIso })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `deleteExpense NetworkError is a no-op on the list`() = runTest {
        val repo = InMemoryExpensesRepository(
            clock = fixedClock,
            initialDeleteSeed = InMemoryExpensesRepository.DeleteSeed.NetworkError,
        )
        repo.refreshList()
        val before = (repo.expenses() as kotlinx.coroutines.flow.StateFlow<ExpenseListResult>)
            .value as ExpenseListResult.Data

        assertEquals(DeleteExpenseResult.NetworkError, repo.deleteExpense("exp_001"))

        val after = (repo.expenses() as kotlinx.coroutines.flow.StateFlow<ExpenseListResult>)
            .value as ExpenseListResult.Data
        assertEquals(before.groups.flatMap { it.expenses }.size, after.groups.flatMap { it.expenses }.size)
        assertNotNull(after.groups.flatMap { it.expenses }.firstOrNull { it.id == "exp_001" })
    }
}
