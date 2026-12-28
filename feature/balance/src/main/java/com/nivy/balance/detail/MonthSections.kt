package com.nivy.balance.detail

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.minimalTone
import com.nivy.navigation.Screen
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.spending.Runway
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.GroupTitle
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.InfoRows
import com.nivy.wallet.ui.component.SplitBar
import com.nivy.wallet.ui.component.accountColor
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.ui.component.periodName
import com.nivy.wallet.ui.component.tenthsOfWhole
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format
import com.nivy.wallet.utils.formatDecimals
import java.time.LocalDate
import kotlin.math.floor

/**
 * The [period] in detail, under the Balance page's balances: its days, then the habits its
 * purchases show, then the money as it is now. A section shows when it has something to tell. An
 * underlined amount opens, [onOpen], the transactions it counts; what was spent in the point [picked],
 * or marked without, is said under Spent each day's chart, where a tap picks another, [onPick].
 */
@Composable
internal fun ColumnScope.MonthSections(
    detail: MonthDetail,
    currency: String,
    period: TimePeriod,
    picked: LocalDate?,
    onPick: (LocalDate) -> Unit,
    onOpen: (Screen) -> Unit,
) {
    val month = period.month
    val named = periodName(period)
    val timeConverter = LocalTimeConverter.current
    val currentOnOpen by rememberUpdatedState(onOpen)
    val links = remember(detail, named, timeConverter) {
        MonthLinks(detail, named, timeConverter) { currentOnOpen(it) }
    }
    if (detail.days.isNotEmpty()) {
        GroupTitle(
            when {
                month == null -> period.toDisplayShort(
                    startDateOfMonth = LocalPeriodState.current.startDayOfMonth,
                    timeConverter = timeConverter,
                    timeProvider = LocalTimeProvider.current,
                    timeFormatter = LocalTimeFormatter.current,
                )
                detail.today != null -> stringResource(R.string.month_this_month)
                else -> month.displayName()
            }
        )
        detail.freeToSpend?.let {
            FreeToSpendPanel(it, currency, detail.outlook, detail.days.lastOrNull())
            Spacer(Modifier.height(16.dp))
        }
        if (detail.needsSalary) {
            SetSalaryPanel()
            Spacer(Modifier.height(16.dp))
        }
        DayByDayPanel(detail, currency)
        if (detail.comingUp.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            val thisMonth = month != null && detail.today != null
            ComingUpPanel(detail, currency, lastDay = detail.days.last().takeUnless { thisMonth })
        }
        if (detail.actualPoints > 0) {
            Spacer(Modifier.height(16.dp))
            SpentEachDayPanel(detail, currency, links, picked, onPick)
        }
        detail.pace?.let {
            Spacer(Modifier.height(16.dp))
            PacePanel(it, currency, month, detail.outlook, detail.days)
        }
    }

    detail.habits?.let { habits ->
        GroupTitle(stringResource(R.string.month_your_habits))
        detail.unusual?.let {
            UnusualPanel(it, currency, links)
            Spacer(Modifier.height(16.dp))
        }
        HabitTiles(
            habits = habits,
            currency = currency,
            leftOut = detail.leftOut,
            month = month != null,
            savedKind = period.totalKind(detail.savedKind),
            leftOutKind = detail.incomeLeftOutKind,
        )
        Spacer(Modifier.height(16.dp))
        WhenYouSpendPanel(habits)
        Spacer(Modifier.height(16.dp))
        PurchaseSizesPanel(habits, currency)
        Spacer(Modifier.height(16.dp))
        FixedFlexiblePanel(habits, currency, links)
        Spacer(Modifier.height(16.dp))
        CategoriesPanel(
            habits = habits,
            currency = currency,
            previous = detail.pace?.takeIf { pace -> (pace.previous.lastOrNull() ?: 0.0) > 0 },
            links = links,
        )
        if (detail.budgets.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            // Another period's bars drawn at their lengths, not gliding from this one's.
            key(period) { BudgetsPanel(detail.budgets, currency) }
        }
    }

    GroupTitle(stringResource(R.string.month_your_money))
    OwnAndOwePanel(detail.holdings, currency)
    detail.runway?.let {
        Spacer(Modifier.height(16.dp))
        RunwayPanel(it, currency)
    }
}

@Composable
internal fun SubLabel(text: String) {
    Text(
        modifier = Modifier.padding(horizontal = 8.dp),
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(color = Gray),
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
internal fun BigNumber(text: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Text(
        modifier = Modifier.padding(horizontal = 8.dp),
        text = text,
        style = MaterialTheme.typography.headlineSmall.copy(color = color, fontWeight = FontWeight.ExtraBold),
    )
}

@Composable
internal fun Subtext(text: String) {
    Text(
        modifier = Modifier.padding(horizontal = 8.dp),
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(color = Gray),
    )
}

// ---- Money

@Composable
private fun OwnAndOwePanel(holdings: Holdings, currency: String) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    ChartPanel(
        modifier = Modifier.testTag("month_own_and_owe"),
        title = stringResource(R.string.month_own_and_owe),
        legend = {},
    ) {
        if (holdings.assets.isNotEmpty()) {
            val owned = holdings.assets.sumOf { it.amount }
            val colors = holdings.assets.map { accountColor(it.account) }
            // Rounded together, so the accounts' shares come to 100.0%.
            val tenths = tenthsOfWhole(holdings.assets.map { it.amount / owned })
            // From one account's balance, which its transactions add up to, its share would tell the others'.
            val showsShares = !AmountPrivacy.hidesHint(AmountKind.Balance)
            if (showsShares) {
                SplitBar(holdings.assets.zip(colors) { holding, color -> holding.amount to color })
                Spacer(Modifier.height(16.dp))
            }
            InfoRows(holdings.assets.indices.toList()) { index ->
                val holding = holdings.assets[index]
                InfoRow(
                    dot = colors[index],
                    title = holding.account.name.value,
                    value = amountAndCode(holding.amount, currency, AmountKind.Balance),
                    trailing = percentTenths(tenths[index]).takeIf { showsShares },
                    wrapsTitle = true,
                )
            }
        }
        if (holdings.debts.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            SubLabel(stringResource(R.string.month_you_owe))
            InfoRows(holdings.debts) { holding ->
                InfoRow(
                    dot = expenseRed(panel),
                    title = holding.account.name.value,
                    value = "-${amountAndCode(-holding.amount, currency, AmountKind.Balance)}",
                    valueColor = expenseRed(panel),
                    wrapsTitle = true,
                )
            }
        }
        // What's owned less what's owed: the active balance, named as at the top of the screen.
        Spacer(Modifier.height(20.dp))
        Row(modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(text = stringResource(R.string.active_balance), style = totalStyle())
            Spacer(Modifier.weight(1f))
            Text(text = amountAndCode(holdings.balance, currency, AmountKind.Balance), style = totalStyle())
        }
    }
}

@Composable
@ReadOnlyComposable
private fun totalStyle() = MaterialTheme.typography.bodyMedium.copy(
    color = MaterialTheme.colorScheme.onSurface,
    fontWeight = FontWeight.ExtraBold,
)

/**
 * How long the balance lasts, in whole months or, from two years on, in years, at what goes out a month:
 * hidden while either of the two is and some amounts show, as it tells the one from the other.
 */
@Composable
internal fun RunwayPanel(runway: Runway, currency: String) {
    ChartPanel(title = stringResource(R.string.month_money_lasts), legend = {}) {
        val months = floor(runway.months).toInt()
        BigNumber(
            when {
                // Its groups are the balances and the spending, the two this comes from.
                AmountPrivacy.hidesHint(AmountKind.Invested) -> HiddenAmount
                months < 1 -> stringResource(R.string.month_less_than_a_month)
                months < YearsFrom -> pluralStringResource(R.plurals.month_months, months, months)
                else -> stringResource(R.string.month_years, (runway.months / MonthsInYear).formatDecimals(1))
            }
        )
        // The spending it lasts at, then where that comes from, a line each.
        Spacer(Modifier.height(4.dp))
        Subtext(stringResource(R.string.month_lasts_at, runway.monthly.format(currency, AmountKind.Spending), currency))
        Spacer(Modifier.height(4.dp))
        Subtext(pluralStringResource(R.plurals.month_lasts_average, runway.over, runway.over))
    }
}

// A part of a split bar that isn't an account, and its row's dot: its color, or in minimal colors a
// grey by its place.
internal fun partColor(rank: Int, color: Color): Color = if (ColorMode.minimal) minimalTone(rank) else color

private const val YearsFrom = 24
private const val MonthsInYear = 12.0
