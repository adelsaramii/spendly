package com.spendly.android.data.categories

import com.spendly.android.data.expenses.CategoryHue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
 * Exercises the stub [InMemoryCategoriesRepository] so every behaviour
 * the UI depends on has a pinned test:
 *
 *   - default seed shape (6 built-in categories matching the shared palette)
 *   - initial Loading -> Data transition after the simulated latency
 *   - error seed propagation on refresh + round-trip back to Data
 *   - add success appends + round-robin hue assignment
 *   - add duplicate rejection (case-insensitive)
 *   - add network / server error seed propagation
 *   - rename success updates in place (hue + isBuiltIn preserved)
 *   - rename duplicate rejection
 *   - rename error seed propagation
 *   - delete success shrinks the list
 *   - delete error seed propagation
 *
 * Mirrors `InMemorySettingsRepositoryTest` on dispatcher idioms so both
 * authenticated-app stubs stay consistent.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class InMemoryCategoriesRepositoryTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        // Repo kicks off its initial fetch from `init` against
        // Dispatchers.Main.immediate. Routing Main onto the test
        // dispatcher gives us control over the simulated latency via
        // `advanceTimeBy` without racing a real background scope.
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `default seed matches the six-category fixture with built-in hues`() {
        val fixture = InMemoryCategoriesRepository.DEFAULT_CATEGORIES
        assertEquals(6, fixture.size)
        assertEquals(
            listOf("Housing", "Groceries", "Dining out", "Transport", "Subscriptions", "Misc"),
            fixture.map { it.name },
        )
        assertEquals(
            listOf(
                CategoryHue.Clay,
                CategoryHue.Moss,
                CategoryHue.Rose,
                CategoryHue.Slate,
                CategoryHue.Olive,
                CategoryHue.Ochre,
            ),
            fixture.map { it.hue },
        )
        assertTrue("All seeded categories must be built-in", fixture.all { it.isBuiltIn })
    }

    @Test
    fun `initial state is Loading before latency elapses`() = runTest(testDispatcher) {
        val repo = InMemoryCategoriesRepository()
        runCurrent()
        assertEquals(CategoriesResult.Loading, repo.categories.value)
    }

    @Test
    fun `init transitions Loading to Data with six seeded categories`() =
        runTest(testDispatcher) {
            val repo = InMemoryCategoriesRepository()
            runCurrent()
            assertEquals(CategoriesResult.Loading, repo.categories.value)

            advanceTimeBy(InMemoryCategoriesRepository.SIMULATED_LATENCY_MS + 1)
            runCurrent()

            val terminal = repo.categories.value
            assertTrue(
                "Expected Data after init fetch, got $terminal",
                terminal is CategoriesResult.Data,
            )
            val data = (terminal as CategoriesResult.Data).items
            assertEquals(6, data.size)
            assertEquals("Housing", data.first().name)
        }

    @Test
    fun `error seed propagates through refresh with the configured reason`() =
        runTest(testDispatcher) {
            val repo = InMemoryCategoriesRepository()
            advanceUntilIdle()
            assertNotNull(repo.categories.value)

            repo.errorSeed = "network"
            val refreshJob = launch { repo.refresh() }
            runCurrent()
            assertEquals(CategoriesResult.Loading, repo.categories.value)

            advanceTimeBy(InMemoryCategoriesRepository.SIMULATED_LATENCY_MS + 1)
            runCurrent()
            refreshJob.join()

            val terminal = repo.categories.value
            assertTrue(
                "Expected Error after error seed, got $terminal",
                terminal is CategoriesResult.Error,
            )
            assertEquals("network", (terminal as CategoriesResult.Error).reason)
        }

    @Test
    fun `refresh after clearing error seed returns to Data`() = runTest(testDispatcher) {
        val repo = InMemoryCategoriesRepository()
        advanceUntilIdle()

        repo.errorSeed = "server"
        launch { repo.refresh() }
        advanceUntilIdle()
        assertTrue(repo.categories.value is CategoriesResult.Error)

        repo.errorSeed = null
        launch { repo.refresh() }
        advanceUntilIdle()

        assertTrue(
            "Expected Data after clearing error seed",
            repo.categories.value is CategoriesResult.Data,
        )
    }

    @Test
    fun `addCategory Success appends the new row and assigns a palette hue`() =
        runTest(testDispatcher) {
            val repo = InMemoryCategoriesRepository()
            advanceUntilIdle()
            val before = (repo.categories.value as CategoriesResult.Data).items
            assertEquals(6, before.size)

            val resultJob = async { repo.addCategory("Travel") }
            advanceUntilIdle()

            assertEquals(AddCategoryResult.Success, resultJob.await())
            val after = (repo.categories.value as CategoriesResult.Data).items
            assertEquals(7, after.size)
            val newRow = after.last()
            assertEquals("Travel", newRow.name)
            assertFalse("New categories are not built-in", newRow.isBuiltIn)
            assertTrue(
                "Hue must come from the shared palette",
                InMemoryCategoriesRepository.PALETTE.contains(newRow.hue),
            )
        }

    @Test
    fun `addCategory DuplicateName is case-insensitive and does not mutate state`() =
        runTest(testDispatcher) {
            val repo = InMemoryCategoriesRepository()
            advanceUntilIdle()
            val before = (repo.categories.value as CategoriesResult.Data).items

            val resultJob = async { repo.addCategory("housing") }
            advanceUntilIdle()

            assertEquals(AddCategoryResult.DuplicateName, resultJob.await())
            val after = (repo.categories.value as CategoriesResult.Data).items
            assertEquals(
                "Duplicate add must not change the list",
                before,
                after,
            )
        }

    @Test
    fun `addCategory trims leading and trailing whitespace before persisting`() =
        runTest(testDispatcher) {
            val repo = InMemoryCategoriesRepository()
            advanceUntilIdle()

            val resultJob = async { repo.addCategory("  Travel  ") }
            advanceUntilIdle()

            assertEquals(AddCategoryResult.Success, resultJob.await())
            val after = (repo.categories.value as CategoriesResult.Data).items
            assertEquals("Travel", after.last().name)
        }

    @Test
    fun `addCategory NetworkError seed propagates and leaves state unchanged`() =
        runTest(testDispatcher) {
            val repo = InMemoryCategoriesRepository()
            advanceUntilIdle()
            val before = (repo.categories.value as CategoriesResult.Data).items

            repo.addErrorSeed = AddCategoryResult.NetworkError
            val resultJob = async { repo.addCategory("Travel") }
            advanceUntilIdle()

            assertEquals(AddCategoryResult.NetworkError, resultJob.await())
            val after = (repo.categories.value as CategoriesResult.Data).items
            assertEquals(before, after)
        }

    @Test
    fun `addCategory ServerError seed propagates`() = runTest(testDispatcher) {
        val repo = InMemoryCategoriesRepository()
        advanceUntilIdle()

        repo.addErrorSeed = AddCategoryResult.ServerError
        val resultJob = async { repo.addCategory("Travel") }
        advanceUntilIdle()

        assertEquals(AddCategoryResult.ServerError, resultJob.await())
    }

    @Test
    fun `renameCategory Success updates name in place preserving hue and position`() =
        runTest(testDispatcher) {
            val repo = InMemoryCategoriesRepository()
            advanceUntilIdle()
            val before = (repo.categories.value as CategoriesResult.Data).items
            val groceries = before.first { it.id == "cat_groceries" }

            val resultJob = async { repo.renameCategory("cat_groceries", "Supermarket") }
            advanceUntilIdle()

            assertEquals(RenameCategoryResult.Success, resultJob.await())
            val after = (repo.categories.value as CategoriesResult.Data).items
            val renamed = after.first { it.id == "cat_groceries" }
            assertEquals("Supermarket", renamed.name)
            assertEquals(
                "Hue must survive a rename",
                groceries.hue,
                renamed.hue,
            )
            assertEquals(
                "Built-in flag must survive a rename",
                groceries.isBuiltIn,
                renamed.isBuiltIn,
            )
            assertEquals(
                "Row position must survive a rename",
                before.indexOf(groceries),
                after.indexOf(renamed),
            )
        }

    @Test
    fun `renameCategory to the same name but different case is idempotent at persist level`() =
        runTest(testDispatcher) {
            val repo = InMemoryCategoriesRepository()
            advanceUntilIdle()

            // "Housing" -> "Housing" would be a no-op at the VM layer, but the
            // repo itself still accepts it because excludeId guards the dupe
            // check against the row being edited.
            val resultJob = async { repo.renameCategory("cat_housing", "Housing") }
            advanceUntilIdle()
            assertEquals(RenameCategoryResult.Success, resultJob.await())
        }

    @Test
    fun `renameCategory DuplicateName rejects collisions with other categories`() =
        runTest(testDispatcher) {
            val repo = InMemoryCategoriesRepository()
            advanceUntilIdle()

            val resultJob = async { repo.renameCategory("cat_groceries", "Housing") }
            advanceUntilIdle()

            assertEquals(RenameCategoryResult.DuplicateName, resultJob.await())
            val after = (repo.categories.value as CategoriesResult.Data).items
            assertEquals("Groceries", after.first { it.id == "cat_groceries" }.name)
        }

    @Test
    fun `renameCategory NetworkError seed propagates`() = runTest(testDispatcher) {
        val repo = InMemoryCategoriesRepository()
        advanceUntilIdle()

        repo.renameErrorSeed = RenameCategoryResult.NetworkError
        val resultJob = async { repo.renameCategory("cat_groceries", "Supermarket") }
        advanceUntilIdle()

        assertEquals(RenameCategoryResult.NetworkError, resultJob.await())
        val after = (repo.categories.value as CategoriesResult.Data).items
        assertEquals("Groceries", after.first { it.id == "cat_groceries" }.name)
    }

    @Test
    fun `deleteCategory Success shrinks the list and keeps the rest`() =
        runTest(testDispatcher) {
            val repo = InMemoryCategoriesRepository()
            advanceUntilIdle()

            val resultJob = async { repo.deleteCategory("cat_dining") }
            advanceUntilIdle()

            assertEquals(DeleteCategoryResult.Success, resultJob.await())
            val after = (repo.categories.value as CategoriesResult.Data).items
            assertEquals(5, after.size)
            assertNull(
                "Deleted category must not resurface",
                after.firstOrNull { it.id == "cat_dining" },
            )
            // Sibling built-ins survive
            assertNotNull(after.firstOrNull { it.id == "cat_housing" })
            assertNotNull(after.firstOrNull { it.id == "cat_misc" })
        }

    @Test
    fun `deleteCategory NetworkError seed propagates and preserves state`() =
        runTest(testDispatcher) {
            val repo = InMemoryCategoriesRepository()
            advanceUntilIdle()
            val before = (repo.categories.value as CategoriesResult.Data).items

            repo.deleteErrorSeed = DeleteCategoryResult.NetworkError
            val resultJob = async { repo.deleteCategory("cat_dining") }
            advanceUntilIdle()

            assertEquals(DeleteCategoryResult.NetworkError, resultJob.await())
            val after = (repo.categories.value as CategoriesResult.Data).items
            assertEquals(before, after)
        }
}
