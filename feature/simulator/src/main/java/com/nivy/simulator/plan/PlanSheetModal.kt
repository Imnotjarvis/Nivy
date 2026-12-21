package com.nivy.simulator.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.base.model.IntervalType
import com.nivy.data.model.Account
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.design.system.colors.Gray
import com.nivy.simulator.SimulatorEvent
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.monthYear
import com.nivy.wallet.ui.theme.components.AccountsRow
import com.nivy.wallet.ui.theme.modal.ModalAdd
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.edit.AccountModal
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import com.nivy.wallet.utils.amountAndCode
import kotlinx.collections.immutable.ImmutableList
import java.time.Instant
import java.time.YearMonth
import java.util.UUID

/**
 * Adding a simulation as planned payments: the [accounts] to pay from or into, the [account]
 * picked, and the planned payments the items become in it, [rules]; none when [noRate], without a
 * rate from the simulation's currency to the account's.
 */
@Immutable
data class PlanSheet(
    val accounts: ImmutableList<Account>,
    val account: Account?,
    val rules: ImmutableList<PlannedPaymentRule>,
    val noRate: Boolean,
)

/**
 * The sheet that adds the simulation as planned payments: the account they're paid from or into,
 * which can be a new one, and each planned payment, its amount and when it falls.
 */
@Composable
internal fun BoxWithConstraintsScope.PlanSheetModal(
    plan: PlanSheet?,
    currency: String,
    onEvent: (SimulatorEvent) -> Unit,
) {
    val shown = dialogData(plan)
    var newAccount by remember { mutableStateOf<AccountModalData?>(null) }
    NivyModal(
        id = PlanId,
        visible = plan != null,
        dismiss = { onEvent(SimulatorEvent.Dismiss) },
        primaryAction = {
            ModalAdd(enabled = !shown?.rules.isNullOrEmpty()) { onEvent(SimulatorEvent.ConfirmPlan) }
        },
    ) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(stringResource(R.string.simulator_add_planned))
        Spacer(Modifier.height(8.dp))
        Note(stringResource(R.string.simulator_add_planned_note))
        Spacer(Modifier.height(24.dp))
        Note(stringResource(R.string.simulator_plan_account))
        Spacer(Modifier.height(8.dp))
        AccountsRow(
            accounts = shown?.accounts.orEmpty(),
            selectedAccount = shown?.account,
            onSelectedAccountChanged = { onEvent(SimulatorEvent.PlanAccount(it)) },
            onAddNewAccount = { newAccount = AccountModalData(account = null, baseCurrency = currency, balance = 0.0) },
        )
        val account = shown?.account
        if (shown?.noRate == true && account != null) {
            Spacer(Modifier.height(16.dp))
            Note(stringResource(R.string.simulator_plan_no_rate, currency, account.asset.code))
        }
        if (!shown?.rules.isNullOrEmpty() && account != null) {
            Spacer(Modifier.height(16.dp))
            Rules(shown.rules, account.asset.code)
        }
        Spacer(Modifier.height(24.dp))
    }

    AccountModal(
        modal = newAccount,
        onCreateAccount = { onEvent(SimulatorEvent.CreateAccount(it)) },
        onEditAccount = { _, _, _ -> },
        dismiss = { newAccount = null },
    )
}

// Each planned payment: its title, when it falls, and its amount in the account's currency.
@Composable
private fun Rules(rules: List<PlannedPaymentRule>, currency: String) {
    Column(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.large)
            .padding(vertical = 16.dp, horizontal = 8.dp),
    ) {
        rules.forEachIndexed { index, rule ->
            if (index > 0) Spacer(Modifier.height(12.dp))
            InfoRow(
                title = rule.title?.value.orEmpty(),
                note = schedule(rule),
                // A recurring one's months, from and to, take a second line.
                noteLines = 2,
                value = amountAndCode(rule.amount.value, currency),
            )
        }
    }
}

// When a planned payment falls: once in a month, or every so often from a month, to another.
@Composable
@ReadOnlyComposable
private fun schedule(rule: PlannedPaymentRule): String {
    val converter = LocalTimeConverter.current
    fun month(instant: Instant) = with(converter) { YearMonth.from(instant.toLocalDate()) }
    val start = monthYear(month(rule.startDate))
    val interval = rule.interval ?: return stringResource(R.string.simulator_plan_once, start)
    val every = when {
        interval.type == IntervalType.YEAR && interval.n.value == 1 ->
            stringResource(R.string.simulator_plan_every_year)
        interval.n.value == 1 -> stringResource(R.string.simulator_plan_every_month)
        else -> stringResource(R.string.simulator_note_every_months, interval.n.value)
    }
    val end = rule.endDate
    return if (end == null) {
        stringResource(R.string.simulator_plan_from, every, start)
    } else {
        stringResource(R.string.simulator_plan_from_to, every, start, monthYear(month(end)))
    }
}

@Composable
private fun Note(text: String) {
    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(color = Gray),
    )
}

private val PlanId: UUID = UUID.nameUUIDFromBytes("simulator_plan".toByteArray())
