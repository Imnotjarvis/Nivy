package com.nivy.balance

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nivy.balance.detail.MonthDetail
import com.nivy.balance.detail.MonthSections
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.motion.rememberFadeThrough
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.ui.theme.components.CloseButton
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModal
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import com.nivy.wallet.ui.theme.wallet.PeriodSelector
import com.nivy.wallet.ui.theme.wallet.backToThisMonth
import com.nivy.wallet.utils.format
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun BoxWithConstraintsScope.BalanceScreen() {
    val viewModel: BalanceViewModel = viewModel()
    val uiState = viewModel.uiState()

    UI(
        state = uiState,
        onEvent = viewModel::onEvent
    )
}

@Composable
internal fun BoxWithConstraintsScope.UI(
    state: BalanceState,
    onEvent: (BalanceEvent) -> Unit = {},
    scrollState: ScrollState = rememberScrollState(),
) {
    var choosePeriodModal: ChoosePeriodModalData? by remember { mutableStateOf(null) }

    // What the screen shows of a month is the last state whose month was whole: while another month's
    // content is on its way, the one before stays, then fades through to it, sliding the way time
    // goes. The same month loading again changes where it is. A whole state's period is its content's.
    var whole by remember { mutableStateOf(state) }
    if (state.contentPeriod != null) whole = state
    val month = rememberFadeThrough(
        target = whole,
        contentKey = { it.contentPeriod },
        slide = { from, to -> to.period.directionFrom(from.period) },
    )

    // The balances, then the month in detail under them: the screen scrolls.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scrollState)
    ) {
        Spacer(Modifier.height(16.dp))

        TopBar()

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

        CurrentBalance(
            currency = state.baseCurrencyCode,
            currentBalance = state.currentBalance,
        )

        MonthContent(
            state = month.shown,
            modifier = month.modifier,
        )

        Spacer(Modifier.height(32.dp))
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

// Close, alone at the start, 24 dp from the edge: the month's bar is under it.
@Composable
private fun TopBar() {
    val nav = navigation()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CloseButton { nav.back() }
    }
}

// The current balance leads, as Accounts' total does: its label over it, at the page's figure size
// and the page text's edge.
@Composable
private fun CurrentBalance(
    currency: String,
    currentBalance: Double,
) {
    Column(modifier = Modifier.padding(horizontal = 24.dp)) {
        FigureLabel(stringResource(R.string.current_balance))

        Spacer(Modifier.height(4.dp))

        BalanceRow(currency = currency, balance = currentBalance)
    }
}

// What belongs to the month: how the balance moved since it began, the balance after its planned
// payments, and the month in detail. How it moved comes and goes with the month and moves what's
// under it, so all of it is here: nothing else on the screen moves when the month changes.
@Composable
private fun MonthContent(
    state: BalanceState,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SinceStart(currency = state.baseCurrencyCode, detail = state.detail)

        Spacer(Modifier.height(24.dp))

        BalanceAfterPlannedPayments(
            currency = state.baseCurrencyCode,
            plannedPaymentsAmount = state.plannedPaymentsAmount,
            balanceAfterPlannedPayments = state.balanceAfterPlannedPayments,
            plannedBy = state.plannedBy,
        )

        state.detail?.let { detail ->
            MonthSections(detail = detail, currency = state.baseCurrencyCode, period = state.period)
        }
    }
}

// How the balance moved since the month began, while it's the current month: under the current
// balance, at the page text's edge.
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
                (if (change >= 0) "+" else "-") + abs(change).format(currency),
                currency,
                dayLabel(firstDay),
            ),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = if (change >= 0) incomeGreen(page) else expenseRed(page),
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

// The balance once the planned payments are made, a figure that follows from the current balance:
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
// Nov 30", a + when more comes in. An amount that would read as 0.00 is nothing planned.
@Composable
@ReadOnlyComposable
private fun plannedText(amount: Double, currency: String, day: LocalDate): String =
    if (abs(amount) < HalfACent) {
        stringResource(R.string.balance_nothing_planned_by, dayLabel(day))
    } else {
        stringResource(
            R.string.balance_planned_by,
            (if (amount > 0) "+" else "-") + abs(amount).format(currency),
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

// Less than this reads as 0.00.
private const val HalfACent = 0.005

@Preview
@Composable
private fun Preview(theme: Theme = Theme.LIGHT) {
    NivyPreview(theme) {
        UI(
            state = BalanceState(
                period = TimePeriod(month = Month.monthsList().first()),
                contentPeriod = TimePeriod(month = Month.monthsList().first()),
                baseCurrencyCode = "BGN",
                currentBalance = 9326.55,
                balanceAfterPlannedPayments = 8426.0,
                plannedPaymentsAmount = -900.55,
                plannedBy = LocalDate.of(2026, 1, 31),
            )
        )
    }
}
