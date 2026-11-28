package com.spendly.android.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.spendly.android.R
import com.spendly.android.ui.dashboard.DashboardStubScreen
import com.spendly.android.ui.register.RegisterScreen
import com.spendly.android.ui.signin.SignInScreen
import com.spendly.android.ui.splash.SplashScreen
import com.spendly.android.ui.theme.SpendlyTokens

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
        composable(SpendlyRoutes.FORGOT_PASSWORD) { ForgotPasswordStubScreen() }
        composable(SpendlyRoutes.DASHBOARD) { DashboardStubScreen() }
    }
}

/**
 * Placeholder destination for the "Forgot password" link on scr_signin01. The
 * real screen lands in a dedicated ticket; this exists so the Sign-in route is
 * fully navigable and the back stack stays correct.
 */
@Composable
private fun ForgotPasswordStubScreen() {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("forgot-password-stub-root"),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(SpendlyTokens.spacing.space7),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.forgot_password_stub),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}
