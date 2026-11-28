package com.spendly.android.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.spendly.android.ui.theme.SpendlyTheme
import org.junit.Rule
import org.junit.Test

/**
 * Paparazzi snapshots of the app-shell bottom-bar for each selected-tab state.
 *
 * The suite drives [AppShellContent] directly — the pure render surface that
 * takes a [ShellTab] instead of a live `NavController`. Each snapshot swaps in
 * one tab as selected while rendering a labelled stub inside the content slot,
 * which is enough to lock in both the icon swap (outlined -> filled) and the
 * label color change on the active tab.
 *
 * Phone-only (Pixel 5); scr_dashbrd1 responsive variants list only `phone`.
 * Golden images live under `app/src/test/snapshots/images/` and are refreshed
 * by `./gradlew :app:recordPaparazziDebug`. CI runs `verifyPaparazziDebug`.
 */
class AppShellScreenPaparazziTest {

    @get:Rule
    val paparazzi: Paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
    )

    @Test
    fun shell_dashboardTabSelected_rendersBottomBarWithDashboardFilled() {
        paparazzi.snapshot {
            SpendlyTheme {
                AppShellContent(
                    selectedTab = ShellTab.Dashboard,
                    onTabSelected = {},
                ) { padding ->
                    StubTabContent(label = "Dashboard content", padding = padding)
                }
            }
        }
    }

    @Test
    fun shell_expensesTabSelected_rendersBottomBarWithExpensesFilled() {
        paparazzi.snapshot {
            SpendlyTheme {
                AppShellContent(
                    selectedTab = ShellTab.Expenses,
                    onTabSelected = {},
                ) { padding ->
                    StubTabContent(label = "Expenses content", padding = padding)
                }
            }
        }
    }

    @Test
    fun shell_categoriesTabSelected_rendersBottomBarWithCategoriesFilled() {
        paparazzi.snapshot {
            SpendlyTheme {
                AppShellContent(
                    selectedTab = ShellTab.Categories,
                    onTabSelected = {},
                ) { padding ->
                    StubTabContent(label = "Categories content", padding = padding)
                }
            }
        }
    }

    @Test
    fun shell_settingsTabSelected_rendersBottomBarWithSettingsFilled() {
        paparazzi.snapshot {
            SpendlyTheme {
                AppShellContent(
                    selectedTab = ShellTab.Settings,
                    onTabSelected = {},
                ) { padding ->
                    StubTabContent(label = "Settings content", padding = padding)
                }
            }
        }
    }
}

@Composable
private fun StubTabContent(
    label: String,
    padding: androidx.compose.foundation.layout.PaddingValues,
) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}
