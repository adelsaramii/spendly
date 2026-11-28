package com.spendly.android.data.currency

/**
 * Catalog of currencies the user can pick on scr_crncy001.
 *
 * The real implementation would eventually drive this list from the
 * backend `/currencies` endpoint, but the near-term UX is a static
 * in-memory set — the full ISO-4217 table is 150+ entries and the design
 * spec explicitly constrains the picker to the ~20 most common codes
 * ("US Dollar", "Euro", ... — enough to cover the overwhelming majority
 * of users without turning the picker into a chore to scan). Pinning
 * them client-side also keeps the first-paint of the picker near-instant
 * which matches the st_crncload spec note ("rare, as the preference is
 * usually hydrated already").
 */
interface CurrencyRepository {
    /**
     * Full set of currencies rendered on scr_crncy001. The ordering is
     * stable across calls so [androidx.compose.foundation.lazy.LazyListState]
     * scroll-to-index works deterministically.
     */
    fun supportedCurrencies(): List<Currency>
}

/**
 * A pickable currency.
 *
 * `code` is the ISO-4217 three-letter code and the identity used for
 * equality + selection — never render the symbol as the identity because
 * multiple currencies share the same `$` / `kr` glyph.
 *
 * `name` is the English display name, carried in data (not strings.xml)
 * because ISO-4217 names are a dataset and not UI chrome — the hard
 * rules explicitly carve this out. A localisation pass later would swap
 * the whole catalog, not individual string resources.
 */
data class Currency(
    val code: String,
    val name: String,
    val symbol: String,
)
