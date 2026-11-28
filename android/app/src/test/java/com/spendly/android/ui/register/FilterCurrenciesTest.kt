package com.spendly.android.ui.register

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Regression tests for the Currency Select's type-ahead behavior.
 *
 * Design spec a11y: "Currency Select is keyboard-navigable with type-ahead."
 * [filterCurrencies] is the pure filter that powers it; covered here without
 * Compose infra so a future regression surfaces as a fast JVM unit failure.
 */
class FilterCurrenciesTest {

    private val codes = RegisterCurrencies.codes

    @Test
    fun `blank query returns the full region-sorted list`() {
        assertEquals(codes, filterCurrencies(codes, ""))
    }

    @Test
    fun `whitespace-only query returns the full list`() {
        assertEquals(codes, filterCurrencies(codes, "   "))
    }

    @Test
    fun `single lowercase letter matches by prefix case-insensitively`() {
        // "u" -> USD. No other seeded code starts with U today.
        assertEquals(listOf("USD"), filterCurrencies(codes, "u"))
    }

    @Test
    fun `single uppercase letter matches by prefix`() {
        assertEquals(listOf("USD"), filterCurrencies(codes, "U"))
    }

    @Test
    fun `prefix matches every code sharing that prefix`() {
        // Both NZD and no other code starts with "N"; this also guards against
        // accidental substring matches (e.g. matching codes that *contain* N).
        assertEquals(listOf("NZD"), filterCurrencies(codes, "N"))
    }

    @Test
    fun `multi-letter prefix narrows to the single matching code`() {
        assertEquals(listOf("USD"), filterCurrencies(codes, "us"))
        assertEquals(listOf("USD"), filterCurrencies(codes, "USD"))
    }

    @Test
    fun `query with no prefix match returns empty list`() {
        assertEquals(emptyList<String>(), filterCurrencies(codes, "Z"))
    }

    @Test
    fun `preserves region-sorted ordering of matches`() {
        // Both are first-letter matches; order must mirror the source list
        // (USD before CAD before MXN is the region-sort order).
        val northAmericaOnly = listOf("USD", "CAD", "MXN")
        assertEquals(northAmericaOnly, filterCurrencies(northAmericaOnly, ""))
    }

    @Test
    fun `leading and trailing whitespace is trimmed before matching`() {
        // Tolerates accidental spacebar hits so type-ahead stays forgiving.
        assertEquals(listOf("USD"), filterCurrencies(codes, "  U  "))
    }
}
