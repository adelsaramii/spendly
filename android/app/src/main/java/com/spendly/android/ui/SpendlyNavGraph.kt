package com.spendly.android.ui

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.spendly.android.ui.dashboard.DashboardStubScreen
import com.spendly.android.ui.forgotpw.ForgotPasswordScreen
import com.spendly.android.ui.register.RegisterScreen
import com.spendly.android.ui.signin.SignInScreen
import com.spendly.android.ui.splash.SplashScreen

/** Central, single-source navigation graph for the Spendly app. */
object SpendlyRoutes {
    const val SPLASH = "splash"
    const val SIGN_IN = "sign-in"
    const val REGISTER = "register"
    const val DASHBOARD = "dashboard"
    const val FORGOT_PASSWORD = "forgot-password"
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
                    navController.navigate(SpendlyRoutes.DASHBOARD) {
                        popUpTo(SpendlyRoutes.SPLASH) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(SpendlyRoutes.SIGN_IN) {
            SignInScreen(
                onNavigateToDashboard = {
                    navController.navigate(SpendlyRoutes.DASHBOARD) {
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
                    navController.navigate(SpendlyRoutes.DASHBOARD) {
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
        composable(SpendlyRoutes.DASHBOARD) { DashboardStubScreen() }
    }
}
