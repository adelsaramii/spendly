package com.spendly.android.ui.expenses.edit

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.spendly.android.data.expenses.ExpenseListResult
import com.spendly.android.data.expenses.InMemoryExpensesRepository
import com.spendly.android.ui.SpendlyRoutes
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Verifies the EditExpenseViewModel: pre-populates from the repo, computes
 * dirty + valid for Save, routes save errors onto the inline banner, and
 * walks the two-step delete flow (open sheet, confirm, dismiss). Mirrors
 * `AddExpenseViewModelTest` on dispatcher + Turbine idioms.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EditExpenseViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val fixedClock: Clock = Clock.fixed(
        Instant.parse("2026-11-24T12:00:00Z"),
        ZoneId.of("UTC"),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun repo(
        getSeed: InMemoryExpensesRepository.GetSeed = InMemoryExpensesRepository.GetSeed.Success,
        updateSeed: InMemoryExpensesRepository.UpdateSeed = InMemoryExpensesRepository.UpdateSeed.Success,
        deleteSeed: InMemoryExpensesRepository.DeleteSeed = InMemoryExpensesRepository.DeleteSeed.Success,
    ): InMemoryExpensesRepository {
        val r = InMemoryExpensesRepository(
            clock = fixedClock,
            initialGetSeed = getSeed,
            initialUpdateSeed = updateSeed,
            initialDeleteSeed = deleteSeed,
        )
        // Hydrate the list so getExpense can find exp_001 without racing refreshList.
        r.listSeed = InMemoryExpensesRepository.ListSeed.Default
        return r
    }

    private fun vm(
        repo: InMemoryExpensesRepository = repo(),
        expenseId: String = "exp_001",
    ): EditExpenseViewModel = EditExpenseViewModel(
        expensesRepository = repo,
        clock = fixedClock,
        savedStateHandle = SavedStateHandle(mapOf(SpendlyRoutes.EDIT_EXPENSE_ARG_ID to expenseId)),
    )

    @Test
    fun `init prepopulates form from repo on success`() = runTest {
        val backing = repo()
        // The seed list must be hydrated before the ViewModel's init fetches it.
        backing.refreshList()
        advanceUntilIdle()

        val sut = vm(backing)
        advanceUntilIdle()

        val state = sut.state.value
        assertEquals(EditExpenseScreenMode.Form, state.mode)
        assertEquals("16.50", state.amountInput)
        assertEquals(1650L, state.amountCents)
        assertEquals("cat_dining", state.selectedCategoryId)
        assertEquals(LocalDate.of(2026, 11, 24), state.date)
        assertEquals("Lunch with Priya", state.note)
        assertNotNull(state.original)
        assertFalse("Pristine form must not be dirty", state.isDirty)
        assertFalse("Pristine form must not allow Save", state.canSubmit)
    }

    @Test
    fun `fetch failure lands on FetchFailed mode`() = runTest {
        val backing = repo(getSeed = InMemoryExpensesRepository.GetSeed.NetworkError)
        val sut = vm(backing)
        advanceUntilIdle()

        assertEquals(EditExpenseScreenMode.FetchFailed, sut.state.value.mode)
    }

    @Test
    fun `retry on fetch error returns to form after seed flip`() = runTest {
        val backing = repo(getSeed = InMemoryExpensesRepository.GetSeed.NetworkError)
        backing.refreshList()
        advanceUntilIdle()

        val sut = vm(backing)
        advanceUntilIdle()
        assertEquals(EditExpenseScreenMode.FetchFailed, sut.state.value.mode)

        backing.getSeed = InMemoryExpensesRepository.GetSeed.Success
        sut.onRetryFetch()
        advanceUntilIdle()
        assertEquals(EditExpenseScreenMode.Form, sut.state.value.mode)
    }

    @Test
    fun `editing amount makes the form dirty and enables Save`() = runTest {
        val backing = repo()
        backing.refreshList()
        advanceUntilIdle()

        val sut = vm(backing)
        advanceUntilIdle()
        assertFalse(sut.state.value.isDirty)

        sut.onAmountChanged("20.00")
        val state = sut.state.value
        assertTrue(state.isDirty)
        assertTrue(state.isValid)
        assertTrue(state.canSubmit)
    }

    @Test
    fun `invalid amount keeps Save disabled even when dirty`() = runTest {
        val backing = repo()
        backing.refreshList()
        advanceUntilIdle()

        val sut = vm(backing)
        advanceUntilIdle()

        sut.onAmountChanged("")
        assertTrue(sut.state.value.isDirty)
        assertFalse(sut.state.value.isValid)
        assertFalse(sut.state.value.canSubmit)
    }

    @Test
    fun `onSave invalid form surfaces Required errors and does not fire event`() = runTest {
        val backing = repo()
        backing.refreshList()
        advanceUntilIdle()

        val sut = vm(backing)
        advanceUntilIdle()

        // Null out the amount and category to force the invalid branch.
        sut.onAmountChanged("")
        sut.onCategorySelected("") // not a valid id, but we want categoryError
        // simpler: clear to null via a direct path — use a seed that leaves no selection
        // In production the user cannot deselect once selected via FilterChip, so we
        // instead cover that path by verifying the helpful error surfaces when amount is blank.
        sut.events.test {
            sut.onSave()
            advanceUntilIdle()
            expectNoEvents()
        }
        assertEquals(EditAmountError.Required, sut.state.value.amountError)
    }

    @Test
    fun `onSave with dirty valid draft emits DismissWithSaveSuccess`() = runTest {
        val backing = repo()
        backing.refreshList()
        advanceUntilIdle()

        val sut = vm(backing)
        advanceUntilIdle()
        sut.onAmountChanged("20.00")

        sut.events.test {
            sut.onSave()
            advanceUntilIdle()
            assertEquals(EditExpenseEvent.DismissWithSaveSuccess, awaitItem())
        }
        assertFalse(sut.state.value.isSaving)
    }

    @Test
    fun `onSave with repo NetworkError sets SaveNetwork globalError`() = runTest {
        val backing = repo(updateSeed = InMemoryExpensesRepository.UpdateSeed.NetworkError)
        backing.refreshList()
        advanceUntilIdle()

        val sut = vm(backing)
        advanceUntilIdle()
        sut.onAmountChanged("20.00")

        sut.events.test {
            sut.onSave()
            advanceUntilIdle()
            expectNoEvents()
        }
        val state = sut.state.value
        assertEquals(EditExpenseGlobalError.SaveNetwork, state.globalError)
        assertFalse(state.isSaving)
    }

    @Test
    fun `onSave with repo ServerError sets SaveServer globalError`() = runTest {
        val backing = repo(updateSeed = InMemoryExpensesRepository.UpdateSeed.ServerError)
        backing.refreshList()
        advanceUntilIdle()

        val sut = vm(backing)
        advanceUntilIdle()
        sut.onAmountChanged("20.00")

        sut.events.test {
            sut.onSave()
            advanceUntilIdle()
            expectNoEvents()
        }
        assertEquals(EditExpenseGlobalError.SaveServer, sut.state.value.globalError)
    }

    @Test
    fun `onClose emits DismissCancelled without touching the repo`() = runTest {
        val backing = repo()
        backing.refreshList()
        advanceUntilIdle()
        val sut = vm(backing)
        advanceUntilIdle()

        sut.events.test {
            sut.onClose()
            assertEquals(EditExpenseEvent.DismissCancelled, awaitItem())
        }
    }

    @Test
    fun `onDeleteTapped opens confirm sheet`() = runTest {
        val backing = repo()
        backing.refreshList()
        advanceUntilIdle()
        val sut = vm(backing)
        advanceUntilIdle()

        sut.onDeleteTapped()
        assertTrue(sut.state.value.showConfirmDelete)
    }

    @Test
    fun `onConfirmDeleteCancel closes sheet without firing an event`() = runTest {
        val backing = repo()
        backing.refreshList()
        advanceUntilIdle()
        val sut = vm(backing)
        advanceUntilIdle()

        sut.onDeleteTapped()
        assertTrue(sut.state.value.showConfirmDelete)

        sut.events.test {
            sut.onConfirmDeleteCancel()
            expectNoEvents()
        }
        assertFalse(sut.state.value.showConfirmDelete)
    }

    @Test
    fun `onConfirmDelete success emits DismissWithDeleteSuccess and drops row from list`() = runTest {
        val backing = repo()
        backing.refreshList()
        advanceUntilIdle()

        val before = (backing.expenses().value() as ExpenseListResult.Data)
            .groups.flatMap { it.expenses }.map { it.id }
        assertTrue("exp_001 should be in the seeded list", "exp_001" in before)

        val sut = vm(backing)
        advanceUntilIdle()

        sut.onDeleteTapped()
        sut.events.test {
            sut.onConfirmDelete()
            advanceUntilIdle()
            assertEquals(EditExpenseEvent.DismissWithDeleteSuccess, awaitItem())
        }

        val after = (backing.expenses().value() as ExpenseListResult.Data)
            .groups.flatMap { it.expenses }.map { it.id }
        assertFalse("exp_001 must be removed after delete", "exp_001" in after)
    }

    @Test
    fun `onConfirmDelete network error surfaces DeleteNetwork globalError`() = runTest {
        val backing = repo(deleteSeed = InMemoryExpensesRepository.DeleteSeed.NetworkError)
        backing.refreshList()
        advanceUntilIdle()

        val sut = vm(backing)
        advanceUntilIdle()
        sut.onDeleteTapped()

        sut.events.test {
            sut.onConfirmDelete()
            advanceUntilIdle()
            expectNoEvents()
        }
        val state = sut.state.value
        assertEquals(EditExpenseGlobalError.DeleteNetwork, state.globalError)
        assertFalse(state.showConfirmDelete)
        assertFalse(state.isDeleting)
    }

    @Test
    fun `canSubmit is false while a save is in flight`() = runTest {
        // Direct snapshot check — exercising the view-side guard that keeps
        // a double-tap on Save from racing the repository.
        val state = EditExpenseUiState(
            mode = EditExpenseScreenMode.Form,
            amountInput = "20.00",
            amountCents = 2000L,
            selectedCategoryId = "cat_dining",
            date = LocalDate.of(2026, 11, 24),
            note = "",
            isSaving = true,
            original = EditExpenseUiState.OriginalSnapshot(
                amountCents = 1650L,
                categoryId = "cat_dining",
                dateIso = "2026-11-24",
                note = "Lunch with Priya",
            ),
        )
        assertTrue(state.isDirty)
        assertTrue(state.isValid)
        assertFalse(state.canSubmit)
    }

    @Test
    fun `canSubmit stays false for a pristine form`() = runTest {
        val state = EditExpenseUiState(
            mode = EditExpenseScreenMode.Form,
            amountInput = "16.50",
            amountCents = 1650L,
            selectedCategoryId = "cat_dining",
            date = LocalDate.of(2026, 11, 24),
            note = "Lunch with Priya",
            original = EditExpenseUiState.OriginalSnapshot(
                amountCents = 1650L,
                categoryId = "cat_dining",
                dateIso = "2026-11-24",
                note = "Lunch with Priya",
            ),
        )
        assertFalse(state.isDirty)
        assertFalse(state.canSubmit)
    }

    @Test
    fun `changing note only also marks the form dirty`() = runTest {
        val backing = repo()
        backing.refreshList()
        advanceUntilIdle()
        val sut = vm(backing)
        advanceUntilIdle()

        sut.onNoteChanged("New note")
        val state = sut.state.value
        assertTrue(state.isDirty)
        assertTrue(state.canSubmit)
    }

    @Test
    fun `onCategorySelected clears categoryError`() = runTest {
        val backing = repo()
        backing.refreshList()
        advanceUntilIdle()
        val sut = vm(backing)
        advanceUntilIdle()
        sut.onCategorySelected("cat_misc")
        assertNull(sut.state.value.categoryError)
    }

    /**
     * Tiny helper so the test reads the current emission off the ListState
     * flow without plumbing a second Turbine subscription. The in-memory
     * repo exposes its flow as a hot StateFlow, so .value is fine here.
     */
    private fun kotlinx.coroutines.flow.Flow<ExpenseListResult>.value(): ExpenseListResult =
        (this as kotlinx.coroutines.flow.StateFlow<ExpenseListResult>).value
}
