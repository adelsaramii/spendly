package com.spendly.android.ui.settings.currency

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.spendly.android.data.currency.InMemoryCurrencyRepository
import com.spendly.android.ui.theme.SpendlyTheme
import org.junit.Rule
import org.junit.Test

/**
 * Paparazzi snapshots of each state the scr_crncy001 design spec
 * enumerates:
 *   - default     (st_crncdef1) -> SearchField + list + USD selected radio
 *   - loading     (st_crncload) -> list with indeterminate radios
 *   - search      (st_crncsrch) -> list filtered to "pound" (GBP)
 *   - searchEmpty (st_crncsrch) -> "No currencies match" empty block
 *
 * The transient save-failed toast (st_crncerr1) is tested in
 * CurrencyPickerViewModelTest — Paparazzi can't easily assert on a
 * Snackbar that renders then disappears.
 *
 * Golden images live under `app/src/test/snapshots/images/` and are
 * refreshed by `./gradlew :app:recordPaparazziDebug`.
 */
class CurrencyPickerScreenPaparazziTest {

    @get:Rule
    val paparazzi: Paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
    )

    private fun defaultState(): CurrencyUiState {
        val catalog = InMemoryCurrencyRepository.CURRENCIES
        return CurrencyUiState(
            mode = CurrencyPickerMode.Data,
            allCurrencies = catalog,
            filteredCurrencies = catalog,
            selectedCode = "USD",
        )
    }

    @Test
    fun currency_default_showsListWithCurrentSelection() {
        paparazzi.snapshot {
            SpendlyTheme {
                CurrencyPickerContent(
                    state = defaultState(),
                    onBack = {},
                    onQueryChange = {},
                    onCurrencyTap = {},
                )
            }
        }
    }

    @Test
    fun currency_loading_showsIndeterminateRadios() {
        paparazzi.snapshot {
            SpendlyTheme {
                CurrencyPickerContent(
                    state = defaultState().copy(
                        mode = CurrencyPickerMode.Loading,
                        selectedCode = null,
                    ),
                    onBack = {},
                    onQueryChange = {},
                    onCurrencyTap = {},
                )
            }
        }
    }

    @Test
    fun currency_search_filtersList() {
        paparazzi.snapshot {
            SpendlyTheme {
                val query = "pound"
                CurrencyPickerContent(
                    state = defaultState().copy(
                        query = query,
                        filteredCurrencies = filterCurrencies(
                            InMemoryCurrencyRepository.CURRENCIES,
                            query,
                        ),
                    ),
                    onBack = {},
                    onQueryChange = {},
                    onCurrencyTap = {},
                )
            }
        }
    }

    @Test
    fun currency_searchEmpty_showsNoMatchBlock() {
        paparazzi.snapshot {
            SpendlyTheme {
                CurrencyPickerContent(
                    state = defaultState().copy(
                        query = "zzz",
                        filteredCurrencies = emptyList(),
                    ),
                    onBack = {},
                    onQueryChange = {},
                    onCurrencyTap = {},
                )
            }
        }
    }
}
