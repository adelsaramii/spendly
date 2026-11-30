@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.spendly.android.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.spendly.android.R
import com.spendly.android.ui.theme.SpendlyTheme
import com.spendly.android.ui.theme.SpendlyTokens
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Test tags used by UI + screenshot tests on scr_settng01. */
object SettingsTestTags {
    const val ROOT = "settings-root"
    const val IDENTITY_HEADER = "settings-identity-header"
    const val IDENTITY_AVATAR = "settings-identity-avatar"
    const val IDENTITY_EMAIL = "settings-identity-email"
    const val IDENTITY_EMAIL_SKELETON = "settings-identity-email-skeleton"
    const val ROW_CURRENCY = "settings-row-currency"
    const val ROW_CATEGORIES = "settings-row-categories"
    const val ROW_ABOUT = "settings-row-about"
    const val ROW_TRAILING_SKELETON_PREFIX = "settings-row-trailing-skeleton-"
    const val SIGN_OUT = "settings-sign-out"
    const val ERROR_TOAST = "settings-error-toast"
    const val CONFIRM_DIALOG = "settings-confirm-dialog"
    const val CONFIRM_CANCEL = "settings-confirm-cancel"
    const val CONFIRM_SIGN_OUT = "settings-confirm-sign-out"
    const val CONFIRM_PROGRESS = "settings-confirm-progress"
    const val CONFIRM_ERROR = "settings-confirm-error"
}

/**
 * Settings screen — scr_settng01.
 *
 * Mirrors the Dashboard + Edit Expense architecture: a thin
 * [SettingsScreen] that binds to the Hilt ViewModel + drains one-shot
 * [SettingsEvent]s, plus a stateless [SettingsContent] that renders
 * every state deterministically for Paparazzi.
 *
 * Nav callbacks are hoisted so the outer `SpendlyNavGraph` owns the
 * actual navigation decisions — this screen only decides *which* event
 * to fire, not where it goes. Placeholder destinations (Currency,
 * Categories, About) route to the host's Snackbar, while the destructive
 * Sign-out confirm path fires its own one-shot event so the host can
 * replace the placeholder with a real logout action once
 * story_zlaej1za ships.
 */
@Composable
fun SettingsScreen(
    onNavigateToCurrencyPicker: () -> Unit,
    onNavigateToCategories: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onNavigateToSignIn: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    /**
     * Nav-result flag: true after the Currency picker commits a new
     * selection. The host owns the flag's lifecycle so a rotation
     * after the toast has shown doesn't resurrect it — see
     * [onCurrencyUpdatedConsumed].
     *
     * Defaults to a terminal `MutableStateFlow(false)` so Paparazzi +
     * preview can omit the arg without wiring a navigation stack.
     */
    currencyUpdatedFlow: StateFlow<Boolean> = remember { MutableStateFlow(false) },
    onCurrencyUpdatedConsumed: () -> Unit = {},
) {
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val aboutPlaceholder = stringResource(R.string.settings_placeholder_about)
    val currencyUpdatedToast = stringResource(R.string.currency_updated_toast)

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                SettingsEvent.NavigateToCurrencyPicker -> onNavigateToCurrencyPicker()
                // Categories now has a real destination (scr_catlist1
                // ships in story_khqdkjl3), so we no longer show a
                // placeholder Snackbar. About is still snackbar-only
                // until its ticket lands. Logout (story_xeb1e5fg) is
                // live: NavigateToSignIn routes the host to the Sign-in
                // screen after the repository has cleared the session.
                SettingsEvent.NavigateToCategories -> onNavigateToCategories()
                SettingsEvent.NavigateToAbout -> {
                    onNavigateToAbout()
                    snackbarHostState.showSnackbar(aboutPlaceholder)
                }
                SettingsEvent.NavigateToSignIn -> onNavigateToSignIn()
            }
        }
    }

    // Surface the post-commit "Currency updated." toast once per
    // transition: the flag is flipped to true by the Currency picker's
    // pop, we show the snackbar, then clear so the next landing on
    // Settings doesn't re-fire it.
    val currencyUpdated by currencyUpdatedFlow.collectAsState()
    LaunchedEffect(currencyUpdated) {
        if (currencyUpdated) {
            snackbarHostState.showSnackbar(currencyUpdatedToast)
            onCurrencyUpdatedConsumed()
        }
    }

    SettingsContent(
        state = state,
        onCurrencyTap = viewModel::onCurrencyTapped,
        onCategoriesTap = viewModel::onCategoriesTapped,
        onAboutTap = viewModel::onAboutTapped,
        onSignOutTap = viewModel::onSignOutTapped,
        onDismissSignOut = viewModel::onDismissSignOut,
        onConfirmSignOut = viewModel::onConfirmSignOut,
        snackbarHostState = snackbarHostState,
    )
}

/**
 * Pure render surface for scr_settng01. Every state the design spec
 * enumerates (st_settdef1 / st_settload / st_setterr1 / st_settout1)
 * renders here with no side effects, so Paparazzi snapshots each branch
 * deterministically.
 */
@Composable
fun SettingsContent(
    state: SettingsUiState,
    onCurrencyTap: () -> Unit,
    onCategoriesTap: () -> Unit,
    onAboutTap: () -> Unit,
    onSignOutTap: () -> Unit,
    onDismissSignOut: () -> Unit,
    onConfirmSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val title = stringResource(R.string.settings_title)

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag(SettingsTestTags.ROOT),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.semantics {
                            contentDescription = title
                            heading()
                        },
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        SettingsBody(
            padding = innerPadding,
            state = state,
            onCurrencyTap = onCurrencyTap,
            onCategoriesTap = onCategoriesTap,
            onAboutTap = onAboutTap,
            onSignOutTap = onSignOutTap,
        )
    }

    if (state.signOutDialogOpen) {
        ConfirmSignOutDialog(
            inProgress = state.signOutInProgress,
            errorVisible = state.signOutErrorVisible,
            onCancel = onDismissSignOut,
            onConfirm = onConfirmSignOut,
        )
    }
}

@Composable
private fun SettingsBody(
    padding: PaddingValues,
    state: SettingsUiState,
    onCurrencyTap: () -> Unit,
    onCategoriesTap: () -> Unit,
    onAboutTap: () -> Unit,
    onSignOutTap: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = SpendlyTokens.spacing.space5,
                vertical = SpendlyTokens.spacing.space5,
            ),
    ) {
        if (state.mode == SettingsMode.Error) {
            ErrorToast()
            Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))
        }

        IdentityHeader(mode = state.mode, user = state.user)
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space7))

        SettingsRowStack(
            rows = state.rows,
            mode = state.mode,
            onCurrencyTap = onCurrencyTap,
            onCategoriesTap = onCategoriesTap,
            onAboutTap = onAboutTap,
        )

        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space9))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space5))

        SignOutButton(onTap = onSignOutTap)
    }
}

@Composable
private fun ErrorToast() {
    val message = stringResource(R.string.settings_error_toast)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(SettingsTestTags.ERROR_TOAST)
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(SpendlyTokens.spacing.space4),
        )
    }
}

@Composable
private fun IdentityHeader(mode: SettingsMode, user: UserHeader?) {
    val signedInCaption = stringResource(R.string.settings_signed_in_caption)
    val avatarLoadingCd = stringResource(R.string.settings_avatar_loading_cd)
    val avatarErrorCd = stringResource(R.string.settings_avatar_error_cd)
    val avatarHydratedCdFormat = stringResource(R.string.settings_avatar_cd_format)

    val resolvedAvatarCd: String = when (mode) {
        SettingsMode.Loading -> avatarLoadingCd
        SettingsMode.Error -> avatarErrorCd
        SettingsMode.Data -> user?.let { avatarHydratedCdFormat.format(it.email) } ?: avatarLoadingCd
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(SettingsTestTags.IDENTITY_HEADER),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarBlock(
            mode = mode,
            initials = user?.initials,
            contentDescription = resolvedAvatarCd,
        )
        Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space4))
        Column(modifier = Modifier.weight(1f)) {
            when (mode) {
                SettingsMode.Data -> {
                    val email = user?.email.orEmpty()
                    Text(
                        text = email,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.testTag(SettingsTestTags.IDENTITY_EMAIL),
                    )
                }
                SettingsMode.Loading, SettingsMode.Error -> {
                    EmailSkeleton()
                }
            }
            Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space1))
            Text(
                text = signedInCaption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AvatarBlock(mode: SettingsMode, initials: String?, contentDescription: String) {
    val avatarSize = 48.dp
    Box(
        modifier = Modifier
            .size(avatarSize)
            .background(
                color = MaterialTheme.colorScheme.secondary.copy(alpha = AVATAR_FILL_ALPHA),
                shape = CircleShape,
            )
            .testTag(SettingsTestTags.IDENTITY_AVATAR)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        when (mode) {
            SettingsMode.Data -> {
                Text(
                    text = initials ?: "?",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            SettingsMode.Loading, SettingsMode.Error -> {
                // Skeleton glyph: a flat pill inside the circle so the
                // avatar still reads as an identity affordance without
                // leaking any user data.
                Box(
                    modifier = Modifier
                        .size(width = 20.dp, height = 10.dp)
                        .background(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                .copy(alpha = SKELETON_ALPHA),
                            shape = RoundedCornerShape(SpendlyTokens.radius.radiusSm),
                        ),
                )
            }
        }
    }
}

@Composable
private fun EmailSkeleton() {
    Box(
        modifier = Modifier
            .widthIn(min = 160.dp)
            .size(width = 160.dp, height = 16.dp)
            .background(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = SKELETON_ALPHA),
                shape = RoundedCornerShape(SpendlyTokens.radius.radiusSm),
            )
            .testTag(SettingsTestTags.IDENTITY_EMAIL_SKELETON),
    )
}

@Composable
private fun SettingsRowStack(
    rows: List<SettingsRowData>,
    mode: SettingsMode,
    onCurrencyTap: () -> Unit,
    onCategoriesTap: () -> Unit,
    onAboutTap: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(SpendlyTokens.radius.radiusLg),
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            rows.forEachIndexed { index, row ->
                SettingsRow(
                    data = row,
                    mode = mode,
                    onTap = when (row.kind) {
                        SettingsRowKind.Currency -> onCurrencyTap
                        SettingsRowKind.Categories -> onCategoriesTap
                        SettingsRowKind.About -> onAboutTap
                    },
                )
                if (index < rows.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline.copy(alpha = ROW_DIVIDER_ALPHA),
                        modifier = Modifier.padding(horizontal = SpendlyTokens.spacing.space5),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsRow(data: SettingsRowData, mode: SettingsMode, onTap: () -> Unit) {
    val label = stringResource(data.kind.labelRes())
    val tag = data.kind.testTag()
    val trailingUnavailable = stringResource(R.string.settings_row_trailing_unavailable)
    val cdWithValue = stringResource(R.string.settings_row_trailing_cd_format)
    val cdNavigates = stringResource(R.string.settings_row_trailing_navigates_cd_format)

    val resolvedCd: String = when {
        data.kind == SettingsRowKind.Categories -> cdNavigates.format(label)
        data.trailingValue != null -> cdWithValue.format(label, data.trailingValue)
        mode == SettingsMode.Error -> cdWithValue.format(label, trailingUnavailable)
        else -> label
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = resolvedCd
                role = Role.Button
            }
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onTap,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = RoundedCornerShape(SpendlyTokens.radius.radiusSm),
            colors = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            SettingsRowTrailing(data = data, mode = mode)
        }
    }
}

@Composable
private fun SettingsRowTrailing(data: SettingsRowData, mode: SettingsMode) {
    val unavailable = stringResource(R.string.settings_row_trailing_unavailable)
    when (data.kind) {
        SettingsRowKind.Categories -> {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                // decorative — the parent settings row carries the "opens next" semantics via settings_row_trailing_navigates_cd_format.
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        else -> {
            when {
                data.trailingValue != null -> {
                    Text(
                        text = data.trailingValue,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    )
                }
                mode == SettingsMode.Error -> {
                    Text(
                        text = unavailable,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    )
                }
                else -> TrailingSkeleton(kind = data.kind)
            }
        }
    }
}

@Composable
private fun TrailingSkeleton(kind: SettingsRowKind) {
    Box(
        modifier = Modifier
            .size(width = 40.dp, height = 12.dp)
            .background(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = SKELETON_ALPHA),
                shape = RoundedCornerShape(SpendlyTokens.radius.radiusSm),
            )
            .testTag(SettingsTestTags.ROW_TRAILING_SKELETON_PREFIX + kind.name.lowercase()),
    )
}

@Composable
private fun SignOutButton(onTap: () -> Unit) {
    val label = stringResource(R.string.settings_signout_action)
    // Quiet-clay destructive tone per the design spec: Settings uses a
    // subtle warning swatch instead of the full `error` red Material
    // slot. We render through a TextButton with `feedbackWarningFg`
    // (the clay hue from the design tokens) so the destructive affordance
    // reads as serious without shouting.
    val destructiveColor: Color = SpendlyTokens.ColorsLight.feedbackWarningFg
    TextButton(
        onClick = onTap,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(SettingsTestTags.SIGN_OUT)
            .semantics { contentDescription = label },
        colors = ButtonDefaults.textButtonColors(contentColor = destructiveColor),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
        )
    }
}

/**
 * Sign-out confirm dialog. Same focus-on-Cancel-first pattern as the
 * EditExpense `ConfirmDeleteDialog` — we render Cancel in the
 * confirmButton slot (first in the AlertDialog tab order) and the
 * destructive Sign out in the dismissButton slot. Button colouring
 * uses the same quiet-clay destructive swatch as the footer button
 * so the two destructive affordances read consistently.
 *
 * In-progress and error states ride along the dialog itself so the
 * user never loses the confirmation context: while the logout call is
 * in flight Cancel is disabled and the destructive button swaps its
 * label for an indeterminate progress indicator; if the call fails the
 * dialog stays open with an inline retry-prompt line and the
 * destructive button re-enables.
 */
@Composable
private fun ConfirmSignOutDialog(
    inProgress: Boolean,
    errorVisible: Boolean,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val heading = stringResource(R.string.settings_confirm_heading)
    val body = stringResource(R.string.settings_confirm_body)
    val cancelLabel = stringResource(R.string.settings_confirm_cancel)
    val signOutLabel = stringResource(R.string.settings_confirm_sign_out)
    val sheetCd = stringResource(R.string.settings_confirm_sheet_cd)
    val errorLine = stringResource(R.string.settings_confirm_error)

    val destructiveColor: Color = SpendlyTokens.ColorsLight.feedbackWarningFg

    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier
            .testTag(SettingsTestTags.CONFIRM_DIALOG)
            .semantics { contentDescription = sheetCd },
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = heading,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (errorVisible) {
                    Spacer(modifier = Modifier.size(SpendlyTokens.spacing.space2))
                    Text(
                        text = errorLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .testTag(SettingsTestTags.CONFIRM_ERROR)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = onCancel,
                enabled = !inProgress,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(SettingsTestTags.CONFIRM_CANCEL),
            ) {
                Text(cancelLabel)
            }
        },
        dismissButton = {
            Button(
                onClick = onConfirm,
                enabled = !inProgress,
                colors = ButtonDefaults.buttonColors(
                    containerColor = destructiveColor,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(SettingsTestTags.CONFIRM_SIGN_OUT),
            ) {
                if (inProgress) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(18.dp)
                            .testTag(SettingsTestTags.CONFIRM_PROGRESS),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(signOutLabel)
                }
            }
        },
    )
}

private fun SettingsRowKind.labelRes(): Int = when (this) {
    SettingsRowKind.Currency -> R.string.settings_row_currency_label
    SettingsRowKind.Categories -> R.string.settings_row_categories_label
    SettingsRowKind.About -> R.string.settings_row_about_label
}

private fun SettingsRowKind.testTag(): String = when (this) {
    SettingsRowKind.Currency -> SettingsTestTags.ROW_CURRENCY
    SettingsRowKind.Categories -> SettingsTestTags.ROW_CATEGORIES
    SettingsRowKind.About -> SettingsTestTags.ROW_ABOUT
}

private const val AVATAR_FILL_ALPHA: Float = 0.24f
private const val SKELETON_ALPHA: Float = 0.24f
private const val ROW_DIVIDER_ALPHA: Float = 0.4f

// -----------------------------------------------------------------------------
// Previews
// -----------------------------------------------------------------------------

private fun previewDataState(): SettingsUiState = SettingsUiState(
    mode = SettingsMode.Data,
    user = UserHeader(email = "demo@spendly.app", initials = "DE"),
    rows = listOf(
        SettingsRowData(SettingsRowKind.Currency, trailingValue = "USD"),
        SettingsRowData(SettingsRowKind.Categories, trailingValue = null),
        SettingsRowData(SettingsRowKind.About, trailingValue = "1.0.0"),
    ),
)

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun SettingsDefaultPreview() {
    SpendlyTheme {
        SettingsContent(
            state = previewDataState(),
            onCurrencyTap = {}, onCategoriesTap = {}, onAboutTap = {},
            onSignOutTap = {}, onDismissSignOut = {}, onConfirmSignOut = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun SettingsLoadingPreview() {
    SpendlyTheme {
        SettingsContent(
            state = SettingsUiState(mode = SettingsMode.Loading),
            onCurrencyTap = {}, onCategoriesTap = {}, onAboutTap = {},
            onSignOutTap = {}, onDismissSignOut = {}, onConfirmSignOut = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun SettingsErrorPreview() {
    SpendlyTheme {
        SettingsContent(
            state = SettingsUiState(
                mode = SettingsMode.Error,
                rows = SettingsViewModel.ROWS_ERROR_PLACEHOLDER,
            ),
            onCurrencyTap = {}, onCategoriesTap = {}, onAboutTap = {},
            onSignOutTap = {}, onDismissSignOut = {}, onConfirmSignOut = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun SettingsConfirmSignOutPreview() {
    SpendlyTheme {
        SettingsContent(
            state = previewDataState().copy(signOutDialogOpen = true),
            onCurrencyTap = {}, onCategoriesTap = {}, onAboutTap = {},
            onSignOutTap = {}, onDismissSignOut = {}, onConfirmSignOut = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun SettingsConfirmSignOutInProgressPreview() {
    SpendlyTheme {
        SettingsContent(
            state = previewDataState().copy(
                signOutDialogOpen = true,
                signOutInProgress = true,
            ),
            onCurrencyTap = {}, onCategoriesTap = {}, onAboutTap = {},
            onSignOutTap = {}, onDismissSignOut = {}, onConfirmSignOut = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6F1E7L)
@Composable
private fun SettingsConfirmSignOutErrorPreview() {
    SpendlyTheme {
        SettingsContent(
            state = previewDataState().copy(
                signOutDialogOpen = true,
                signOutErrorVisible = true,
            ),
            onCurrencyTap = {}, onCategoriesTap = {}, onAboutTap = {},
            onSignOutTap = {}, onDismissSignOut = {}, onConfirmSignOut = {},
        )
    }
}
