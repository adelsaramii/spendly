package com.spendly.android.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.spendly.android.ui.categories.CategoriesScreen
import com.spendly.android.ui.expenses.add.AddExpenseScreen
import com.spendly.android.ui.expenses.edit.EditExpenseScreen
import com.spendly.android.ui.forgotpw.ForgotPasswordScreen
import com.spendly.android.ui.navigation.AuthGuard
import com.spendly.android.ui.register.RegisterScreen
import com.spendly.android.ui.settings.SettingsScreen
import com.spendly.android.ui.settings.currency.CurrencyPickerScreen
import com.spendly.android.ui.shell.AppShellScreen
import com.spendly.android.ui.signin.SignInScreen
import com.spendly.android.ui.splash.SplashScreen

/** Central, single-source navigation graph for the Spendly app. */
object SpendlyRoutes {
    const val SPLASH = "splash"
    const val SIGN_IN = "sign-in"
    const val REGISTER = "register"
    const val FORGOT_PASSWORD = "forgot-password"

    /**
     * The authenticated-app shell (bottom-nav + nested tabs). Once the user
     * lands here they cannot press Back to leave into Sign-In — each
     * `onNavigateToDashboard` entry point below pops the originating
     * destination inclusively.
     */
    const val APP_SHELL = "app-shell"

    /**
     * Add Expense form (scr_addexpn1). Shipped as a full-screen route.
     * The Quick-Add FAB on Dashboard + Expenses (story_qpqqn1dd,
     * AC ac_7134e2ae) navigates here via `onNavigateToAddExpense` → the
     * outer NavGraph's ADD_EXPENSE destination. A future refactor may
     * swap this for a ModalBottomSheet for a more dismiss-friendly
     * entry, but the AC ("Tapping FAB navigates to Add Expense") is met
     * by the full-screen route today.
     */
    const val ADD_EXPENSE = "add-expense"

    /**
     * Edit Expense form (scr_editexp1). Opened by tapping a row on the
     * Expense List. Nav arg `expenseId` is read by the ViewModel via
     * SavedStateHandle to fetch + pre-populate the form.
     */
    const val EDIT_EXPENSE_ARG_ID = "expenseId"
    const val EDIT_EXPENSE = "expenses/edit/{$EDIT_EXPENSE_ARG_ID}"
    fun editExpenseRoute(expenseId: String): String = "expenses/edit/$expenseId"

    /**
     * Top-level Settings route (scr_settng01). The primary entry point
     * is the bottom-nav Settings tab inside the shell, but exposing a
     * top-level `/settings` route lets the Dashboard's TopAppBar cog
     * (int_das2set1 in the design spec) deep-link into the screen
     * without going through the shell's tab machinery.
     */
    const val SETTINGS = "settings"

    /**
     * Currency picker (scr_crncy001). Pushed on top of Settings. The
     * picker posts a `savedStateHandle` flag at
     * [CURRENCY_UPDATED_RESULT_KEY] on commit so the previous entry
     * (Settings) can render the "Currency updated." toast on return.
     */
    const val CURRENCY_PICKER = "settings/currency"

    /**
     * Categories list (scr_catlist1). Pushed on top of Settings via
     * `int_set2cat1`. Full-screen route so the back arrow pops back to
     * Settings; renders over the bottom nav bar (same tradeoff as the
     * Currency picker + Add / Edit Expense).
     */
    const val CATEGORIES = "settings/categories"

    /**
     * SavedStateHandle key the Currency picker sets to `true` on a
     * successful commit. Settings reads + clears it in a `LaunchedEffect`
     * tied to the current nav entry so a rotation after the toast has
     * shown doesn't resurrect it.
     */
    const val CURRENCY_UPDATED_RESULT_KEY = "currency_updated"
}

@Composable
fun SpendlyNavGraph() {
    val navController = rememberNavController()

    /**
     * Shared bounce used by every protected destination when [AuthGuard]
     * sees [com.spendly.android.data.auth.AuthState.Unauthenticated]
     * (ac_e1918733). Wipes the back stack so a system Back press from
     * Sign-in cannot re-enter an authenticated route — same semantics as
     * the explicit logout path below.
     */
    val onUnauthenticatedRedirect: () -> Unit = {
        navController.navigate(SpendlyRoutes.SIGN_IN) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = SpendlyRoutes.SPLASH,
    ) {
        composable(SpendlyRoutes.SPLASH) {
            SplashScreen(
                onNavigateToSignIn = {
                    navController.navigate(SpendlyRoutes.SIGN_IN) {
                        popUpTo(SpendlyRoutes.SPLASH) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToDashboard = {
                    navController.navigate(SpendlyRoutes.APP_SHELL) {
                        popUpTo(SpendlyRoutes.SPLASH) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(SpendlyRoutes.SIGN_IN) {
            SignInScreen(
                onNavigateToDashboard = {
                    navController.navigate(SpendlyRoutes.APP_SHELL) {
                        popUpTo(SpendlyRoutes.SIGN_IN) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToForgotPassword = {
                    navController.navigate(SpendlyRoutes.FORGOT_PASSWORD) {
                        launchSingleTop = true
                    }
                },
                onNavigateToRegister = {
                    navController.navigate(SpendlyRoutes.REGISTER) {
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(SpendlyRoutes.REGISTER) {
            RegisterScreen(
                onNavigateToDashboard = {
                    navController.navigate(SpendlyRoutes.APP_SHELL) {
                        popUpTo(SpendlyRoutes.REGISTER) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToSignIn = {
                    navController.navigate(SpendlyRoutes.SIGN_IN) {
                        popUpTo(SpendlyRoutes.REGISTER) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(SpendlyRoutes.FORGOT_PASSWORD) {
            ForgotPasswordScreen(
                onNavigateToSignIn = {
                    // Prefer popping back to an existing Sign-in entry (that
                    // preserves scroll/field state); fall through to a fresh
                    // navigate if the back stack has been pruned.
                    val popped = navController.popBackStack(
                        route = SpendlyRoutes.SIGN_IN,
                        inclusive = false,
                    )
                    if (!popped) {
                        navController.navigate(SpendlyRoutes.SIGN_IN) {
                            launchSingleTop = true
                        }
                    }
                },
            )
        }
        composable(SpendlyRoutes.APP_SHELL) { shellEntry ->
            AuthGuard(onUnauthenticated = onUnauthenticatedRedirect) {
                AppShellScreen(
                onNavigateToAddExpense = {
                    navController.navigate(SpendlyRoutes.ADD_EXPENSE) {
                        launchSingleTop = true
                    }
                },
                onNavigateToEditExpense = { expenseId ->
                    navController.navigate(SpendlyRoutes.editExpenseRoute(expenseId)) {
                        launchSingleTop = true
                    }
                },
                onNavigateToCurrencyPicker = {
                    navController.navigate(SpendlyRoutes.CURRENCY_PICKER) {
                        launchSingleTop = true
                    }
                },
                onNavigateToCategories = {
                    navController.navigate(SpendlyRoutes.CATEGORIES) {
                        launchSingleTop = true
                    }
                },
                onNavigateToSignIn = {
                    // Logout path from the shell's Settings tab. Wipe the
                    // outer back stack (including the shell itself) so
                    // system Back from Sign-in cannot re-enter the
                    // authenticated session — ac_d5d6482f / ac_d9dc2503.
                    navController.navigate(SpendlyRoutes.SIGN_IN) {
                        // TODO(task_kkibvrbo): FLAG_SECURE / setRecentsScreenshotEnabled(false) when real auth lands so the recents thumbnail is not a signed-in snapshot.
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                // Route the currency-updated flag down from the shared
                // APP_SHELL savedStateHandle (which is what the Currency
                // picker writes to on commit — it's the picker's
                // `previousBackStackEntry` in the outer graph). The
                // shell forwards this into its nested Settings tab.
                currencyUpdatedFlow = shellEntry.savedStateHandle
                    .getStateFlow(
                        SpendlyRoutes.CURRENCY_UPDATED_RESULT_KEY,
                        false,
                    ),
                onCurrencyUpdatedConsumed = {
                    shellEntry.savedStateHandle[
                        SpendlyRoutes.CURRENCY_UPDATED_RESULT_KEY,
                    ] = false
                },
                )
            }
        }
        composable(SpendlyRoutes.ADD_EXPENSE) {
            AuthGuard(onUnauthenticated = onUnauthenticatedRedirect) {
                AddExpenseScreen(
                    onDismiss = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                )
            }
        }
        composable(
            route = SpendlyRoutes.EDIT_EXPENSE,
            arguments = listOf(
                navArgument(SpendlyRoutes.EDIT_EXPENSE_ARG_ID) {
                    type = NavType.StringType
                },
            ),
        ) {
            AuthGuard(onUnauthenticated = onUnauthenticatedRedirect) {
                EditExpenseScreen(
                    onDismiss = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                    onDeleted = { navController.popBackStack() },
                )
            }
        }
        composable(SpendlyRoutes.SETTINGS) { entry ->
            // About destination still ships in a follow-up ticket. The
            // host Snackbar inside SettingsScreen surfaces a placeholder
            // for About. Currency picker + Categories are live. Logout
            // (story_xeb1e5fg) is live: NavigateToSignIn clears the
            // entire back stack and lands on the Sign-in route so the
            // user can't press Back to re-enter the authenticated shell.
            AuthGuard(onUnauthenticated = onUnauthenticatedRedirect) {
            SettingsScreen(
                onNavigateToCurrencyPicker = {
                    navController.navigate(SpendlyRoutes.CURRENCY_PICKER) {
                        launchSingleTop = true
                    }
                },
                onNavigateToCategories = {
                    navController.navigate(SpendlyRoutes.CATEGORIES) {
                        launchSingleTop = true
                    }
                },
                onNavigateToAbout = {},
                onNavigateToSignIn = {
                    navController.navigate(SpendlyRoutes.SIGN_IN) {
                        // `popUpTo(0) { inclusive = true }` wipes the
                        // outer back stack (shell + settings + any
                        // nested entries) so system Back from Sign-in
                        // cannot re-enter the authenticated session —
                        // ac_d5d6482f / ac_d9dc2503.
                        // TODO(task_kkibvrbo): FLAG_SECURE / setRecentsScreenshotEnabled(false) when real auth lands so the recents thumbnail is not a signed-in snapshot.
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                currencyUpdatedFlow = entry.savedStateHandle
                    .getStateFlow(
                        SpendlyRoutes.CURRENCY_UPDATED_RESULT_KEY,
                        false,
                    ),
                onCurrencyUpdatedConsumed = {
                    entry.savedStateHandle[
                        SpendlyRoutes.CURRENCY_UPDATED_RESULT_KEY,
                    ] = false
                },
            )
            }
        }
        composable(SpendlyRoutes.CURRENCY_PICKER) {
            AuthGuard(onUnauthenticated = onUnauthenticatedRedirect) {
                CurrencyPickerScreen(
                    onNavigateBack = {
                        // Post the result flag on the *previous* entry
                        // (Settings) so its LaunchedEffect picks it up and
                        // shows the "Currency updated." toast, then pop.
                        navController.previousBackStackEntry
                            ?.savedStateHandle
                            ?.set(SpendlyRoutes.CURRENCY_UPDATED_RESULT_KEY, true)
                        navController.popBackStack()
                    },
                )
            }
        }
        composable(SpendlyRoutes.CATEGORIES) {
            AuthGuard(onUnauthenticated = onUnauthenticatedRedirect) {
                CategoriesScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }
        }
    }
}
