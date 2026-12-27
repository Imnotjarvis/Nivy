package com.nivy.balance

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nivy.balance.detail.MonthDetail
import com.nivy.balance.detail.MonthSections
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.motion.InPlace
import com.nivy.design.system.motion.rememberChangeInPlace
import com.nivy.design.system.motion.rememberLastWhole
import com.nivy.navigation.BalanceScreen
import com.nivy.navigation.Screen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.ui.rememberPageScrollState
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.components.PageEnd
import com.nivy.wallet.ui.theme.components.PageHeader
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModal
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import com.nivy.wallet.ui.theme.wallet.PeriodSelector
import com.nivy.wallet.ui.theme.wallet.backToThisMonth
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.HalfCent
import com.nivy.wallet.utils.signedAmount
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun BoxWithConstraintsScope.BalanceScreen() {
    val viewModel: BalanceViewModel = viewModel()
    val uiState = viewModel.uiState()
    val nav = navigation()

    UI(
        state = uiState,
        onEvent = viewModel::onEvent,
        // Back from an amount's transactions, the page is where it was left.
        scrollState = rememberPageScrollState(key = "balance", covered = { nav.isOpen(BalanceScreen) }),
    )
}

@Composable
internal fun BoxWithConstraintsScope.UI(
    state: BalanceState,
    onEvent: (BalanceEvent) -> Unit = {},
    scrollState: ScrollState = rememberScrollState(),
) {
    val nav = navigation()
    var choosePeriodModal: ChoosePeriodModalData? by remember { mutableStateOf(null) }

    // What the screen shows of a month is the last state whose month was whole: while another month's
    // content is on its way, the one before stays, then turns into it where it is. The same month
    // loading again changes at once. A whole state's period is its content's.
    val whole = rememberLastWhole(state) { state.contentPeriod != null }
    val month = rememberChangeInPlace(target = whole, contentKey = { it.contentPeriod })

    // The balances, then the month in detail under them: the screen scrolls.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        PageHeader(title = stringResource(R.string.month_balance), onBack = { nav.back() })

        Spacer(Modifier.height(16.dp))

        PeriodSelector(
            period = state.period,
            onPreviousMonth = { onEvent(BalanceEvent.OnPreviousMonth) },
            onNextMonth = { onEvent(BalanceEvent.OnNextMonth) },
            onShowChoosePeriodModal = {
                choosePeriodModal = ChoosePeriodModalData(
                    period = state.period
                )
            },
            onThisMonth = backToThisMonth(state.period) { onEvent(BalanceEvent.OnSetPeriod(it)) },
            modifier = Modifier.testTag("balance_month"),
        )

        Spacer(Modifier.height(24.dp))

        ActiveBalance(
            currency = state.baseCurrencyCode,
            currentBalance = state.currentBalance,
        )

        InPlace(month) {
            MonthContent(
                state = month.shown,
                onPick = { onEvent(BalanceEvent.OnPick(it)) },
                onOpen = nav::navigateTo,
            )
        }

        Spacer(Modifier.height(PageEnd))
    }

    ChoosePeriodModal(
        modal = choosePeriodModal,
        dismiss = {
            choosePeriodModal = null
        }
    ) {
        onEvent(BalanceEvent.OnSetPeriod(it))
    }
}

// The active balance leads, as Accounts' total does: its label over it, at the page's figure size
// and the page text's edge.
@Composable
private fun ActiveBalance(
    currency: String,
    currentBalance: Double,
) {
    Column(modifier = Modifier.padding(horizontal = 24.dp)) {
        FigureLabel(stringResource(R.string.active_balance))

        Spacer(Modifier.height(4.dp))

        BalanceRow(currency = currency, balance = currentBalance, kind = AmountKind.Balance)
    }
}

// What belongs to the month: how the balance moved since it began, the balance after its planned
// payments, and the month in detail. How it moved comes and goes with the month and moves what's
// under it, so all of it is here: nothing else on the screen moves when the month changes.
@Composable
private fun ColumnScope.MonthContent(
    state: BalanceState,
    onPick: (LocalDate) -> Unit,
    onOpen: (Screen) -> Unit,
) {
    SinceStart(currency = state.baseCurrencyCode, detail = state.detail)

    Spacer(Modifier.height(24.dp))

    BalanceAfterPlannedPayments(
        currency = state.baseCurrencyCode,
        plannedPaymentsAmount = state.plannedPaymentsAmount,
        balanceAfterPlannedPayments = state.balanceAfterPlannedPayments,
        plannedBy = state.plannedBy,
    )

    state.detail?.let { detail ->
        MonthSections(
            detail = detail,
            currency = state.baseCurrencyCode,
            period = state.period,
            picked = state.picked,
            onPick = onPick,
            onOpen = onOpen,
        )
    }
}

// How the balance moved since the month began, while it's the current month: under the current
// balance, at the page text's edge. In the text's color where its sign hides.
@Composable
private fun SinceStart(
    currency: String,
    detail: MonthDetail?,
) {
    val change = detail?.sinceStart
    val firstDay = detail?.days?.firstOrNull()
    if (change != null && firstDay != null) {
        Spacer(Modifier.height(4.dp))
        val page = MaterialTheme.colorScheme.background
        Text(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .testTag("balance_since_start"),
            text = stringResource(
                R.string.month_since,
                signedAmount(change, currency, AmountKind.Mixed),
                currency,
                dayLabel(firstDay),
            ),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = when {
                    AmountPrivacy.hidesSign(AmountKind.Mixed) -> MaterialTheme.colorScheme.onSurface
                    change >= 0 -> incomeGreen(page)
                    else -> expenseRed(page)
                },
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

// The balance once the planned payments are made, a figure that follows from the active balance:
// its label over it, smaller, and under it, in grey, what's planned by the period's last day,
// [plannedBy], so that the sum reads.
@Composable
internal fun BalanceAfterPlannedPayments(
    currency: String,
    plannedPaymentsAmount: Double,
    balanceAfterPlannedPayments: Double,
    plannedBy: LocalDate?,
) {
    Column(modifier = Modifier.padding(horizontal = 24.dp)) {
        FigureLabel(stringResource(R.string.balance_after_payments))

        Spacer(Modifier.height(4.dp))

        BalanceRow(
            currency = currency,
            balance = balanceAfterPlannedPayments,
            balanceFontSize = 24.sp,
        )

        if (plannedBy != null) {
            Spacer(Modifier.height(4.dp))

            Text(
                text = plannedText(plannedPaymentsAmount, currency, plannedBy),
                style = MaterialTheme.typography.bodyMedium.copy(color = Gray),
            )
        }
    }
}

// What's planned by [day], what comes in less what goes out, with its sign: "-688.54 EUR planned by
// Nov 30", a + when more comes in. An amount that would read as 0.00 is nothing planned, said only where
// it wouldn't tell what comes in from what goes out, or the other way round.
@Composable
@ReadOnlyComposable
private fun plannedText(amount: Double, currency: String, day: LocalDate): String =
    if (abs(amount) < HalfCent && !AmountPrivacy.hidesHint(AmountKind.Flow)) {
        stringResource(R.string.balance_nothing_planned_by, dayLabel(day))
    } else {
        stringResource(
            R.string.balance_planned_by,
            signedAmount(amount, currency, AmountKind.Flow),
            currency,
            dayLabel(day),
        )
    }

// A small grey label over a figure, in regular weight, so the figure leads.
@Composable
private fun FigureLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(color = Gray, fontWeight = FontWeight.Normal),
    )
}
