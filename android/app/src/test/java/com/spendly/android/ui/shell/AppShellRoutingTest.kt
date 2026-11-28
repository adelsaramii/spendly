package com.spendly.android.ui.shell

import com.spendly.android.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Pure assertions on the [ShellTab] enum's identity surface.
 *
 * The enum IS the shell's state machine — route, label, and testTag all live
 * on it — so a `TestNavHostController` adds more infrastructure than it does
 * confidence here. These tests pin down the contract the bottom-bar and the
 * two Paparazzi suites depend on: four distinct tabs with unique routes and
 * test tags, each bound to the right string resource.
 */
class AppShellRoutingTest {

    @Test
    fun shellTab_exposesFourTabsInDesignOrder() {
        assertEquals(
            listOf(
                ShellTab.Dashboard,
                ShellTab.Expenses,
                ShellTab.Categories,
                ShellTab.Settings,
            ),
            ShellTab.entries,
        )
    }

    @Test
    fun shellTab_routesAreUnique() {
        val routes = ShellTab.entries.map { it.route }
        assertEquals(routes.size, routes.toSet().size)
    }

    @Test
    fun shellTab_routesMatchShellRoutes() {
        assertEquals(ShellRoutes.DASHBOARD, ShellTab.Dashboard.route)
        assertEquals(ShellRoutes.EXPENSES, ShellTab.Expenses.route)
        assertEquals(ShellRoutes.CATEGORIES, ShellTab.Categories.route)
        assertEquals(ShellRoutes.SETTINGS, ShellTab.Settings.route)
    }

    @Test
    fun shellTab_testTagsAreUnique() {
        val tags = ShellTab.entries.map { it.testTag }
        assertEquals(tags.size, tags.toSet().size)
    }

    @Test
    fun shellTab_labelsResolveToStringResources() {
        assertEquals(R.string.shell_tab_dashboard, ShellTab.Dashboard.labelRes)
        assertEquals(R.string.shell_tab_expenses, ShellTab.Expenses.labelRes)
        assertEquals(R.string.shell_tab_categories, ShellTab.Categories.labelRes)
        assertEquals(R.string.shell_tab_settings, ShellTab.Settings.labelRes)
    }

    @Test
    fun shellTab_iconsPairsAreDistinctPerTab() {
        for (tab in ShellTab.entries) {
            assertNotNull(tab.outlinedIcon)
            assertNotNull(tab.filledIcon)
            // Outlined and filled must differ so the selected-state swap is
            // visible — otherwise the bar reads as "all tabs selected" to a
            // user relying on glyph weight alone.
            assertNotEquals(
                "Outlined and filled icons for ${tab.name} should not be identical",
                tab.outlinedIcon,
                tab.filledIcon,
            )
        }
    }

    @Test
    fun shellTab_fromRoute_resolvesEachKnownRoute() {
        for (tab in ShellTab.entries) {
            assertEquals(tab, ShellTab.fromRoute(tab.route))
        }
    }

    @Test
    fun shellTab_fromRoute_defaultsToDashboardForUnknownRoute() {
        assertEquals(ShellTab.Dashboard, ShellTab.fromRoute(null))
        assertEquals(ShellTab.Dashboard, ShellTab.fromRoute("not/a/real/route"))
    }
}
