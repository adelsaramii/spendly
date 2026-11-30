@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
)

package com.spendly.android.ui.register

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.autofill.AutofillNode
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalAutofill
import androidx.compose.ui.platform.LocalAutofillTree
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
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
import kotlinx.coroutines.launch

/** Test tags used by UI + screenshot tests; grouped so they're trivial to find. */
object RegisterTestTags {
    const val ROOT = "register-root"
    const val HEADING = "register-heading"
    const val EMAIL_FIELD = "register-email"
    const val PASSWORD_FIELD = "register-password"
    const val PASSWORD_TOGGLE = "register-password-toggle"
    const val CURRENCY_FIELD = "register-currency"
    const val SUBMIT = "register-submit"
    const val SUBMIT_SPINNER = "register-submit-spinner"
    const val SIGN_IN_LINK = "register-signin-link"
    const val EMAIL_TAKEN_LINK = "register-email-taken-signin-link"
    const val ERROR_SUMMARY = "register-error-summary"
}

/**
 * Register screen — scr_signup01.
 *
 * Owns navigation glue; the actual form lives in [RegisterScreenContent] so
 * Paparazzi and previews can render every state without a ViewModel.
 */
@Composable
fun RegisterScreen(
    onNavigateToDashboard: () -> Unit,
    onNavigateToSignIn: () -> Unit,
    viewModel: RegisterViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val networkErrorMessage = stringResource(R.string.register_error_network)

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                RegisterEvent.NavigateToDashboard -> onNavigateToDashboard()
                RegisterEvent.NavigateToSignIn -> onNavigateToSignIn()
            }
        }
    }

    // Network failure → Toast-equivalent Snackbar (Compose has no first-class
    // Toast; Snackbar is the token-safe, accessible stand-in Material3 provides).
    LaunchedEffect(uiState.globalError) {
        if (uiState.globalError is RegisterGlobalError.Network) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(networkErrorMessage)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        RegisterScreenContent(
            state = uiState,
            onEmailChanged = viewModel::onEmailChanged,
            onPasswordChanged = viewModel::onPasswordChanged,
            onCurrencyChanged = viewModel::onCurrencyChanged,
            onEmailBlur = viewModel::onEmailBlur,
            onPasswordBlur = viewModel::onPasswordBlur,
            onCurrencyFocus = viewModel::onCurrencyFocus,
            onCurrencyBlur = viewModel::onCurrencyBlur,
            onSubmit = viewModel::onSubmit,
            onSignInLinkTapped = viewModel::onSignInLinkTapped,
            modifier = Modifier.padding(innerPadding),
        )
    }
}

/**
 * Pure composable that renders every state the design spec enumerates. Hoist
 * all callbacks so Paparazzi / previews can drive the states deterministically.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreenContent(
    state: RegisterUiState,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onCurrencyChanged: (String) -> Unit,
    onEmailBlur: () -> Unit,
    onPasswordBlur: () -> Unit,
    onCurrencyFocus: () -> Unit,
    onCurrencyBlur: () -> Unit,
    onSubmit: () -> Unit,
    onSignInLinkTapped: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var currencyExpanded by remember { mutableStateOf(false) }

    val fieldsEnabled = !state.isLoading
    val heading = stringResource(R.string.register_heading)

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag(RegisterTestTags.ROOT),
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
                .widthIn(max = REGISTER_CARD_MAX_WIDTH_DP.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = heading,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .testTag(RegisterTestTags.HEADING)
                    .semantics { contentDescription = heading },
            )

            Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space7))

            AuthCard {
                ErrorSummaryForScreenReaders(state = state)

                EmailField(
                    value = state.email,
                    enabled = fieldsEnabled,
                    error = state.emailError,
                    globalEmailTaken = state.globalError is RegisterGlobalError.EmailAlreadyRegistered,
                    onChange = onEmailChanged,
                    onBlur = onEmailBlur,
                    onEmailTakenSignInTapped = onSignInLinkTapped,
                )

                Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))

                PasswordField(
                    value = state.password,
                    enabled = fieldsEnabled,
                    error = state.passwordError,
                    visible = passwordVisible,
                    onVisibilityToggle = { passwordVisible = !passwordVisible },
                    onChange = onPasswordChanged,
                    onBlur = onPasswordBlur,
                )

                Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))

                CurrencyField(
                    value = state.currency,
                    enabled = fieldsEnabled,
                    error = state.currencyError,
                    expanded = currencyExpanded,
                    onExpandedChange = { currencyExpanded = it && fieldsEnabled },
                    onChange = {
                        currencyExpanded = false
                        onCurrencyChanged(it)
                    },
                    onFocus = onCurrencyFocus,
                    onBlur = onCurrencyBlur,
                )

                Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space7))

                SubmitButton(
                    isLoading = state.isLoading,
                    onClick = onSubmit,
                )
            }

            Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))

            SignInRow(
                enabled = fieldsEnabled,
                onSignInClick = onSignInLinkTapped,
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
    error: EmailError?,
    globalEmailTaken: Boolean,
    onChange: (String) -> Unit,
    onBlur: () -> Unit,
    onEmailTakenSignInTapped: () -> Unit,
) {
    val label = stringResource(R.string.register_email_label)
    val showInlineError = error != null
    val showTakenError = globalEmailTaken

    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        enabled = enabled,
        singleLine = true,
        isError = showInlineError || showTakenError,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .autofill(AutofillType.EmailAddress) { onChange(it) }
            .onFocusChanged { if (!it.isFocused && value.isNotEmpty()) onBlur() }
            .testTag(RegisterTestTags.EMAIL_FIELD),
    )

    when {
        showInlineError -> InlineFieldError(
            stringResource(R.string.register_error_email_invalid),
        )

        showTakenError -> EmailTakenError(onSignInClick = onEmailTakenSignInTapped)
    }
}

@Composable
private fun PasswordField(
    value: String,
    enabled: Boolean,
    error: PasswordError?,
    visible: Boolean,
    onVisibilityToggle: () -> Unit,
    onChange: (String) -> Unit,
    onBlur: () -> Unit,
) {
    val label = stringResource(R.string.register_password_label)
    val helper = stringResource(R.string.register_password_helper)
    val toggleDescription = stringResource(
        if (visible) R.string.register_password_hide else R.string.register_password_show,
    )
    val toggleIcon: ImageVector = PasswordToggleIcon(visible)

    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        enabled = enabled,
        singleLine = true,
        isError = error != null,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Next,
        ),
        supportingText = if (error == null) {
            { Text(helper) }
        } else {
            null
        },
        trailingIcon = {
            IconButton(
                onClick = onVisibilityToggle,
                enabled = enabled,
                modifier = Modifier
                    .size(48.dp)
                    .testTag(RegisterTestTags.PASSWORD_TOGGLE)
                    .semantics { contentDescription = toggleDescription },
            ) {
                // decorative — parent IconButton carries the semantics.contentDescription for TalkBack.
                Icon(imageVector = toggleIcon, contentDescription = null)
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .autofill(AutofillType.NewPassword) { onChange(it) }
            .onFocusChanged { if (!it.isFocused && value.isNotEmpty()) onBlur() }
            .testTag(RegisterTestTags.PASSWORD_FIELD),
    )

    if (error != null) {
        InlineFieldError(stringResource(R.string.register_error_password_too_short))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CurrencyField(
    value: String?,
    enabled: Boolean,
    error: CurrencyError?,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onChange: (String) -> Unit,
    onFocus: () -> Unit,
    onBlur: () -> Unit,
) {
    val label = stringResource(R.string.register_currency_label)
    val placeholder = stringResource(R.string.register_currency_placeholder)
    val expandDescription = stringResource(R.string.register_currency_expand)

    // Type-ahead buffer. Seeded from the current committed value so the field
    // shows e.g. "USD" after selection; re-synced whenever `value` changes
    // externally (e.g. ViewModel reset). Design spec a11y requires that the
    // Currency Select be keyboard-navigable with type-ahead, so the anchor is
    // editable and the dropdown filters by case-insensitive prefix.
    var query by rememberSaveable(value) { mutableStateOf(value.orEmpty()) }
    val filtered = remember(query) { filterCurrencies(RegisterCurrencies.codes, query) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(RegisterTestTags.CURRENCY_FIELD),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { input ->
                // Normalize to upper-case so what the user sees and what the
                // ViewModel receives match the canonical currency codes.
                val normalized = input.uppercase()
                query = normalized
                if (!expanded) onExpandedChange(true)
            },
            enabled = enabled,
            isError = error != null,
            singleLine = true,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Done,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryEditable, enabled = enabled)
                .onFocusChanged { focusState ->
                    if (focusState.isFocused) {
                        onFocus()
                    } else {
                        // If the user typed a valid code without tapping an item,
                        // commit it; otherwise snap back to the last committed
                        // value so the anchor never shows a half-typed string.
                        val match = RegisterCurrencies.codes.firstOrNull { it == query }
                        if (match != null && match != value) {
                            onChange(match)
                        } else {
                            query = value.orEmpty()
                        }
                        onBlur()
                    }
                }
                .semantics { contentDescription = expandDescription },
        )

        if (filtered.isNotEmpty()) {
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) },
            ) {
                filtered.forEach { code ->
                    DropdownMenuItem(
                        text = { Text(code) },
                        onClick = {
                            query = code
                            onChange(code)
                        },
                    )
                }
            }
        }
    }

    if (error != null) {
        InlineFieldError(stringResource(R.string.register_error_currency_missing))
    }
}

@Composable
private fun SubmitButton(
    isLoading: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(R.string.register_submit)
    val busyLabel = stringResource(R.string.register_submitting)

    Button(
        onClick = onClick,
        enabled = !isLoading,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(RegisterTestTags.SUBMIT)
            .semantics { contentDescription = if (isLoading) busyLabel else label },
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier
                    .size(20.dp)
                    .testTag(RegisterTestTags.SUBMIT_SPINNER),
                color = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            Text(label)
        }
    }
}

@Composable
private fun SignInRow(
    enabled: Boolean,
    onSignInClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.register_signin_prompt),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
            onClick = onSignInClick,
            enabled = enabled,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(RegisterTestTags.SIGN_IN_LINK),
        ) {
            Text(stringResource(R.string.register_signin_link))
        }
    }
}

@Composable
private fun InlineFieldError(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(top = SpendlyTokens.spacing.space2),
    )
}

@Composable
private fun EmailTakenError(onSignInClick: () -> Unit) {
    Column(modifier = Modifier.padding(top = SpendlyTokens.spacing.space2)) {
        Text(
            text = stringResource(R.string.register_error_email_taken),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        TextButton(
            onClick = onSignInClick,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(RegisterTestTags.EMAIL_TAKEN_LINK),
        ) {
            Text(stringResource(R.string.register_signin_link))
        }
    }
}

/**
 * Invisible-to-sighted summary used by screen readers when multiple fields
 * fail at once. Content is empty when the form is valid so we never announce
 * a stale summary. The `liveRegion = Polite` tag makes TalkBack read any
 * added lines when the user taps Create account.
 */
@Composable
private fun ErrorSummaryForScreenReaders(state: RegisterUiState) {
    val label = stringResource(R.string.register_error_summary_label)
    val emailError = stringResource(R.string.register_error_email_invalid)
    val passwordError = stringResource(R.string.register_error_password_too_short)
    val currencyError = stringResource(R.string.register_error_currency_missing)

    val entries = buildList {
        if (state.emailError != null) add(emailError)
        if (state.passwordError != null) add(passwordError)
        if (state.currencyError != null) add(currencyError)
    }

    if (entries.size < 2) return

    val summary = buildString {
        append(label)
        entries.forEach { entry ->
            append(' ')
            append(entry)
        }
    }

    Text(
        text = "",
        modifier = Modifier
            .fillMaxWidth()
            .testTag(RegisterTestTags.ERROR_SUMMARY)
            .semantics {
                contentDescription = summary
                liveRegion = LiveRegionMode.Polite
            },
    )
}

/** Password-visibility toggle icon — vector built from Material symbols. */
@Composable
private fun PasswordToggleIcon(visible: Boolean): ImageVector =
    if (visible) Icons.Filled.Done else Icons.Filled.Lock

/**
 * Lightweight autofill helper: wires a Compose node into the platform autofill
 * manager, so password managers pick up email + new-password fields. No new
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

private const val REGISTER_CARD_MAX_WIDTH_DP: Int = 420

// -----------------------------------------------------------------------------
// Previews
// -----------------------------------------------------------------------------

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun RegisterDefaultPreview() {
    SpendlyTheme {
        RegisterScreenContent(
            state = RegisterUiState(),
            onEmailChanged = {}, onPasswordChanged = {}, onCurrencyChanged = {},
            onEmailBlur = {}, onPasswordBlur = {}, onCurrencyFocus = {}, onCurrencyBlur = {},
            onSubmit = {}, onSignInLinkTapped = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun RegisterLoadingPreview() {
    SpendlyTheme {
        RegisterScreenContent(
            state = RegisterUiState(
                email = "sam@example.com",
                password = "longenough",
                currency = "USD",
                isLoading = true,
            ),
            onEmailChanged = {}, onPasswordChanged = {}, onCurrencyChanged = {},
            onEmailBlur = {}, onPasswordBlur = {}, onCurrencyFocus = {}, onCurrencyBlur = {},
            onSubmit = {}, onSignInLinkTapped = {},
        )
    }
}
