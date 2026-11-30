package com.spendly.android.ui.shell

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
// Material-icons-core (bundled with material3) does not ship a `Dashboard`,
// `Receipt`, or `Category` glyph — those live only in material-icons-extended.
// To stay on the core-only classpath we use the closest core icons:
//   Dashboard -> Home, Expenses -> ShoppingCart, Categories -> List,
//   Settings -> Settings. See ShellTab below for the mapping.
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.spendly.android.R
import com.spendly.android.ui.categories.CategoriesScreen
import com.spendly.android.ui.dashboard.DashboardScreen
import com.spendly.android.ui.expenses.ExpenseListScreen
import com.spendly.android.ui.settings.SettingsScreen

/**
 * Routes nested inside the [AppShellScreen]'s own `NavHost`. These are not
 * part of the top-level [com.spendly.android.ui.SpendlyRoutes] — only the
 * shell knows about them.
 */
object ShellRoutes {
    const val DASHBOARD = "shell/dashboard"
    const val EXPENSES = "shell/expenses"
    const val CATEGORIES = "shell/categories"
    const val SETTINGS = "shell/settings"
}

/**
 * The four tabs exposed by the bottom-navigation bar of the app shell.
 *
 * This enum IS the shell's state machine: route, labels, test tags, and
 * icon pairs all live here. Keeping them together makes it trivial to
 * reason about the bar from a unit test without a `TestNavHostController`.
 */
enum class ShellTab(
    val route: String,
    @StringRes val labelRes: Int,
    val testTag: String,
    val outlinedIcon: ImageVector,
    val filledIcon: ImageVector,
) {
    Dashboard(
        route = ShellRoutes.DASHBOARD,
        labelRes = R.string.shell_tab_dashboard,
        testTag = "shell-tab-dashboard",
        outlinedIcon = Icons.Outlined.Home,
        filledIcon = Icons.Filled.Home,
    ),
    Expenses(
        route = ShellRoutes.EXPENSES,
        labelRes = R.string.shell_tab_expenses,
        testTag = "shell-tab-expenses",
        outlinedIcon = Icons.Outlined.ShoppingCart,
        filledIcon = Icons.Filled.ShoppingCart,
    ),
    Categories(
        route = ShellRoutes.CATEGORIES,
        labelRes = R.string.shell_tab_categories,
        testTag = "shell-tab-categories",
        outlinedIcon = Icons.AutoMirrored.Outlined.List,
        filledIcon = Icons.AutoMirrored.Filled.List,
    ),
    Settings(
        route = ShellRoutes.SETTINGS,
        labelRes = R.string.shell_tab_settings,
        testTag = "shell-tab-settings",
        outlinedIcon = Icons.Outlined.Settings,
        filledIcon = Icons.Filled.Settings,
    );

    companion object {
        /** Resolve a destination route back to the owning tab, defaulting to Dashboard. */
        fun fromRoute(route: String?): ShellTab =
            entries.firstOrNull { it.route == route } ?: Dashboard
    }
}

/**
 * The authenticated-app shell. Landing here means the user is signed in
 * (splash has already probed the token). The shell owns its own nested
 * [NavHostController] so swapping tabs never touches the outer navigator —
 * i.e. the user cannot hit the system Back button and land in Sign-In.
 *
 * [onNavigateToAddExpense] routes the Dashboard + Expense List FABs back up
 * to the outer [com.spendly.android.ui.SpendlyNavGraph], which owns the
 * ADD_EXPENSE destination so the Add Expense form renders over the bottom
 * nav bar (full-screen presentation per the design-spec tradeoff noted in
 * `AddExpenseScreen`).
 */
@Composable
fun AppShellScreen(
    onNavigateToAddExpense: () -> Unit,
    onNavigateToEditExpense: (String) -> Unit,
    onNavigateToCurrencyPicker: () -> Unit,
    onNavigateToCategories: () -> Unit,
    onNavigateToSignIn: () -> Unit,
    currencyUpdatedFlow: kotlinx.coroutines.flow.StateFlow<Boolean>,
    onCurrencyUpdatedConsumed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shellNavController = rememberNavController()
    val currentEntry by shellNavController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route
    val selectedTab = ShellTab.fromRoute(currentRoute)

    AppShellContent(
        selectedTab = selectedTab,
        onTabSelected = { tab -> shellNavController.navigateToTab(tab) },
        modifier = modifier,
    ) { innerPadding ->
        NavHost(
            navController = shellNavController,
            startDestination = ShellRoutes.DASHBOARD,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(ShellRoutes.DASHBOARD) {
                DashboardScreen(
                    onSettingsTapped = {},
                    onAddExpenseTapped = onNavigateToAddExpense,
                )
            }
            composable(ShellRoutes.EXPENSES) {
                ExpenseListScreen(
                    onExpenseTapped = onNavigateToEditExpense,
                    onAddExpenseTapped = onNavigateToAddExpense,
                )
            }
            composable(ShellRoutes.CATEGORIES) {
                // Bottom-nav Categories tab: renders the same screen as
                // the Settings → Categories route but passes `null` for
                // `onNavigateBack` so CategoriesScreen omits its
                // top-bar back arrow (sibling tab destinations
                // Dashboard / Expenses / Settings share this
                // bare-top-bar treatment — tabs are roots, not pushes).
                // The Settings Categories row still routes to the
                // outer-graph Categories destination which passes a
                // real popBackStack lambda.
                CategoriesScreen(onNavigateBack = null)
            }
            composable(ShellRoutes.SETTINGS) {
                // Categories destination now routes up to the outer
                // graph so it renders over the bottom nav bar (same
                // tradeoff as Add / Edit Expense). About still ships
                // in a follow-up ticket; the Snackbar placeholder
                // inside SettingsScreen covers it. Logout
                // (story_xeb1e5fg) is live: NavigateToSignIn bubbles
                // up through onNavigateToSignIn so the OUTER graph can
                // wipe its back stack and route to Sign-in — the
                // shell's own NavController doesn't know about the
                // Sign-in destination. Currency picker is live.
                SettingsScreen(
                    onNavigateToCurrencyPicker = onNavigateToCurrencyPicker,
                    onNavigateToCategories = onNavigateToCategories,
                    onNavigateToAbout = {},
                    onNavigateToSignIn = onNavigateToSignIn,
                    currencyUpdatedFlow = currencyUpdatedFlow,
                    onCurrencyUpdatedConsumed = onCurrencyUpdatedConsumed,
                )
            }
        }
    }
}

/**
 * Pure render surface: the Scaffold + bottom-nav wrapper, decoupled from any
 * live `NavController`. Preview and Paparazzi drive this directly with each
 * [ShellTab] value and a dummy content lambda, which is what lets us assert
 * every selected-state variant without spinning up Compose navigation.
 */
@Composable
fun AppShellContent(
    selectedTab: ShellTab,
    onTabSelected: (ShellTab) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("app-shell-root"),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                modifier = Modifier.testTag("app-shell-bottom-bar"),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                val selectedSuffix = stringResource(R.string.shell_tab_selected_suffix)
                ShellTab.entries.forEach { tab ->
                    val label = stringResource(tab.labelRes)
                    val isSelected = tab == selectedTab
                    NavigationBarItem(
                        modifier = Modifier
                            .testTag(tab.testTag)
                            .semantics {
                                // Compose already surfaces `selected` state on
                                // NavigationBarItem for accessibility services,
                                // but we also announce "<label>, selected" for
                                // the selected item so TalkBack maps 1:1 to
                                // the design spec's `aria-current=page` intent.
                                contentDescription = if (isSelected) {
                                    label + selectedSuffix
                                } else {
                                    label
                                }
                            },
                        selected = isSelected,
                        onClick = { onTabSelected(tab) },
                        icon = {
                            Icon(
                                imageVector = if (isSelected) tab.filledIcon else tab.outlinedIcon,
                                // decorative — item-level semantics above already
                                // provides contentDescription; null here prevents
                                // TalkBack from double-announcing the label.
                                contentDescription = null,
                            )
                        },
                        label = { Text(text = label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("app-shell-content"),
        ) {
            content(innerPadding)
        }
    }
}

/**
 * Per-tab navigate + save/restore pattern recommended by the Navigation
 * Compose guide. Popping to the graph's start destination (Dashboard) with
 * `saveState = true` keeps per-tab back stacks isolated; `launchSingleTop`
 * prevents stacking identical destinations when the user taps the current
 * tab; `restoreState = true` re-hydrates any previously-saved state.
 */
private fun NavHostController.navigateToTab(tab: ShellTab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
