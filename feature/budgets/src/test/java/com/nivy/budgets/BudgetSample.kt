package com.nivy.budgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.budgets.model.DisplayBudget
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.BucketsSettings
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.split.Carried
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.split.Bills
import com.nivy.wallet.domain.pure.split.CategorySpend
import com.nivy.wallet.domain.pure.split.DueBill
import com.nivy.wallet.domain.pure.split.Investments
import com.nivy.wallet.domain.pure.split.MonthSplit
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.UUID

/**
 * [state] on November 15, 2026, the sample's day, with months starting on
 * [startDayOfMonth].
 */
@Composable
fun BudgetScreenUiTest(isDark: Boolean, state: BudgetScreenState = SampleBudgetState, startDayOfMonth: Int = 1) {
    NivyPreview(if (isDark) Theme.DARK else Theme.LIGHT, timeProvider = SampleToday) {
        LocalPeriodState.current.setStartDayOfMonth(startDayOfMonth)
        UI(state = state)
    }
}

/** November 15, 2026, noon, in UTC: the sample month's day. */
internal val SampleToday = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))

/**
 * November 2026 seen on the 15th: a salary of 2,000 split into bills, investments, 20% set aside
 * and the rest as spending money, some of it spent; budgets within their amounts and one over.
 */
internal val SampleSplit = MonthSplit(
    salary = 2000.0,
    bills = Bills(
        paid = 465.0,
        due = persistentListOf(
            DueBill(day = LocalDate.of(2026, 11, 20), title = "Gym", account = "Main Bank", amount = 35.0),
            DueBill(day = LocalDate.of(2026, 11, 22), title = "Electricity", account = "Main Bank", amount = 60.0),
        ),
    ),
    investments = Investments(moved = 300.0, planned = 0.0, accounts = persistentListOf("Broker")),
    setAside = 400.0,
    firstDay = LocalDate.of(2026, 11, 1),
    days = 30,
    current = true,
    spentByDay = persistentListOf(
        0.0, 12.5, 0.0, 31.2, 8.9, 0.0, 45.0, 6.4, 0.0, 22.3, 0.0, 38.6, 9.8, 0.0, 44.5,
    ),
    // Nothing bought ahead by card.
    chargedLaterByDay = List(15) { 0.0 }.toImmutableList(),
    whereItWent = persistentListOf(
        sampleSpend("Groceries", 118.40, Palette.Green2),
        sampleSpend("Eating out", 62.30, Palette.Orange),
        sampleSpend("Leisure", 24.0, Palette.Yellow),
        sampleSpend("Transport", 14.50, Palette.Blue),
    ),
)

/** What a sample category took, in its [color]. */
internal fun sampleSpend(name: String, amount: Double, color: Color) =
    CategorySpend(name, amount, ColorInt(color.toArgb()))

/** The sample month as the screenshots show it. */
internal val SampleBudgetState = BudgetScreenState(
    baseCurrency = "EUR",
    budgets = persistentListOf(
        sampleBudget("Groceries", amount = 300.0, spent = 118.4, categories = 1),
        sampleBudget("Eating out", amount = 50.0, spent = 62.3, categories = 1),
        sampleBudget("Leisure", amount = 150.0, spent = 24.0, categories = 2),
    ),
    categories = persistentListOf(),
    accounts = persistentListOf(),
    split = SampleSplit,
    buckets = BucketsSettings(salary = 2000.0, setAside = 400.0, share = 0.2),
    period = TimePeriod(month = Month.fromMonthValue(11), year = 2026),
    contentPeriod = TimePeriod(month = Month.fromMonthValue(11), year = 2026),
    // Long before the months the sheet offers: all of them are there to pick.
    firstMonth = YearMonth.of(2024, 1),
    reorderModalVisible = false,
    budgetModalData = null,
)

/** The sample month carrying over what June to October didn't spend, [amount], or went over, below zero. */
internal fun carryingOver(amount: Double): BudgetScreenState {
    val june = YearMonth.of(2026, 6)
    return SampleBudgetState.copy(
        buckets = SampleBudgetState.buckets.copy(carrySince = june),
        carried = Carried(amount, june),
    )
}

private fun sampleBudget(name: String, amount: Double, spent: Double, categories: Int) = DisplayBudget(
    budget = Budget(
        id = BudgetId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        amount = PositiveDouble.unsafe(amount),
        categories = List(categories) { CategoryId(UUID.randomUUID()) },
        accounts = emptyList(),
        orderNum = 0.0,
    ),
    spentAmount = spent,
)
