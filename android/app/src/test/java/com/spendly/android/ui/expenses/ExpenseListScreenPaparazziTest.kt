package com.spendly.android.ui.expenses

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.spendly.android.data.expenses.ExpenseListResult
import com.spendly.android.data.expenses.InMemoryExpensesRepository
import com.spendly.android.ui.theme.SpendlyTheme
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test

/**
 * Paparazzi snapshots of each state the scr_explist1 design spec enumerates:
 * Default (data), Loading, Empty, Error.
 *
 * Golden images live under `app/src/test/snapshots/images/` and are refreshed
 * by `./gradlew :app:recordPaparazziDebug`. CI runs `verifyPaparazziDebug`.
 *
 * The fixture uses a pinned [Clock] so the "Today" / "Yesterday" labels are
 * deterministic across machines; otherwise the snapshot would drift once a
 * day.
 */
class ExpenseListScreenPaparazziTest {

    @get:Rule
    val paparazzi: Paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
    )

    // 2026-11-24 at noon UTC — arbitrary but pinned so day labels resolve
    // the same way on every run.
    private val fixedClock: Clock = Clock.fixed(
        Instant.parse("2026-11-24T12:00:00Z"),
        ZoneId.of("UTC"),
    )

    @Test
    fun expenseList_default_rendersGroupedExpenses() {
        paparazzi.snapshot {
            SpendlyTheme {
                ExpenseListScreenContent(
                    state = ExpenseListUiState(
                        result = ExpenseListResult.Data(
                            InMemoryExpensesRepository.sampleExpenseList(fixedClock),
                        ),
                    ),
                    onRetry = {},
                    onExpenseTapped = {},
                    onAddExpenseTapped = {},
                )
            }
        }
    }

    @Test
    fun expenseList_loading_showsSkeletonRows() {
        paparazzi.snapshot {
            SpendlyTheme {
                ExpenseListScreenContent(
                    state = ExpenseListUiState(result = ExpenseListResult.Loading),
                    onRetry = {},
                    onExpenseTapped = {},
                    onAddExpenseTapped = {},
                )
            }
        }
    }

    @Test
    fun expenseList_empty_showsEmptyStateBlock() {
        paparazzi.snapshot {
            SpendlyTheme {
                ExpenseListScreenContent(
                    state = ExpenseListUiState(result = ExpenseListResult.Empty),
                    onRetry = {},
                    onExpenseTapped = {},
                    onAddExpenseTapped = {},
                )
            }
        }
    }

    @Test
    fun expenseList_error_showsRetryButton() {
        paparazzi.snapshot {
            SpendlyTheme {
                ExpenseListScreenContent(
                    state = ExpenseListUiState(result = ExpenseListResult.Error),
                    onRetry = {},
                    onExpenseTapped = {},
                    onAddExpenseTapped = {},
                )
            }
        }
    }
}
