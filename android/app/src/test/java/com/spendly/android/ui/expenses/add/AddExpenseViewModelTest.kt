package com.spendly.android.ui.expenses.add

import app.cash.turbine.test
import com.spendly.android.data.expenses.AddExpenseResult
import com.spendly.android.data.expenses.CategoryDescriptor
import com.spendly.android.data.expenses.DeleteExpenseResult
import com.spendly.android.data.expenses.ExpenseListResult
import com.spendly.android.data.expenses.ExpensesRepository
import com.spendly.android.data.expenses.GetExpenseResult
import com.spendly.android.data.expenses.InMemoryExpensesRepository
import com.spendly.android.data.expenses.MonthlySummaryResult
import com.spendly.android.data.expenses.NewExpenseDraft
import com.spendly.android.data.expenses.UpdateExpenseResult
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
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
 * Verifies the AddExpenseViewModel maps keystrokes + blur + Save taps onto
 * the repository and the one-shot event stream. Mirrors the
 * `ExpenseListViewModelTest` style — StandardTestDispatcher + Turbine on the
 * event flow.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AddExpenseViewModelTest {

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

    private fun repo(addSeed: InMemoryExpensesRepository.AddSeed = InMemoryExpensesRepository.AddSeed.Success) =
        InMemoryExpensesRepository(clock = fixedClock, initialAddSeed = addSeed)

    private fun vm(repo: InMemoryExpensesRepository = repo()) =
        AddExpenseViewModel(expensesRepository = repo, clock = fixedClock)

    @Test
    fun `init loads categories from repo`() = runTest {
        val sut = vm()
        val state = sut.state.value
        assertEquals(6, state.categories.size)
        assertEquals("cat_housing", state.categories.first().id)
        assertEquals(LocalDate.of(2026, 11, 24), state.date)
    }

    @Test
    fun `onAmountChanged parses 12_50 into 1250 cents`() = runTest {
        val sut = vm()
        sut.onAmountChanged("12.50")
        val state = sut.state.value
        assertEquals("12.50", state.amountInput)
        assertEquals(1250L, state.amountCents)
        assertNull(state.amountError)
    }

    @Test
    fun `onAmountChanged with invalid input clears cents and does not surface error until blur`() = runTest {
        val sut = vm()
        sut.onAmountChanged("abc")
        assertNull(sut.state.value.amountCents)
        assertNull(sut.state.value.amountError)

        sut.onAmountBlur()
        assertEquals(AmountError.Invalid, sut.state.value.amountError)
    }

    @Test
    fun `onAmountBlur with empty input surfaces Required error`() = runTest {
        val sut = vm()
        sut.onAmountBlur()
        assertEquals(AmountError.Required, sut.state.value.amountError)
    }

    @Test
    fun `onAmountBlur with zero surfaces NotPositive error`() = runTest {
        val sut = vm()
        sut.onAmountChanged("0")
        sut.onAmountBlur()
        assertEquals(AmountError.NotPositive, sut.state.value.amountError)
    }

    @Test
    fun `onSave with missing amount and category surfaces both Required errors and does not call repo`() = runTest {
        // Spy repo so we can prove the ViewModel's early-return actually
        // skips the repository call; the previous version only asserted the
        // event stream stayed empty, which would silently pass if a future
        // refactor removed the early-return and the repo happened to return
        // Success without emitting a DismissWithSuccess event.
        val spy = SpyExpensesRepository()
        val sut = AddExpenseViewModel(expensesRepository = spy, clock = fixedClock)

        sut.events.test {
            sut.onSave()
            expectNoEvents()
            val state = sut.state.value
            assertEquals(AmountError.Required, state.amountError)
            assertEquals(CategoryError.Required, state.categoryError)
            assertFalse(state.isSaving)
        }
        assertEquals(
            "addExpense should not be called when the form is invalid",
            0,
            spy.addExpenseCallCount,
        )
    }

    @Test
    fun `onSave with valid draft calls repo and emits DismissWithSuccess`() = runTest {
        val backing = repo()
        val sut = vm(backing)

        sut.onAmountChanged("12.50")
        sut.onCategorySelected("cat_dining")
        sut.onNoteChanged("Lunch")

        sut.events.test {
            sut.onSave()
            advanceUntilIdle()
            assertEquals(AddExpenseEvent.DismissWithSuccess, awaitItem())
        }
        assertFalse(sut.state.value.isSaving)
    }

    @Test
    fun `onSave with repo returning NetworkError sets globalError Network`() = runTest {
        val backing = repo(InMemoryExpensesRepository.AddSeed.NetworkError)
        val sut = vm(backing)

        sut.onAmountChanged("5.00")
        sut.onCategorySelected("cat_misc")

        sut.events.test {
            sut.onSave()
            advanceUntilIdle()
            expectNoEvents()
        }
        val state = sut.state.value
        assertEquals(AddExpenseGlobalError.Network, state.globalError)
        assertFalse(state.isSaving)
    }

    @Test
    fun `onSave with repo returning ServerError sets globalError Server`() = runTest {
        val backing = repo(InMemoryExpensesRepository.AddSeed.ServerError)
        val sut = vm(backing)

        sut.onAmountChanged("5.00")
        sut.onCategorySelected("cat_misc")

        sut.events.test {
            sut.onSave()
            advanceUntilIdle()
            expectNoEvents()
        }
        val state = sut.state.value
        assertEquals(AddExpenseGlobalError.Server, state.globalError)
        assertFalse(state.isSaving)
    }

    @Test
    fun `onClose emits DismissCancelled`() = runTest {
        val sut = vm()
        sut.events.test {
            sut.onClose()
            assertEquals(AddExpenseEvent.DismissCancelled, awaitItem())
        }
    }

    @Test
    fun `canSubmit is false while isSaving is true even with valid form`() = runTest {
        // Use a seed that leaves the ViewModel in isSaving=true forever is
        // overkill; instead directly observe canSubmit on a valid-but-saving
        // snapshot.
        val state = AddExpenseUiState(
            amountInput = "10.00",
            amountCents = 1000L,
            selectedCategoryId = "cat_dining",
            isSaving = true,
        )
        assertFalse(state.canSubmit)
    }

    @Test
    fun `canSubmit requires positive amount and category`() = runTest {
        assertTrue(
            AddExpenseUiState(amountCents = 100L, selectedCategoryId = "cat_misc").canSubmit,
        )
        assertFalse(AddExpenseUiState(amountCents = 0L, selectedCategoryId = "cat_misc").canSubmit)
        assertFalse(AddExpenseUiState(amountCents = 100L, selectedCategoryId = null).canSubmit)
        assertFalse(AddExpenseUiState(amountCents = null, selectedCategoryId = "cat_misc").canSubmit)
    }

    @Test
    fun `onCategorySelected clears categoryError`() = runTest {
        val sut = vm()
        sut.onSave() // surfaces the Required errors
        assertNotNull(sut.state.value.categoryError)

        sut.onCategorySelected("cat_dining")
        assertNull(sut.state.value.categoryError)
    }

    /**
     * Minimal spy over [ExpensesRepository] that counts [addExpense] calls.
     * Only used by the "does not call repo when form is invalid" test — all
     * the happy-path tests still use the real [InMemoryExpensesRepository]
     * so we exercise its prepend behaviour end-to-end.
     */
    private class SpyExpensesRepository(
        private val categories: List<CategoryDescriptor> =
            InMemoryExpensesRepository.ADD_EXPENSE_CATEGORIES,
    ) : ExpensesRepository {
        var addExpenseCallCount: Int = 0
            private set

        private val summary = MutableStateFlow<MonthlySummaryResult>(MonthlySummaryResult.Loading)
        private val list = MutableStateFlow<ExpenseListResult>(ExpenseListResult.Loading)

        override fun monthlySummary(): Flow<MonthlySummaryResult> = summary.asStateFlow()
        override suspend fun refresh() = Unit
        override fun expenses(): Flow<ExpenseListResult> = list.asStateFlow()
        override suspend fun refreshList() = Unit
        override fun categories(): List<CategoryDescriptor> = categories
        override suspend fun addExpense(draft: NewExpenseDraft): AddExpenseResult {
            addExpenseCallCount += 1
            return AddExpenseResult.Success("exp_spy_$addExpenseCallCount")
        }
        override suspend fun getExpense(id: String): GetExpenseResult = GetExpenseResult.NotFound
        override suspend fun updateExpense(
            id: String,
            draft: NewExpenseDraft,
        ): UpdateExpenseResult = UpdateExpenseResult.ServerError
        override suspend fun deleteExpense(id: String): DeleteExpenseResult =
            DeleteExpenseResult.ServerError
    }
}
