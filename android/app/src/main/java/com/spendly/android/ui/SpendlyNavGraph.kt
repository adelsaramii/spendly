package com.spendly.android.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.spendly.android.ui.expenses.add.AddExpenseScreen
import com.spendly.android.ui.expenses.edit.EditExpenseScreen
import com.spendly.android.ui.forgotpw.ForgotPasswordScreen
import com.spendly.android.ui.register.RegisterScreen
import com.spendly.android.ui.settings.SettingsScreen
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
     * Add Expense form (scr_addexpn1). Shipped as a full-screen route for
     * this slice; will upgrade to a ModalBottomSheet once the Quick-Add FAB
     * ticket (story_qpqqn1dd) lands and we need the sheet dismissal
     * behaviour.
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
}

@Composable
fun SpendlyNavGraph() {
    val navController = rememberNavController()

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
        composable(SpendlyRoutes.APP_SHELL) {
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
            )
        }
        composable(SpendlyRoutes.ADD_EXPENSE) {
            AddExpenseScreen(
                onDismiss = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
            )
        }
        composable(
            route = SpendlyRoutes.EDIT_EXPENSE,
            arguments = listOf(
                navArgument(SpendlyRoutes.EDIT_EXPENSE_ARG_ID) {
                    type = NavType.StringType
                },
            ),
        ) {
            EditExpenseScreen(
                onDismiss = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
                onDeleted = { navController.popBackStack() },
            )
        }
        composable(SpendlyRoutes.SETTINGS) {
            // Currency / Categories / About destinations and the real
            // logout path all ship in follow-up tickets (story_f5ciyw89,
            // story_khqdkjl3, story_zlaej1za). The host Snackbar inside
            // SettingsScreen already surfaces a placeholder on every
            // tap, so passing no-op lambdas here keeps the outer graph
            // honest until those PRs land.
            SettingsScreen(
                onNavigateToCurrencyPicker = {},
                onNavigateToCategories = {},
                onNavigateToAbout = {},
                onSignOutRequested = {},
            )
        }
    }
}
