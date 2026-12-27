package com.nivy.home

import com.nivy.wallet.ui.theme.components.PageHeaderTop
import com.nivy.wallet.ui.theme.components.PageHeaderHeight
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.motion.ChangingContent
import com.nivy.design.system.motion.InPlace
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.design.utils.clickableNoIndication
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.ui.component.IncomeExpensesTotals
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.ui.theme.wallet.backToThisMonth
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.amountsUnbroken
import com.nivy.wallet.utils.flowKind
import com.nivy.wallet.utils.format
import com.nivy.wallet.utils.horizontalSwipeListener
import com.nivy.wallet.utils.keptAmount
import com.nivy.wallet.utils.plusSign
import com.nivy.wallet.utils.rememberSwipeListenerState
import kotlin.math.absoluteValue

@Composable
internal fun HomeHeader(
    period: TimePeriod,
    onShowMonthModal: () -> Unit,
    onSelectNextMonth: () -> Unit,
    onSelectPreviousMonth: () -> Unit,
    onSelectPeriod: (TimePeriod) -> Unit,
) {
    Column {
        Spacer(Modifier.height(PageHeaderTop))

        HeaderRow(
            period = period,

            onShowMonthModal = onShowMonthModal,
            onSelectNextMonth = onSelectNextMonth,
            onSelectPreviousMonth = onSelectPreviousMonth,
            onSelectPeriod = onSelectPeriod,
        )

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun HeaderRow(
    period: TimePeriod,
    onShowMonthModal: () -> Unit,
    onSelectNextMonth: () -> Unit,
    onSelectPreviousMonth: () -> Unit,
    onSelectPeriod: (TimePeriod) -> Unit,
) {
    // The menu button at the start, which Home draws on its own (MoreMenu), and the month at the
    // end, each 24 dp from the screen's edge.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            // As tall as the menu button, which sits at the same top, as the tabs' headers have
            // theirs: the month centers on it.
            .height(PageHeaderHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The button's room and a gap after it: a month too wide for the row gives way before it
        // reaches the button.
        Spacer(Modifier.width(PageHeaderHeight + 12.dp))

        Spacer(Modifier.weight(1f))

        NivyOutlinedButton(
            modifier = Modifier.horizontalSwipeListener(
                sensitivity = 75,
                state = rememberSwipeListenerState(),
                onSwipeLeft = {
                    onSelectNextMonth()
                },
                onSwipeRight = {
                    onSelectPreviousMonth()
                },
            ),
            iconStart = R.drawable.ic_calendar,
            text = period.toDisplayShort(
                startDateOfMonth = LocalPeriodState.current.startDayOfMonth,
                timeConverter = LocalTimeConverter.current,
                timeProvider = LocalTimeProvider.current,
                timeFormatter = LocalTimeFormatter.current,
            ),
            minWidth = 130.dp,
            onClear = backToThisMonth(period, onSelectPeriod),
            clearLabel = stringResource(R.string.month_this_month),
        ) {
            onShowMonthModal()
        }
    }
}

/**
 * The active balance, with the eye that hides the app's amounts, over the totals of the [period], its [stats],
 * and what they come to, which change in place with the [month]. The balance is today's whichever month shows,
 * so it stays.
 */
@Composable
fun CashFlowInfo(
    month: ChangingContent<*>,
    period: TimePeriod,
    currency: String,
    balance: Double,
    stats: IncomeExpensePair,
    leftADay: LeftADay?,
    onBalanceClick: () -> Unit,
    onHideAmounts: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    balanceLoaded: Boolean = true,
    statsLoaded: Boolean = true,
) {
    // Until loaded, the balance and the month's amounts keep their place, empty; then they fade in.
    val balanceShown = animateFloatAsState(if (balanceLoaded) 1f else 0f, appearTween(), label = "balance")
    val statsShown = animateFloatAsState(if (statsLoaded) 1f else 0f, appearTween(), label = "stats")

    Column(
        modifier = modifier,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 24.dp, end = 12.dp)) {
                // Named as Accounts names the same figure.
                Text(
                    text = stringResource(R.string.active_balance),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Normal,
                    ),
                )

                Spacer(Modifier.height(4.dp))

                BalanceRow(
                    modifier = Modifier
                        .graphicsLayer { alpha = balanceShown.value }
                        .clickableNoIndication(rememberInteractionSource(), onBalanceClick)
                        .testTag("home_balance"),
                    currency = currency,
                    balance = balance,
                    kind = AmountKind.Balance,
                )
            }

            // Hides the app's amounts, those chosen in the settings, or shows them again: its eye says how
            // they are now, its name what a tap does.
            val hidden = AmountPrivacy.hidden
            CircleButtonFilled(
                modifier = Modifier.padding(end = 24.dp),
                icon = if (hidden) R.drawable.ic_hide else R.drawable.ic_show,
                contentDescription = stringResource(if (hidden) R.string.show_amounts else R.string.hide_amounts),
                onClick = { onHideAmounts(!hidden) },
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        val incomeKind = period.totalKind(stats.incomeKind)
        val expensesKind = period.totalKind(stats.expenseKind)
        val nav = navigation()
        InPlace(month) {
            IncomeExpensesTotals(
                currency = currency,
                income = stats.income.toDouble(),
                expenses = stats.expense.toDouble().absoluteValue,
                onIncomeClick = { nav.navigateTo(PieChartStatisticScreen(type = TransactionType.INCOME)) },
                onExpensesClick = { nav.navigateTo(PieChartStatisticScreen(type = TransactionType.EXPENSE)) },
                figuresModifier = Modifier.graphicsLayer { alpha = statsShown.value },
                incomeKind = incomeKind,
                expensesKind = expensesKind,
            )

            MonthLines(
                cashflow = stats.income.toDouble() - stats.expense.toDouble(),
                cashflowKind = flowKind(incomeKind, expensesKind),
                leftADay = leftADay,
                currency = currency,
                modifier = Modifier.graphicsLayer { alpha = statsShown.value },
            )
        }
    }
}

/**
 * What the month comes to, a line each under its totals: its [cashflow], unless it's 0, then what's
 * [leftADay], which comes from the same income and expenses. Where they hide their sign, by [cashflowKind],
 * neither a color nor a missing line tells it.
 */
@Composable
private fun MonthLines(
    cashflow: Double,
    cashflowKind: AmountKind,
    leftADay: LeftADay?,
    currency: String,
    modifier: Modifier = Modifier,
) {
    val hidesSign = AmountPrivacy.hidesSign(cashflowKind)
    val showsCashflow = cashflow != 0.0 || hidesSign
    if (!showsCashflow && leftADay == null) return
    val page = MaterialTheme.colorScheme.background
    Column(
        // Nearer to the tiles, which they follow from, than to the list, which leaves 24 dp over it.
        modifier = modifier.padding(start = 24.dp, top = 20.dp, end = 24.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showsCashflow) {
            MonthLine(
                text = stringResource(
                    R.string.cashflow,
                    plusSign(cashflow, cashflowKind),
                    cashflow.format(currency, cashflowKind),
                    currency,
                ).amountsUnbroken(currency),
                // A gain green, a loss red, as amounts are; readable on light pages.
                color = when {
                    hidesSign -> MaterialTheme.colorScheme.onSurface
                    cashflow < 0 -> expenseRed(page)
                    else -> incomeGreen(page)
                },
            )
        }
        if (leftADay != null) {
            MonthLine(
                text = leftADayText(leftADay, currency, cashflowKind),
                // Red once nothing is left, as in Budgets.
                color = if (leftADay.saysNothing(cashflowKind)) {
                    expenseRed(page)
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}

@Composable
private fun MonthLine(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.numberBodyLarge.copy(color = color, fontWeight = FontWeight.Bold),
    )
}

/** Whether its line says "nothing": below zero, unless that would tell a hidden amount, by its [kind]. */
private fun LeftADay.saysNothing(kind: AmountKind): Boolean = amount < 0 && !AmountPrivacy.hidesSign(kind)

/** What's left to spend a day, or, on the month's last day, today; hidden by its [kind]. */
@Composable
@ReadOnlyComposable
private fun leftADayText(left: LeftADay, currency: String, kind: AmountKind): String =
    if (left.saysNothing(kind)) {
        stringResource(if (left.lastDay) R.string.home_left_today_nothing else R.string.home_left_a_day_nothing)
    } else {
        stringResource(
            if (left.lastDay) R.string.home_left_today else R.string.home_left_a_day,
            keptAmount(left.amount, currency, kind),
        )
    }
