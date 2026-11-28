package com.spendly.android.ui.settings

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.spendly.android.ui.theme.SpendlyTheme
import org.junit.Rule
import org.junit.Test

/**
 * Paparazzi snapshots of each state the scr_settng01 design spec
 * enumerates:
 *   - default         (st_settdef1)  -> identity + rows + sign out
 *   - loading         (st_settload)  -> skeleton glyphs
 *   - error           (st_setterr1)  -> toast + "—" trailing
 *   - signout_confirm (st_settout1)  -> AlertDialog over the default
 *
 * Golden images live under `app/src/test/snapshots/images/` and are
 * refreshed by `./gradlew :app:recordPaparazziDebug`. CI runs
 * `verifyPaparazziDebug`.
 */
class SettingsScreenPaparazziTest {

    @get:Rule
    val paparazzi: Paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
    )

    private fun defaultDataState(): SettingsUiState = SettingsUiState(
        mode = SettingsMode.Data,
        user = UserHeader(email = "demo@spendly.app", initials = "DE"),
        rows = listOf(
            SettingsRowData(SettingsRowKind.Currency, trailingValue = "USD"),
            SettingsRowData(SettingsRowKind.Categories, trailingValue = null),
            SettingsRowData(SettingsRowKind.About, trailingValue = "1.0.0"),
        ),
    )

    @Test
    fun settings_default_rendersIdentityHeader() {
        paparazzi.snapshot {
            SpendlyTheme {
                SettingsContent(
                    state = defaultDataState(),
                    onCurrencyTap = {}, onCategoriesTap = {}, onAboutTap = {},
                    onSignOutTap = {}, onDismissSignOut = {}, onConfirmSignOut = {},
                )
            }
        }
    }

    @Test
    fun settings_loading_showsSkeleton() {
        paparazzi.snapshot {
            SpendlyTheme {
                SettingsContent(
                    state = SettingsUiState(mode = SettingsMode.Loading),
                    onCurrencyTap = {}, onCategoriesTap = {}, onAboutTap = {},
                    onSignOutTap = {}, onDismissSignOut = {}, onConfirmSignOut = {},
                )
            }
        }
    }

    @Test
    fun settings_error_showsToastAndPlaceholderRows() {
        paparazzi.snapshot {
            SpendlyTheme {
                SettingsContent(
                    state = SettingsUiState(
                        mode = SettingsMode.Error,
                        user = null,
                        rows = SettingsViewModel.ROWS_ERROR_PLACEHOLDER,
                    ),
                    onCurrencyTap = {}, onCategoriesTap = {}, onAboutTap = {},
                    onSignOutTap = {}, onDismissSignOut = {}, onConfirmSignOut = {},
                )
            }
        }
    }

    @Test
    fun settings_signOutConfirm_showsQuietDestructive() {
        paparazzi.snapshot {
            SpendlyTheme {
                SettingsContent(
                    state = defaultDataState().copy(signOutDialogOpen = true),
                    onCurrencyTap = {}, onCategoriesTap = {}, onAboutTap = {},
                    onSignOutTap = {}, onDismissSignOut = {}, onConfirmSignOut = {},
                )
            }
        }
    }

    /**
     * story_xeb1e5fg snapshot: when the destructive confirm is tapped the
     * dialog swaps the "Log out" label for an indeterminate spinner and
     * disables both buttons. This locks in the in-flight pixels so a
     * regression in the ConfirmSignOutDialog's loading branch is caught
     * at review time.
     */
    @Test
    fun settings_logoutConfirmDialog_showsDestructiveConfirm() {
        paparazzi.snapshot {
            SpendlyTheme {
                SettingsContent(
                    state = defaultDataState().copy(
                        signOutDialogOpen = true,
                        signOutInProgress = true,
                    ),
                    onCurrencyTap = {}, onCategoriesTap = {}, onAboutTap = {},
                    onSignOutTap = {}, onDismissSignOut = {}, onConfirmSignOut = {},
                )
            }
        }
    }

    /**
     * story_xeb1e5fg snapshot: when the logout call fails the dialog
     * stays open with an inline error line and the destructive button
     * re-enables so the user can retry.
     */
    @Test
    fun settings_logoutConfirmDialog_showsErrorAfterFailure() {
        paparazzi.snapshot {
            SpendlyTheme {
                SettingsContent(
                    state = defaultDataState().copy(
                        signOutDialogOpen = true,
                        signOutErrorVisible = true,
                    ),
                    onCurrencyTap = {}, onCategoriesTap = {}, onAboutTap = {},
                    onSignOutTap = {}, onDismissSignOut = {}, onConfirmSignOut = {},
                )
            }
        }
    }
}
