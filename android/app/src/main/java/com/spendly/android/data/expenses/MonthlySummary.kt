package com.spendly.android.data.expenses

/**
 * Data the Dashboard needs to render the running-total card + per-category
 * breakdown for the current calendar month.
 *
 * Amounts are carried as minor-unit [Long]s so this model never leaks the
 * precision pitfalls of `Double` into the UI tier. The ViewModel formats
 * them into display strings against [currencyCode].
 *
 * [fromCache] is `true` only when the summary was served from the on-device
 * snapshot while the network was unreachable; see
 * [MonthlySummaryResult.Offline].
 */
data class MonthlySummary(
    val monthLabel: String,
    val totalCents: Long,
    val currencyCode: String,
    val categories: List<CategorySpend>,
    val fromCache: Boolean = false,
)

/** One row in the per-category breakdown on scr_dashbrd1. */
data class CategorySpend(
    val categoryId: String,
    val categoryName: String,
    val amountCents: Long,
    val hueToken: CategoryHue,
)

/**
 * The six muted category hues from the Calm Wallet design system. Mapped to
 * [SpendlyTokens.ColorsLight] / `ColorsDark` entries at the composable layer.
 *
 * The enum is defined here (not in the UI tier) because categories model data
 * carry their assigned hue through the data layer — the API ships it on each
 * category record once the backend endpoint lands.
 */
enum class CategoryHue { Rose, Ochre, Moss, Clay, Slate, Olive }

/**
 * One expense row rendered inside a day group on scr_explist1.
 *
 * Amounts stay in minor units ([Long]) to preserve precision. The hue is
 * embedded on each expense so repositories can batch-render without a
 * secondary category lookup.
 */
data class Expense(
    val id: String,
    val dateIso: String,
    val amountCents: Long,
    val currencyCode: String,
    val categoryId: String,
    val categoryName: String,
    val hueToken: CategoryHue,
    val note: String?,
)

/**
 * A group of [Expense]s sharing a single calendar day. The [dayLabel] is
 * resolved by the repository against an injected [java.time.Clock] so unit
 * tests and Paparazzi can pin "Today" / "Yesterday" deterministically. The
 * UI tier localises [DayLabel.Today] / [DayLabel.Yesterday] via `stringResource`.
 */
data class ExpenseDayGroup(
    val dayLabel: DayLabel,
    val dateIso: String,
    val expenses: List<Expense>,
)

/**
 * The display label the Expense List puts on top of each day group. Kept as
 * a sealed type so the repository stays locale-agnostic — the composable
 * resolves [Today] / [Yesterday] through `R.string.expense_list_day_*` while
 * [Absolute] carries an already-formatted date for anything older than a day.
 */
sealed interface DayLabel {
    data object Today : DayLabel
    data object Yesterday : DayLabel
    data class Absolute(val formatted: String) : DayLabel
}
