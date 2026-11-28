package com.spendly.android.data.currency

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the shape + content invariants of the Currency picker's seed
 * list. The picker ViewModel + Paparazzi snapshots rely on these being
 * stable, so a drift here (e.g. a duplicate code, a missing symbol)
 * should fail loud.
 */
class InMemoryCurrencyRepositoryTest {

    private val repo = InMemoryCurrencyRepository()

    @Test
    fun `supportedCurrencies returns the twenty seeded currencies`() {
        val list = repo.supportedCurrencies()
        assertEquals(
            "Seed list size drifted — update the picker design + this test together",
            20,
            list.size,
        )
    }

    @Test
    fun `every currency carries a non-blank code name and symbol`() {
        repo.supportedCurrencies().forEach { c ->
            assertTrue("Blank code: $c", c.code.isNotBlank())
            assertTrue("Blank name: $c", c.name.isNotBlank())
            assertTrue("Blank symbol: $c", c.symbol.isNotBlank())
        }
    }

    @Test
    fun `codes are unique across the seed list`() {
        val codes = repo.supportedCurrencies().map { it.code }
        assertEquals(
            "Duplicate currency codes: ${codes.groupingBy { it }.eachCount().filter { it.value > 1 }}",
            codes.size,
            codes.toSet().size,
        )
    }

    @Test
    fun `codes are canonical ISO-4217 three-letter uppercase`() {
        repo.supportedCurrencies().forEach { c ->
            assertEquals("${c.code} should be 3 chars", 3, c.code.length)
            assertEquals("${c.code} should be uppercase", c.code.uppercase(), c.code)
        }
    }

    @Test
    fun `USD and EUR are present as the two most common currencies`() {
        val codes = repo.supportedCurrencies().map { it.code }.toSet()
        assertTrue("USD missing from seed", "USD" in codes)
        assertTrue("EUR missing from seed", "EUR" in codes)
    }

    @Test
    fun `successive calls return the same instance order`() {
        // Scroll-into-view and search filtering both depend on a stable
        // ordering across calls. If this ever drifts the picker's
        // LazyListState.scrollToItem would land on the wrong row.
        val first = repo.supportedCurrencies()
        val second = repo.supportedCurrencies()
        assertEquals(first, second)
    }

    @Test
    fun `companion seed matches instance seed`() {
        assertNotNull(InMemoryCurrencyRepository.CURRENCIES)
        assertEquals(repo.supportedCurrencies(), InMemoryCurrencyRepository.CURRENCIES)
    }
}
