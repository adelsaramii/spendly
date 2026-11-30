@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
)

package com.spendly.android.ui.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.AutofillNode
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalAutofill
import androidx.compose.ui.platform.LocalAutofillTree
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.spendly.android.R
import com.spendly.android.ui.theme.SpendlyTheme
import com.spendly.android.ui.theme.SpendlyTokens

/** Test tags used by UI + screenshot tests; grouped so they're trivial to find. */
object SignInTestTags {
    const val ROOT = "signin-root"
    const val HEADING = "signin-heading"
    const val EMAIL_FIELD = "signin-email"
    const val PASSWORD_FIELD = "signin-password"
    const val PASSWORD_TOGGLE = "signin-password-toggle"
    const val SUBMIT = "signin-submit"
    const val SUBMIT_SPINNER = "signin-submit-spinner"
    const val FORGOT_PASSWORD_LINK = "signin-forgot-password-link"
    const val CREATE_ACCOUNT_LINK = "signin-create-account-link"
    const val INVALID_CREDENTIALS_ROW = "signin-invalid-credentials-row"
}

/**
 * Sign-in screen — scr_signin01.
 *
 * Owns navigation glue; the actual form lives in [SignInScreenContent] so
 * Paparazzi and previews can render every state without a ViewModel or
 * `LaunchedEffect` timers.
 */
@Composable
fun SignInScreen(
    onNavigateToDashboard: () -> Unit,
    onNavigateToForgotPassword: () -> Unit,
    onNavigateToRegister: () -> Unit,
    viewModel: SignInViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val invalidCredentialsMessage = stringResource(R.string.signin_error_invalid_credentials)
    val networkErrorMessage = stringResource(R.string.signin_error_network)
    val retryLabel = stringResource(R.string.signin_snackbar_retry)

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                SignInEvent.NavigateToDashboard -> onNavigateToDashboard()
                SignInEvent.NavigateToForgotPassword -> onNavigateToForgotPassword()
                SignInEvent.NavigateToRegister -> onNavigateToRegister()
            }
        }
    }

    // 401 / network -> Snackbar with a Retry action. Compose has no first-class
    // Toast; Snackbar is the token-safe Material3 equivalent (same pattern
    // Register uses for network errors). Duration = Long ~= 5s on Material3,
    // which matches the spec's "Toast at top for 5s".
    //
    // `showSnackbar` is called directly inside the LaunchedEffect body (not a
    // nested `launch`) so that when `globalError` clears — e.g. the user types
    // into email/password and the ViewModel resets it — the effect is cancelled
    // and the visible Snackbar is dismissed with it. Satisfies AC "401 clears
    // on edit".
    LaunchedEffect(uiState.globalError) {
        val error = uiState.globalError ?: return@LaunchedEffect
        val message = when (error) {
            SignInGlobalError.InvalidCredentials -> invalidCredentialsMessage
            SignInGlobalError.Network -> networkErrorMessage
        }
        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = retryLabel,
            duration = SnackbarDuration.Long,
        )
        when (result) {
            SnackbarResult.ActionPerformed -> viewModel.onSubmit()
            SnackbarResult.Dismissed -> viewModel.onSnackbarDismissed()
        }
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                snackbar = { data ->
                    // Uses default Material3 positioning (bottom of the
                    // Scaffold). The design spec asks for a top toast, but
                    // Material3's SnackbarHost does not expose a first-class
                    // top anchor — see decision #2 on the PR description. We
                    // keep default positioning rather than reach for a
                    // non-standard workaround.
                    Snackbar(snackbarData = data)
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        SignInScreenContent(
            state = uiState,
            onEmailChanged = viewModel::onEmailChanged,
            onPasswordChanged = viewModel::onPasswordChanged,
            onEmailBlur = viewModel::onEmailBlur,
            onPasswordBlur = viewModel::onPasswordBlur,
            onSubmit = viewModel::onSubmit,
            onForgotPasswordTapped = viewModel::onForgotPasswordTapped,
            onCreateAccountTapped = viewModel::onCreateAccountTapped,
            modifier = Modifier.padding(innerPadding),
        )
    }
}

/**
 * Pure composable that renders every state the design spec enumerates. Hoist
 * all callbacks so Paparazzi / previews can drive the states deterministically.
 *
 * `autoFocusEmail` defaults to true so production behaves per spec a11y rule
 * ("Autofocus the email Input on first render"), but Paparazzi overrides it to
 * false so the rendered snapshot does not include a focus halo — the halo
 * changes between runs on some hosts and would make snapshots flaky.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignInScreenContent(
    state: SignInUiState,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onEmailBlur: () -> Unit,
    onPasswordBlur: () -> Unit,
    onSubmit: () -> Unit,
    onForgotPasswordTapped: () -> Unit,
    onCreateAccountTapped: () -> Unit,
    modifier: Modifier = Modifier,
    autoFocusEmail: Boolean = true,
) {
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    val emailFocusRequester = remember { FocusRequester() }

    val fieldsEnabled = !state.isLoading
    val heading = stringResource(R.string.signin_heading)

    // Spec a11y: autofocus email on first render. Guarded by `autoFocusEmail`
    // so Paparazzi/previews skip it (focus halo would add visual noise).
    LaunchedEffect(Unit) {
        if (autoFocusEmail) {
            emailFocusRequester.requestFocus()
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag(SignInTestTags.ROOT),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = SpendlyTokens.spacing.space5,
                    vertical = SpendlyTokens.spacing.space8,
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = SIGN_IN_CARD_MAX_WIDTH_DP.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = heading,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .testTag(SignInTestTags.HEADING)
                        .semantics { contentDescription = heading },
                )

                Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space7))

                AuthCard {
                    EmailField(
                        value = state.email,
                        enabled = fieldsEnabled,
                        error = state.emailError,
                        focusRequester = emailFocusRequester,
                        onChange = onEmailChanged,
                        onBlur = onEmailBlur,
                    )

                    Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))

                    PasswordField(
                        value = state.password,
                        enabled = fieldsEnabled,
                        error = state.passwordError,
                        invalidCredentials = state.globalError is SignInGlobalError.InvalidCredentials,
                        visible = passwordVisible,
                        onVisibilityToggle = { passwordVisible = !passwordVisible },
                        onChange = onPasswordChanged,
                        onBlur = onPasswordBlur,
                    )

                    Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space7))

                    SubmitButton(
                        isLoading = state.isLoading,
                        onClick = onSubmit,
                    )

                    Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space3))

                    ForgotPasswordRow(
                        enabled = fieldsEnabled,
                        onForgotPasswordClick = onForgotPasswordTapped,
                    )
                }

                Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))

                CreateAccountRow(
                    enabled = fieldsEnabled,
                    onCreateAccountClick = onCreateAccountTapped,
                )
            }
        }
    }
}

@Composable
private fun AuthCard(
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SpendlyTokens.spacing.space7),
        ) { content() }
    }
}

@Composable
private fun EmailField(
    value: String,
    enabled: Boolean,
    error: SignInEmailError?,
    focusRequester: FocusRequester,
    onChange: (String) -> Unit,
    onBlur: () -> Unit,
) {
    val label = stringResource(R.string.signin_email_label)
    val placeholder = stringResource(R.string.signin_email_placeholder)
    val showInlineError = error != null

    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        enabled = enabled,
        singleLine = true,
        isError = showInlineError,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .autofill(AutofillType.EmailAddress) { onChange(it) }
            .onFocusChanged { if (!it.isFocused && value.isNotEmpty()) onBlur() }
            .testTag(SignInTestTags.EMAIL_FIELD),
    )

    if (showInlineError) {
        InlineFieldError(stringResource(R.string.signin_error_email_empty))
    }
}

@Composable
private fun PasswordField(
    value: String,
    enabled: Boolean,
    error: SignInPasswordError?,
    invalidCredentials: Boolean,
    visible: Boolean,
    onVisibilityToggle: () -> Unit,
    onChange: (String) -> Unit,
    onBlur: () -> Unit,
) {
    val label = stringResource(R.string.signin_password_label)
    val toggleDescription = stringResource(
        if (visible) R.string.signin_password_hide else R.string.signin_password_show,
    )
    val toggleIcon: ImageVector = PasswordToggleIcon(visible)
    val isError = error != null || invalidCredentials

    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        enabled = enabled,
        singleLine = true,
        isError = isError,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
        ),
        trailingIcon = {
            IconButton(
                onClick = onVisibilityToggle,
                enabled = enabled,
                modifier = Modifier
                    .size(48.dp)
                    .testTag(SignInTestTags.PASSWORD_TOGGLE)
                    .semantics {
                        contentDescription = toggleDescription
                    },
            ) {
                // decorative — parent IconButton carries the semantics.contentDescription for TalkBack.
                Icon(imageVector = toggleIcon, contentDescription = null)
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .autofill(AutofillType.Password) { onChange(it) }
            .onFocusChanged { if (!it.isFocused && value.isNotEmpty()) onBlur() }
            .testTag(SignInTestTags.PASSWORD_FIELD),
    )

    when {
        error != null -> InlineFieldError(stringResource(R.string.signin_error_password_empty))
        invalidCredentials -> InvalidCredentialsRow()
    }
}

@Composable
private fun SubmitButton(
    isLoading: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(R.string.signin_submit)
    val busyLabel = stringResource(R.string.signin_submitting)

    Button(
        onClick = onClick,
        enabled = !isLoading,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(SignInTestTags.SUBMIT)
            .semantics { contentDescription = if (isLoading) busyLabel else label },
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier
                    .size(20.dp)
                    .testTag(SignInTestTags.SUBMIT_SPINNER),
                color = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            Text(label)
        }
    }
}

@Composable
private fun ForgotPasswordRow(
    enabled: Boolean,
    onForgotPasswordClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onForgotPasswordClick,
            enabled = enabled,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(SignInTestTags.FORGOT_PASSWORD_LINK),
        ) {
            Text(stringResource(R.string.signin_forgot_password_link))
        }
    }
}

@Composable
private fun CreateAccountRow(
    enabled: Boolean,
    onCreateAccountClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.signin_create_account_prompt),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
            onClick = onCreateAccountClick,
            enabled = enabled,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(SignInTestTags.CREATE_ACCOUNT_LINK),
        ) {
            Text(stringResource(R.string.signin_create_account_link))
        }
    }
}

@Composable
private fun InlineFieldError(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier
            .padding(top = SpendlyTokens.spacing.space2)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/**
 * Inline row shown beneath the Password input when the server returned 401.
 * Separate from [InlineFieldError] so its `liveRegion` + `testTag` can be
 * asserted independently by UI tests that check the 401 flow.
 */
@Composable
private fun InvalidCredentialsRow() {
    Text(
        text = stringResource(R.string.signin_error_invalid_credentials),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier
            .padding(top = SpendlyTokens.spacing.space2)
            .testTag(SignInTestTags.INVALID_CREDENTIALS_ROW)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Password-visibility toggle icon — vector built from Material symbols. */
@Composable
private fun PasswordToggleIcon(visible: Boolean): ImageVector =
    if (visible) Icons.Filled.Done else Icons.Filled.Lock

/**
 * Lightweight autofill helper: wires a Compose node into the platform autofill
 * manager, so password managers pick up email + password fields. No new
 * dependency — uses the autofill APIs already in Compose foundation.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Modifier.autofill(
    autofillType: AutofillType,
    onFill: (String) -> Unit,
): Modifier {
    val autofillNode = remember {
        AutofillNode(autofillTypes = listOf(autofillType), onFill = onFill)
    }
    val autofill = LocalAutofill.current
    LocalAutofillTree.current += autofillNode
    return this
        .onGloballyPositioned { coordinates ->
            // AndroidAutofill.requestAutofillForNode asserts a non-null bounding
            // box. On API 35+, LaunchedEffect-driven requestFocus can resolve
            // before the first layout pass, so onFocusChanged would otherwise
            // fire with no box set and crash with "requestAutofill called before
            // onChildPositioned()". Setting the box here closes that race.
            autofillNode.boundingBox = coordinates.boundsInWindow()
        }
        .onFocusChanged { focusState ->
            autofill?.apply {
                if (focusState.isFocused) {
                    if (autofillNode.boundingBox != null) {
                        requestAutofillForNode(autofillNode)
                    }
                } else {
                    cancelAutofillForNode(autofillNode)
                }
            }
        }
}

private const val SIGN_IN_CARD_MAX_WIDTH_DP: Int = 420

// -----------------------------------------------------------------------------
// Previews
// -----------------------------------------------------------------------------

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun SignInDefaultPreview() {
    SpendlyTheme {
        SignInScreenContent(
            state = SignInUiState(),
            onEmailChanged = {}, onPasswordChanged = {},
            onEmailBlur = {}, onPasswordBlur = {},
            onSubmit = {}, onForgotPasswordTapped = {}, onCreateAccountTapped = {},
            autoFocusEmail = false,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun SignInLoadingPreview() {
    SpendlyTheme {
        SignInScreenContent(
            state = SignInUiState(
                email = "sam@example.com",
                password = "longenough",
                isLoading = true,
            ),
            onEmailChanged = {}, onPasswordChanged = {},
            onEmailBlur = {}, onPasswordBlur = {},
            onSubmit = {}, onForgotPasswordTapped = {}, onCreateAccountTapped = {},
            autoFocusEmail = false,
        )
    }
}
