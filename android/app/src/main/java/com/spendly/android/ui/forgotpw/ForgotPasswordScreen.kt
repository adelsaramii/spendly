@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
)

package com.spendly.android.ui.forgotpw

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
import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.AutofillNode
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalAutofill
import androidx.compose.ui.platform.LocalAutofillTree
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.spendly.android.R
import com.spendly.android.ui.theme.SpendlyTheme
import com.spendly.android.ui.theme.SpendlyTokens

/** Test tags used by UI + screenshot tests; grouped so they're trivial to find. */
object ForgotPasswordTestTags {
    const val ROOT = "forgotpw-root"
    const val HEADING = "forgotpw-heading"
    const val BODY = "forgotpw-body"
    const val EMAIL_FIELD = "forgotpw-email"
    const val EMAIL_ERROR = "forgotpw-email-error"
    const val SUBMIT = "forgotpw-submit"
    const val SUBMIT_SPINNER = "forgotpw-submit-spinner"
    const val BACK_LINK = "forgotpw-back-link"
    const val SUCCESS_BLOCK = "forgotpw-success-block"
    const val SUCCESS_ICON = "forgotpw-success-icon"
    const val SUCCESS_HEADING = "forgotpw-success-heading"
    const val SUCCESS_BODY = "forgotpw-success-body"
}

/**
 * Forgot-password screen — scr_forgot01.
 *
 * Owns navigation glue; the actual form lives in [ForgotPasswordScreenContent]
 * so Paparazzi and previews can render every state without a ViewModel or
 * `LaunchedEffect` timers.
 */
@Composable
fun ForgotPasswordScreen(
    onNavigateToSignIn: () -> Unit,
    viewModel: ForgotPasswordViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val networkErrorMessage = stringResource(R.string.forgot_error_network)
    val retryLabel = stringResource(R.string.forgot_error_retry_action)

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                ForgotPasswordEvent.NavigateToSignIn -> onNavigateToSignIn()
            }
        }
    }

    // Network -> Snackbar with a Retry action. `showSnackbar` is called
    // DIRECTLY in the LaunchedEffect body (not wrapped in a nested
    // `launch`) so that when `globalError` clears — e.g. the user types
    // into the email field and the ViewModel resets it — the effect is
    // cancelled and the visible Snackbar is dismissed with it. This is the
    // exact pattern that the SignIn CQ reject on PR #41 taught us to
    // preserve: wrapping it in coroutineScope.launch breaks the dismissal.
    LaunchedEffect(uiState.globalError) {
        val error = uiState.globalError ?: return@LaunchedEffect
        val message = when (error) {
            ForgotPasswordGlobalError.Network -> networkErrorMessage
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
                snackbar = { data -> Snackbar(snackbarData = data) },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        ForgotPasswordScreenContent(
            state = uiState,
            onEmailChanged = viewModel::onEmailChanged,
            onEmailBlur = viewModel::onEmailBlur,
            onSubmit = viewModel::onSubmit,
            onBackToSignInTapped = viewModel::onBackToSignInTapped,
            modifier = Modifier.padding(innerPadding),
        )
    }
}

/**
 * Pure composable that renders every state the design spec enumerates. Hoist
 * all callbacks so Paparazzi / previews can drive the states deterministically.
 *
 * `autoFocus` governs every requestFocus() call this composable issues — the
 * email field in the form states and the confirmation heading in the success
 * state. Defaults to true so production behaves per spec a11y rules
 * ("Autofocus the email Input on first render" and "Autofocus confirmation
 * heading on success"), but Paparazzi overrides it to false so rendered
 * snapshots do not include a focus halo — the halo changes between runs on
 * some hosts and would make snapshots flaky.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForgotPasswordScreenContent(
    state: ForgotPasswordUiState,
    onEmailChanged: (String) -> Unit,
    onEmailBlur: () -> Unit,
    onSubmit: () -> Unit,
    onBackToSignInTapped: () -> Unit,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = true,
) {
    val emailFocusRequester = remember { FocusRequester() }
    val successHeadingFocusRequester = remember { FocusRequester() }

    val heading = stringResource(R.string.forgot_heading)
    val body = stringResource(R.string.forgot_body)
    val fieldsEnabled = !state.isLoading

    // Spec a11y: autofocus email on first render in default state only.
    // In the success state we move focus to the confirmation heading
    // instead (handled by its own LaunchedEffect below).
    LaunchedEffect(Unit) {
        if (autoFocus && !state.isSubmitted) {
            emailFocusRequester.requestFocus()
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag(ForgotPasswordTestTags.ROOT),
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
                    .widthIn(max = FORGOT_CARD_MAX_WIDTH_DP.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = heading,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .testTag(ForgotPasswordTestTags.HEADING)
                        .semantics { contentDescription = heading },
                )

                Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space7))

                AuthCard {
                    if (state.isSubmitted) {
                        SuccessBlock(
                            headingFocusRequester = successHeadingFocusRequester,
                            autoFocusHeading = autoFocus,
                        )
                    } else {
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(ForgotPasswordTestTags.BODY),
                        )

                        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))

                        EmailField(
                            value = state.email,
                            enabled = fieldsEnabled,
                            error = state.emailError,
                            focusRequester = emailFocusRequester,
                            onChange = onEmailChanged,
                            onBlur = onEmailBlur,
                        )

                        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space7))

                        SubmitButton(
                            isLoading = state.isLoading,
                            onClick = onSubmit,
                        )
                    }
                }

                Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))

                // Per spec, "Back to sign in" is the last tab stop in EVERY
                // state — visible in default, loading, success, validation,
                // and error.
                BackToSignInRow(
                    // Disable during an in-flight request so the user can't
                    // race navigation against the response, but keep it
                    // enabled in every other state including success.
                    enabled = !state.isLoading,
                    onBackClick = onBackToSignInTapped,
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
    error: ForgotPasswordEmailError?,
    focusRequester: FocusRequester,
    onChange: (String) -> Unit,
    onBlur: () -> Unit,
) {
    val label = stringResource(R.string.forgot_email_label)
    val showInlineError = error != null

    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        enabled = enabled,
        singleLine = true,
        isError = showInlineError,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Done,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .autofill(AutofillType.EmailAddress) { onChange(it) }
            .onFocusChanged { if (!it.isFocused && value.isNotEmpty()) onBlur() }
            .testTag(ForgotPasswordTestTags.EMAIL_FIELD),
    )

    if (showInlineError) {
        InlineFieldError(stringResource(R.string.forgot_email_error_invalid))
    }
}

@Composable
private fun SubmitButton(
    isLoading: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(R.string.forgot_submit)
    val busyLabel = stringResource(R.string.forgot_submitting)

    Button(
        onClick = onClick,
        enabled = !isLoading,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(ForgotPasswordTestTags.SUBMIT)
            .semantics { contentDescription = if (isLoading) busyLabel else label },
    ) {
        if (isLoading) {
            // Per spec: button label stays (hidden behind spinner, same as
            // SignIn pattern). We render the spinner in place of the text so
            // the button height stays stable.
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier
                    .size(20.dp)
                    .testTag(ForgotPasswordTestTags.SUBMIT_SPINNER),
                color = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            Text(label)
        }
    }
}

@Composable
private fun SuccessBlock(
    headingFocusRequester: FocusRequester,
    autoFocusHeading: Boolean,
) {
    val heading = stringResource(R.string.forgot_success_heading)
    val body = stringResource(R.string.forgot_success_body)
    val iconDescription = stringResource(R.string.forgot_success_icon_description)

    // Spec a11y: on success, move focus to the confirmation heading and
    // announce via aria-live=polite. Compose maps the second to
    // `liveRegion = LiveRegionMode.Polite`; the first is a focus request.
    LaunchedEffect(Unit) {
        if (autoFocusHeading) {
            headingFocusRequester.requestFocus()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ForgotPasswordTestTags.SUCCESS_BLOCK)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            // Spec allows Icons.Filled.Done or MarkEmailRead; Done is in
            // material-icons-core which is the icon set already bundled
            // by material3. MarkEmailRead lives in material-icons-extended,
            // which is not on the classpath — adding it for a single glyph
            // would ship ~2MB of unused icons.
            imageVector = Icons.Filled.Done,
            contentDescription = iconDescription,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(SpendlyTokens.spacing.space9)
                .testTag(ForgotPasswordTestTags.SUCCESS_ICON),
        )

        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))

        Text(
            text = heading,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .focusRequester(headingFocusRequester)
                .focusable()
                .testTag(ForgotPasswordTestTags.SUCCESS_HEADING)
                .semantics {
                    contentDescription = heading
                    heading()
                },
        )

        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space3))

        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(ForgotPasswordTestTags.SUCCESS_BODY),
        )
    }
}

@Composable
private fun BackToSignInRow(
    enabled: Boolean,
    onBackClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onBackClick,
            enabled = enabled,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(ForgotPasswordTestTags.BACK_LINK),
        ) {
            Text(stringResource(R.string.forgot_back_link))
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
            .testTag(ForgotPasswordTestTags.EMAIL_ERROR)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/**
 * Lightweight autofill helper: wires a Compose node into the platform autofill
 * manager, so password managers pick up email fields. No new dependency —
 * uses the autofill APIs already in Compose foundation. Matches the helper in
 * SignInScreen.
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
            // box and nothing else populates it, so without this a focus event
            // crashes with "requestAutofill called before onChildPositioned()".
            // Same guard as the helper in SignInScreen.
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

private const val FORGOT_CARD_MAX_WIDTH_DP: Int = 420

// -----------------------------------------------------------------------------
// Previews
// -----------------------------------------------------------------------------

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun ForgotPasswordDefaultPreview() {
    SpendlyTheme {
        ForgotPasswordScreenContent(
            state = ForgotPasswordUiState(),
            onEmailChanged = {}, onEmailBlur = {},
            onSubmit = {}, onBackToSignInTapped = {},
            autoFocus = false,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun ForgotPasswordLoadingPreview() {
    SpendlyTheme {
        ForgotPasswordScreenContent(
            state = ForgotPasswordUiState(
                email = "sam@example.com",
                isLoading = true,
            ),
            onEmailChanged = {}, onEmailBlur = {},
            onSubmit = {}, onBackToSignInTapped = {},
            autoFocus = false,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun ForgotPasswordSuccessPreview() {
    SpendlyTheme {
        ForgotPasswordScreenContent(
            state = ForgotPasswordUiState(
                email = "sam@example.com",
                isSubmitted = true,
            ),
            onEmailChanged = {}, onEmailBlur = {},
            onSubmit = {}, onBackToSignInTapped = {},
            autoFocus = false,
        )
    }
}
