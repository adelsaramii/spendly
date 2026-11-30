package com.spendly.android.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.spendly.android.data.auth.AuthRepository
import com.spendly.android.data.auth.AuthState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/**
 * Compose-level navigation guard (task_kkibvrbo / ac_e1918733).
 *
 * Wraps a protected destination so that whenever the observed [AuthState]
 * flips to [AuthState.Unauthenticated] (because the refresh token expired,
 * the server revoked it, or the user logged out from another tab), the
 * guard invokes [onUnauthenticated] exactly once. The parent NavHost is
 * responsible for the actual `navigate(SIGN_IN)` call — this guard is
 * route-agnostic so it can wrap bottom-nav tabs, modal routes, and the
 * authenticated-shell alike.
 *
 * ## Why not a NavHost side-effect directly?
 *
 * The composable form means the effect is scoped to the destination
 * (DisposableEffect / LaunchedEffect cancel on departure), so a stale
 * logout from the previous destination cannot accidentally redirect the
 * Sign-in screen back to itself.
 */
@Composable
fun AuthGuard(
    onUnauthenticated: () -> Unit,
    viewModel: AuthGuardViewModel = hiltViewModel(),
    content: @Composable () -> Unit,
) {
    val authState by viewModel.authState.collectAsState()
    LaunchedEffect(authState) {
        if (authState is AuthState.Unauthenticated) {
            onUnauthenticated()
        }
    }
    // Render the content even on Unauthenticated so the LaunchedEffect gets
    // to fire; the parent NavHost pops this composable off the stack as the
    // very next frame.
    content()
}

/**
 * ViewModel surface for the auth guard. Narrow by design — exposes only the
 * [StateFlow] the guard needs, so tests can swap the backing [AuthRepository]
 * without taking a full repository dependency.
 */
@HiltViewModel
class AuthGuardViewModel @Inject constructor(
    authRepository: AuthRepository,
) : ViewModel() {
    val authState: StateFlow<AuthState> = authRepository.authState
}
