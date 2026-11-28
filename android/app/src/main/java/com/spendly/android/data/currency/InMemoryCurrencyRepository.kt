package com.spendly.android.data.currency

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Static in-memory [CurrencyRepository]. Backed by [CURRENCIES] so tests
 * can assert directly against the seed data without constructing the
 * repository.
 *
 * The seed matches the scr_crncy001 design spec: ~20 of the most-used
 * ISO-4217 currencies. Ordering is region-clustered (NA → EMEA → APAC
 * → LatAm/Africa) so a user scrolling top-down without searching will
 * typically find their currency without crossing the full list.
 */
@Singleton
class InMemoryCurrencyRepository @Inject constructor() : CurrencyRepository {

    override fun supportedCurrencies(): List<Currency> = CURRENCIES

    companion object {
        /**
         * The twenty currencies offered on the picker. Symbols are the
         * conventional glyphs (no attempt at locale-aware formatting —
         * that's the Amount field's job, not the picker's).
         */
        val CURRENCIES: List<Currency> = listOf(
            Currency(code = "USD", name = "US Dollar", symbol = "$"),
            Currency(code = "CAD", name = "Canadian Dollar", symbol = "CA$"),
            Currency(code = "MXN", name = "Mexican Peso", symbol = "MX$"),
            Currency(code = "EUR", name = "Euro", symbol = "€"),
            Currency(code = "GBP", name = "British Pound", symbol = "£"),
            Currency(code = "CHF", name = "Swiss Franc", symbol = "CHF"),
            Currency(code = "SEK", name = "Swedish Krona", symbol = "kr"),
            Currency(code = "NOK", name = "Norwegian Krone", symbol = "kr"),
            Currency(code = "TRY", name = "Turkish Lira", symbol = "₺"),
            Currency(code = "AED", name = "UAE Dirham", symbol = "د.إ"),
            Currency(code = "ZAR", name = "South African Rand", symbol = "R"),
            Currency(code = "JPY", name = "Japanese Yen", symbol = "¥"),
            Currency(code = "CNY", name = "Chinese Yuan", symbol = "¥"),
            Currency(code = "KRW", name = "South Korean Won", symbol = "₩"),
            Currency(code = "INR", name = "Indian Rupee", symbol = "₹"),
            Currency(code = "SGD", name = "Singapore Dollar", symbol = "S$"),
            Currency(code = "HKD", name = "Hong Kong Dollar", symbol = "HK$"),
            Currency(code = "AUD", name = "Australian Dollar", symbol = "A$"),
            Currency(code = "NZD", name = "New Zealand Dollar", symbol = "NZ$"),
            Currency(code = "BRL", name = "Brazilian Real", symbol = "R$"),
        )
    }
}
