package com.spendly.android.ui

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.spendly.android.ui.dashboard.DashboardStubScreen
import com.spendly.android.ui.register.RegisterScreen
import com.spendly.android.ui.signin.SignInStubScreen
import com.spendly.android.ui.splash.SplashScreen

/** Central, single-source navigation graph for the Spendly app. */
object SpendlyRoutes {
    const val SPLASH = "splash"
    const val SIGN_IN = "sign-in"
    const val REGISTER = "register"
    const val DASHBOARD = "dashboard"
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
        composable(SpendlyRoutes.SIGN_IN) { SignInStubScreen() }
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
        composable(SpendlyRoutes.DASHBOARD) { DashboardStubScreen() }
    }
}
