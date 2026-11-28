package com.spendly.android.ui.categories

import app.cash.turbine.test
import com.spendly.android.data.categories.AddCategoryResult
import com.spendly.android.data.categories.CategoriesRepository
import com.spendly.android.data.categories.CategoriesResult
import com.spendly.android.data.categories.Category
import com.spendly.android.data.categories.DeleteCategoryResult
import com.spendly.android.data.categories.InMemoryCategoriesRepository
import com.spendly.android.data.categories.RenameCategoryResult
import com.spendly.android.data.expenses.CategoryHue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
 * Covers every state transition + one-shot event the Categories screen
 * (scr_catlist1) depends on:
 *
 *   - initial Loading frame
 *   - Loading -> Data projection with hydrated items
 *   - Loading -> Empty projection when the repo returns zero rows
 *   - Loading -> Error projection
 *   - Error -> retry round-trips back to Data
 *   - Back request emits BackRequested one-shot event
 *   - onAddTapped opens the Add dialog with an empty draft
 *   - onAddTapped is gated by Loading/Error/inFlight
 *   - onRenameTapped prefills the dialog with the row's current name
 *   - onDeleteTapped opens the destructive confirm with the row's name
 *   - onDraftNameChange clears inline errors eagerly
 *   - onDismissDialog closes the dialog (no-op if inFlight)
 *   - Add: empty submit sets Required inline error without a repo call
 *   - Add: Success closes the dialog
 *   - Add: DuplicateName surfaces inline inside the dialog
 *   - Add: NetworkError closes the dialog + raises transient error
 *   - Rename: same-name shortcut skips the repo call
 *   - Rename: Success closes the dialog
 *   - Rename: DuplicateName surfaces inline inside the dialog
 *   - Delete: Success closes the dialog
 *   - Delete: NetworkError raises transient error
 *   - inFlight guards against double-submits
 *   - End-to-end sanity check with the real in-memory stub
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CategoriesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /**
     * Deterministic in-memory repository driven directly by the test.
     * Lets each case control which CategoriesResult is observed and
     * which AddCategory/Rename/Delete outcome the next call returns.
     *
     * Add/rename/delete calls block on a [CompletableDeferred] so tests
     * can assert `inFlight = true` before the write resolves. By
     * default the latch is pre-completed (no block).
     */
    private class FakeCategoriesRepository(
        initial: CategoriesResult = CategoriesResult.Loading,
    ) : CategoriesRepository {
        private val _state = MutableStateFlow(initial)
        override val categories: StateFlow<CategoriesResult> = _state.asStateFlow()

        var addResult: AddCategoryResult = AddCategoryResult.Success
        var renameResult: RenameCategoryResult = RenameCategoryResult.Success
        var deleteResult: DeleteCategoryResult = DeleteCategoryResult.Success

        /** Set non-null before a call to make it suspend until the latch completes. */
        var writeLatch: CompletableDeferred<Unit>? = null

        var refreshCalls: Int = 0
        var lastAddName: String? = null
        var lastRenameName: String? = null
        var lastRenameId: String? = null
        var lastDeleteId: String? = null

        fun emit(result: CategoriesResult) { _state.update { result } }

        override suspend fun refresh() {
            refreshCalls += 1
            emit(CategoriesResult.Data(SAMPLE_ITEMS))
        }

        override suspend fun addCategory(name: String): AddCategoryResult {
            lastAddName = name
            writeLatch?.await()
            return addResult
        }

        override suspend fun renameCategory(id: String, name: String): RenameCategoryResult {
            lastRenameId = id
            lastRenameName = name
            writeLatch?.await()
            return renameResult
        }

        override suspend fun deleteCategory(id: String): DeleteCategoryResult {
            lastDeleteId = id
            writeLatch?.await()
            return deleteResult
        }
    }

    private fun vm(repo: CategoriesRepository = FakeCategoriesRepository()): CategoriesViewModel =
        CategoriesViewModel(categoriesRepository = repo)

    @Test
    fun `initial state is Loading with no dialog and no transient error`() =
        runTest(testDispatcher) {
            val sut = vm()
            runCurrent()

            val state = sut.state.value
            assertEquals(CategoriesMode.Loading, state.mode)
            assertNull("Dialog must start closed", state.pendingDialog)
            assertFalse("inFlight must start false", state.inFlight)
            assertNull("No transient error at rest", state.transientError)
        }

    @Test
    fun `Data emission with items projects CategoriesMode Data in row order`() =
        runTest(testDispatcher) {
            val repo = FakeCategoriesRepository()
            val sut = vm(repo)
            runCurrent()

            repo.emit(CategoriesResult.Data(SAMPLE_ITEMS))
            advanceUntilIdle()

            val mode = sut.state.value.mode
            assertTrue(mode is CategoriesMode.Data)
            assertEquals(SAMPLE_ITEMS, (mode as CategoriesMode.Data).items)
        }

    @Test
    fun `Data emission with an empty list projects CategoriesMode Empty`() =
        runTest(testDispatcher) {
            val repo = FakeCategoriesRepository()
            val sut = vm(repo)
            runCurrent()

            repo.emit(CategoriesResult.Data(emptyList()))
            advanceUntilIdle()

            assertEquals(CategoriesMode.Empty, sut.state.value.mode)
        }

    @Test
    fun `Error emission projects CategoriesMode Error with the reason`() =
        runTest(testDispatcher) {
            val repo = FakeCategoriesRepository()
            val sut = vm(repo)
            runCurrent()

            repo.emit(CategoriesResult.Error("network"))
            advanceUntilIdle()

            val mode = sut.state.value.mode
            assertTrue(mode is CategoriesMode.Error)
            assertEquals("network", (mode as CategoriesMode.Error).reason)
        }

    @Test
    fun `onRetry triggers a repository refresh that round-trips back to Data`() =
        runTest(testDispatcher) {
            val repo = FakeCategoriesRepository()
            val sut = vm(repo)
            runCurrent()
            repo.emit(CategoriesResult.Error("network"))
            advanceUntilIdle()
            assertTrue(sut.state.value.mode is CategoriesMode.Error)

            sut.onRetry()
            advanceUntilIdle()

            assertEquals(1, repo.refreshCalls)
            assertTrue(sut.state.value.mode is CategoriesMode.Data)
        }

    @Test
    fun `onBackRequested emits BackRequested`() = runTest(testDispatcher) {
        val sut = vm()
        runCurrent()

        sut.events.test {
            sut.onBackRequested()
            assertEquals(CategoriesEvent.BackRequested, awaitItem())
        }
    }

    @Test
    fun `onAddTapped opens the Add dialog with an empty draft`() = runTest(testDispatcher) {
        val repo = FakeCategoriesRepository()
        val sut = vm(repo)
        runCurrent()
        repo.emit(CategoriesResult.Data(SAMPLE_ITEMS))
        advanceUntilIdle()

        sut.onAddTapped()
        runCurrent()

        val dialog = sut.state.value.pendingDialog
        assertTrue(dialog is CategoryDialog.Add)
        assertEquals("", (dialog as CategoryDialog.Add).draftName)
        assertNull(dialog.error)
    }

    @Test
    fun `onAddTapped is a no-op while Loading`() = runTest(testDispatcher) {
        val sut = vm()
        runCurrent()

        sut.onAddTapped()
        runCurrent()

        assertNull(sut.state.value.pendingDialog)
    }

    @Test
    fun `onAddTapped is a no-op while Error`() = runTest(testDispatcher) {
        val repo = FakeCategoriesRepository()
        val sut = vm(repo)
        runCurrent()
        repo.emit(CategoriesResult.Error("network"))
        advanceUntilIdle()

        sut.onAddTapped()
        runCurrent()

        assertNull(sut.state.value.pendingDialog)
    }

    @Test
    fun `onRenameTapped prefills the dialog with the target name`() =
        runTest(testDispatcher) {
            val repo = FakeCategoriesRepository()
            val sut = vm(repo)
            runCurrent()
            repo.emit(CategoriesResult.Data(SAMPLE_ITEMS))
            advanceUntilIdle()

            sut.onRenameTapped("cat_groceries")
            runCurrent()

            val dialog = sut.state.value.pendingDialog
            assertTrue(dialog is CategoryDialog.Rename)
            val renameDialog = dialog as CategoryDialog.Rename
            assertEquals("cat_groceries", renameDialog.categoryId)
            assertEquals("Groceries", renameDialog.categoryOriginalName)
            assertEquals("Groceries", renameDialog.draftName)
            assertNull(renameDialog.error)
        }

    @Test
    fun `onRenameTapped with an unknown id is a no-op`() = runTest(testDispatcher) {
        val repo = FakeCategoriesRepository()
        val sut = vm(repo)
        runCurrent()
        repo.emit(CategoriesResult.Data(SAMPLE_ITEMS))
        advanceUntilIdle()

        sut.onRenameTapped("cat_does_not_exist")
        runCurrent()

        assertNull(sut.state.value.pendingDialog)
    }

    @Test
    fun `onDeleteTapped opens the destructive confirm with the row name`() =
        runTest(testDispatcher) {
            val repo = FakeCategoriesRepository()
            val sut = vm(repo)
            runCurrent()
            repo.emit(CategoriesResult.Data(SAMPLE_ITEMS))
            advanceUntilIdle()

            sut.onDeleteTapped("cat_dining")
            runCurrent()

            val dialog = sut.state.value.pendingDialog
            assertTrue(dialog is CategoryDialog.Delete)
            val deleteDialog = dialog as CategoryDialog.Delete
            assertEquals("cat_dining", deleteDialog.categoryId)
            assertEquals("Dining out", deleteDialog.categoryName)
        }

    @Test
    fun `onDraftNameChange clears inline errors eagerly`() = runTest(testDispatcher) {
        val repo = FakeCategoriesRepository(CategoriesResult.Data(SAMPLE_ITEMS))
        val sut = vm(repo)
        advanceUntilIdle()

        // Trigger Required by submitting an empty draft
        sut.onAddTapped()
        runCurrent()
        sut.onConfirmAdd()
        runCurrent()
        val errorDialog = sut.state.value.pendingDialog as CategoryDialog.Add
        assertEquals(CategoryNameError.Required, errorDialog.error)

        // Typing clears the inline error
        sut.onDraftNameChange("T")
        runCurrent()
        val nextDialog = sut.state.value.pendingDialog as CategoryDialog.Add
        assertEquals("T", nextDialog.draftName)
        assertNull(nextDialog.error)
    }

    @Test
    fun `onDismissDialog closes the dialog`() = runTest(testDispatcher) {
        val repo = FakeCategoriesRepository(CategoriesResult.Data(SAMPLE_ITEMS))
        val sut = vm(repo)
        advanceUntilIdle()

        sut.onAddTapped()
        runCurrent()
        assertNotNull(sut.state.value.pendingDialog)

        sut.onDismissDialog()
        runCurrent()
        assertNull(sut.state.value.pendingDialog)
    }

    @Test
    fun `onConfirmAdd with blank draft sets Required without calling the repo`() =
        runTest(testDispatcher) {
            val repo = FakeCategoriesRepository(CategoriesResult.Data(SAMPLE_ITEMS))
            val sut = vm(repo)
            advanceUntilIdle()
            sut.onAddTapped()
            sut.onDraftNameChange("   ")
            runCurrent()

            sut.onConfirmAdd()
            runCurrent()

            val dialog = sut.state.value.pendingDialog as CategoryDialog.Add
            assertEquals(CategoryNameError.Required, dialog.error)
            assertNull("Repo must not be called on an empty submit", repo.lastAddName)
        }

    @Test
    fun `onConfirmAdd Success closes the dialog and clears transient error`() =
        runTest(testDispatcher) {
            val repo = FakeCategoriesRepository(CategoriesResult.Data(SAMPLE_ITEMS))
            repo.addResult = AddCategoryResult.Success
            val sut = vm(repo)
            advanceUntilIdle()
            sut.onAddTapped()
            sut.onDraftNameChange("Travel")
            runCurrent()

            sut.onConfirmAdd()
            advanceUntilIdle()

            val state = sut.state.value
            assertNull(state.pendingDialog)
            assertFalse(state.inFlight)
            assertNull(state.transientError)
            assertEquals("Travel", repo.lastAddName)
        }

    @Test
    fun `onConfirmAdd DuplicateName surfaces inline inside the Add dialog`() =
        runTest(testDispatcher) {
            val repo = FakeCategoriesRepository(CategoriesResult.Data(SAMPLE_ITEMS))
            repo.addResult = AddCategoryResult.DuplicateName
            val sut = vm(repo)
            advanceUntilIdle()
            sut.onAddTapped()
            sut.onDraftNameChange("Housing")
            runCurrent()

            sut.onConfirmAdd()
            advanceUntilIdle()

            val dialog = sut.state.value.pendingDialog as CategoryDialog.Add
            assertEquals(CategoryNameError.Duplicate, dialog.error)
            assertFalse(sut.state.value.inFlight)
        }

    @Test
    fun `onConfirmAdd NetworkError closes the dialog and raises transient error`() =
        runTest(testDispatcher) {
            val repo = FakeCategoriesRepository(CategoriesResult.Data(SAMPLE_ITEMS))
            repo.addResult = AddCategoryResult.NetworkError
            val sut = vm(repo)
            advanceUntilIdle()
            sut.onAddTapped()
            sut.onDraftNameChange("Travel")
            runCurrent()

            sut.onConfirmAdd()
            advanceUntilIdle()

            val state = sut.state.value
            assertNull(state.pendingDialog)
            assertEquals(CategoryTransientError.AddNetwork, state.transientError)
        }

    @Test
    fun `onConfirmRename with unchanged name shortcuts without calling the repo`() =
        runTest(testDispatcher) {
            val repo = FakeCategoriesRepository(CategoriesResult.Data(SAMPLE_ITEMS))
            val sut = vm(repo)
            advanceUntilIdle()
            sut.onRenameTapped("cat_groceries")
            runCurrent()

            sut.onConfirmRename()
            advanceUntilIdle()

            assertNull(
                "Repo rename must not be called when the name is unchanged",
                repo.lastRenameName,
            )
            assertNull(sut.state.value.pendingDialog)
        }

    @Test
    fun `onConfirmRename Success closes the dialog`() = runTest(testDispatcher) {
        val repo = FakeCategoriesRepository(CategoriesResult.Data(SAMPLE_ITEMS))
        repo.renameResult = RenameCategoryResult.Success
        val sut = vm(repo)
        advanceUntilIdle()
        sut.onRenameTapped("cat_groceries")
        sut.onDraftNameChange("Supermarket")
        runCurrent()

        sut.onConfirmRename()
        advanceUntilIdle()

        assertNull(sut.state.value.pendingDialog)
        assertEquals("cat_groceries", repo.lastRenameId)
        assertEquals("Supermarket", repo.lastRenameName)
    }

    @Test
    fun `onConfirmRename DuplicateName surfaces inline inside the Rename dialog`() =
        runTest(testDispatcher) {
            val repo = FakeCategoriesRepository(CategoriesResult.Data(SAMPLE_ITEMS))
            repo.renameResult = RenameCategoryResult.DuplicateName
            val sut = vm(repo)
            advanceUntilIdle()
            sut.onRenameTapped("cat_groceries")
            sut.onDraftNameChange("Housing")
            runCurrent()

            sut.onConfirmRename()
            advanceUntilIdle()

            val dialog = sut.state.value.pendingDialog as CategoryDialog.Rename
            assertEquals(CategoryNameError.Duplicate, dialog.error)
        }

    @Test
    fun `onConfirmDelete Success closes the destructive confirm`() =
        runTest(testDispatcher) {
            val repo = FakeCategoriesRepository(CategoriesResult.Data(SAMPLE_ITEMS))
            repo.deleteResult = DeleteCategoryResult.Success
            val sut = vm(repo)
            advanceUntilIdle()
            sut.onDeleteTapped("cat_dining")
            runCurrent()

            sut.onConfirmDelete()
            advanceUntilIdle()

            assertNull(sut.state.value.pendingDialog)
            assertEquals("cat_dining", repo.lastDeleteId)
        }

    @Test
    fun `onConfirmDelete NetworkError closes the dialog and raises transient error`() =
        runTest(testDispatcher) {
            val repo = FakeCategoriesRepository(CategoriesResult.Data(SAMPLE_ITEMS))
            repo.deleteResult = DeleteCategoryResult.NetworkError
            val sut = vm(repo)
            advanceUntilIdle()
            sut.onDeleteTapped("cat_dining")
            runCurrent()

            sut.onConfirmDelete()
            advanceUntilIdle()

            val state = sut.state.value
            assertNull(state.pendingDialog)
            assertEquals(CategoryTransientError.DeleteNetwork, state.transientError)
        }

    @Test
    fun `inFlight guards against double-submit while a write is pending`() =
        runTest(testDispatcher) {
            val repo = FakeCategoriesRepository(CategoriesResult.Data(SAMPLE_ITEMS))
            val latch = CompletableDeferred<Unit>()
            repo.writeLatch = latch
            val sut = vm(repo)
            advanceUntilIdle()
            sut.onAddTapped()
            sut.onDraftNameChange("Travel")
            runCurrent()

            sut.onConfirmAdd()
            runCurrent()
            assertTrue("First submit must set inFlight", sut.state.value.inFlight)

            // Second submit while inFlight -> no-op. `onConfirmAdd` returns
            // early so the repo's add call still has only the original name.
            sut.onConfirmAdd()
            runCurrent()
            assertEquals("Travel", repo.lastAddName)

            latch.complete(Unit)
            advanceUntilIdle()
            assertFalse(sut.state.value.inFlight)
            assertNull(sut.state.value.pendingDialog)
        }

    @Test
    fun `onDismissDialog is a no-op while inFlight`() = runTest(testDispatcher) {
        val repo = FakeCategoriesRepository(CategoriesResult.Data(SAMPLE_ITEMS))
        val latch = CompletableDeferred<Unit>()
        repo.writeLatch = latch
        val sut = vm(repo)
        advanceUntilIdle()
        sut.onAddTapped()
        sut.onDraftNameChange("Travel")
        runCurrent()
        sut.onConfirmAdd()
        runCurrent()
        assertTrue(sut.state.value.inFlight)

        sut.onDismissDialog()
        runCurrent()
        assertNotNull(
            "Dialog must remain open while inFlight",
            sut.state.value.pendingDialog,
        )

        latch.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `onTransientErrorShown clears the transient error`() = runTest(testDispatcher) {
        val repo = FakeCategoriesRepository(CategoriesResult.Data(SAMPLE_ITEMS))
        repo.addResult = AddCategoryResult.NetworkError
        val sut = vm(repo)
        advanceUntilIdle()
        sut.onAddTapped()
        sut.onDraftNameChange("Travel")
        runCurrent()
        sut.onConfirmAdd()
        advanceUntilIdle()
        assertEquals(CategoryTransientError.AddNetwork, sut.state.value.transientError)

        sut.onTransientErrorShown()
        runCurrent()
        assertNull(sut.state.value.transientError)
    }

    /**
     * End-to-end sanity check: when the real stub repository is wired in,
     * the ViewModel observes Loading first and then Data after the
     * simulated latency elapses.
     */
    @Test
    fun `stub repository walks ViewModel from Loading to Data`() = runTest(testDispatcher) {
        val repo = InMemoryCategoriesRepository()
        val sut = vm(repo)
        runCurrent()
        assertEquals(CategoriesMode.Loading, sut.state.value.mode)

        advanceUntilIdle()
        val mode = sut.state.value.mode
        assertTrue(mode is CategoriesMode.Data)
        assertEquals(6, (mode as CategoriesMode.Data).items.size)
    }

    private companion object {
        val SAMPLE_ITEMS: List<Category> = listOf(
            Category("cat_housing", "Housing", CategoryHue.Clay, isBuiltIn = true),
            Category("cat_groceries", "Groceries", CategoryHue.Moss, isBuiltIn = true),
            Category("cat_dining", "Dining out", CategoryHue.Rose, isBuiltIn = true),
            Category("cat_transport", "Transport", CategoryHue.Slate, isBuiltIn = true),
            Category("cat_subs", "Subscriptions", CategoryHue.Olive, isBuiltIn = true),
            Category("cat_misc", "Misc", CategoryHue.Ochre, isBuiltIn = true),
        )
    }
}
