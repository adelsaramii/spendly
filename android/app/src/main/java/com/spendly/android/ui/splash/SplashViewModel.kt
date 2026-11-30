package com.spendly.android.ui.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.android.data.auth.AuthTokenStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * One-shot destination resolver for the splash screen.
 *
 * Reads DataStore once, emits [SplashDestination.SignIn] when no refresh token
 * is stored, [SplashDestination.Dashboard] when one is present. Errors fall
 * back to [SplashDestination.SignIn] — the sign-in flow is a safe default.
 *
 * NOTE (task_kkibvrbo): once [com.spendly.android.network.NetworkAuthRepository]
 * rolls out its hydrate call, this resolver STILL acts as the fast-path
 * (no refresh token -> no reason to wait for a /refresh RTT). The actual
 * token-vs-live-session reconciliation happens in the repository, and a
 * stale refresh token manifests as a 401 on the first protected request,
 * which [com.spendly.android.network.TokenAuthenticator] converts into a
 * session-invalidated event -> the compose [AuthGuard] bounces back to
 * Sign-in. Splitting the responsibilities keeps the splash's latency
 * budget bounded.
 */
sealed interface SplashDestination {
    data object Pending : SplashDestination
    data object SignIn : SplashDestination
    data object Dashboard : SplashDestination
}

@HiltViewModel
class SplashViewModel @Inject constructor(
    private val authTokenStore: AuthTokenStore,
) : ViewModel() {

    private val _destination = MutableStateFlow<SplashDestination>(SplashDestination.Pending)
    val destination: StateFlow<SplashDestination> = _destination.asStateFlow()

    init {
        viewModelScope.launch {
            authTokenStore.hasRefreshToken()
                .catch { _destination.value = SplashDestination.SignIn }
                .collectLatest { hasToken ->
                    _destination.value =
                        if (hasToken) SplashDestination.Dashboard else SplashDestination.SignIn
                }
        }
    }
}
