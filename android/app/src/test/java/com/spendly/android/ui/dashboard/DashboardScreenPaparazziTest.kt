package com.spendly.android.ui.dashboard

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.spendly.android.data.expenses.InMemoryExpensesRepository
import com.spendly.android.data.expenses.MonthlySummaryResult
import com.spendly.android.ui.theme.SpendlyTheme
import org.junit.Rule
import org.junit.Test

/**
 * Paparazzi snapshots of each state the scr_dashbrd1 design spec enumerates:
 * Loading, Data (default), Empty, Error, Offline.
 *
 * Golden images live under `app/src/test/snapshots/images/` and are refreshed
 * by `./gradlew :app:recordPaparazziDebug`. CI runs `verifyPaparazziDebug`.
 */
class DashboardScreenPaparazziTest {

    @get:Rule
    val paparazzi: Paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
    )

    @Test
    fun dashboard_data_rendersTotalAndCategories() {
        paparazzi.snapshot {
            SpendlyTheme {
                DashboardScreenContent(
                    state = DashboardUiState(
                        result = MonthlySummaryResult.Data(
                            InMemoryExpensesRepository.sampleSummary(fromCache = false),
                        ),
                    ),
                    onRetry = {},
                    onSettingsTapped = {},
                    onAddExpenseTapped = {},
                )
            }
        }
    }

    @Test
    fun dashboard_loading_showsCenteredSpinner() {
        paparazzi.snapshot {
            SpendlyTheme {
                DashboardScreenContent(
                    state = DashboardUiState(result = MonthlySummaryResult.Loading),
                    onRetry = {},
                    onSettingsTapped = {},
                    onAddExpenseTapped = {},
                )
            }
        }
    }

    @Test
    fun dashboard_empty_showsIllustrationAndCta() {
        paparazzi.snapshot {
            SpendlyTheme {
                DashboardScreenContent(
                    state = DashboardUiState(result = MonthlySummaryResult.Empty),
                    onRetry = {},
                    onSettingsTapped = {},
                    onAddExpenseTapped = {},
                )
            }
        }
    }

    @Test
    fun dashboard_error_showsRetryButton() {
        paparazzi.snapshot {
            SpendlyTheme {
                DashboardScreenContent(
                    state = DashboardUiState(result = MonthlySummaryResult.Error),
                    onRetry = {},
                    onSettingsTapped = {},
                    onAddExpenseTapped = {},
                )
            }
        }
    }

    @Test
    fun dashboard_offline_showsBannerAboveSavedSummary() {
        paparazzi.snapshot {
            SpendlyTheme {
                DashboardScreenContent(
                    state = DashboardUiState(
                        result = MonthlySummaryResult.Offline(
                            InMemoryExpensesRepository.sampleSummary(fromCache = true),
                        ),
                    ),
                    onRetry = {},
                    onSettingsTapped = {},
                    onAddExpenseTapped = {},
                )
            }
        }
    }
}
