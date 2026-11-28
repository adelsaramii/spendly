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
 * back to [SplashDestination.SignIn] — the sign-in flow is a safe default
 * while real auth refresh lands in task_whkrcpuz.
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
