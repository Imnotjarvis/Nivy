package com.nivy.simulator

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.data.model.SimulationItemKind
import com.nivy.design.system.colors.Gray
import com.nivy.navigation.SimulatorScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.simulator.item.ItemSheetModal
import com.nivy.simulator.plan.PlanSheetModal
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.simulator.WhatIf
import com.nivy.wallet.ui.component.GroupTitle
import com.nivy.wallet.ui.theme.components.BackButtonType
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.ui.theme.components.NivyToolbar

@Composable
fun BoxWithConstraintsScope.SimulatorScreen(screen: SimulatorScreen) {
    val viewModel: SimulatorViewModel = screenScopedViewModel()
    LaunchedEffect(Unit) {
        viewModel.start(screen)
    }
    SimulatorUi(state = viewModel.uiState(), onEvent = viewModel::onEvent)
}

/**
 * The close button, the simulation shown in a pill that opens the others, the title and the range
 * to look ahead over; then the money pressure, a usual month, the simulation's items, the months
 * one by one, the savings, and each financing's numbers. Its dialogs open over it.
 */
@Composable
internal fun BoxWithConstraintsScope.SimulatorUi(
    state: SimulatorState,
    onEvent: (SimulatorEvent) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
) {
    val nav = navigation()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .verticalScroll(scrollState),
    ) {
        NivyToolbar(backButtonType = BackButtonType.CLOSE, onBack = { nav.back() }) {
            Spacer(Modifier.weight(1f))
            state.simulation?.let { simulation ->
                NivyOutlinedButton(
                    modifier = Modifier.testTag("simulator_simulation"),
                    text = simulation.name.value,
                    iconStart = R.drawable.ic_vue_edu_calculator,
                    solidBackground = true,
                ) { onEvent(SimulatorEvent.Choose) }
                Spacer(Modifier.width(24.dp))
            }
        }
        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = stringResource(R.string.simulator),
            style = MaterialTheme.typography.headlineMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
            ),
        )
        Spacer(Modifier.height(16.dp))
        RangeTrack(state.range) { onEvent(SimulatorEvent.SelectRange(it)) }
        SimulatorContent(state, onEvent)
        Spacer(Modifier.height(48.dp))
    }

    ItemSheetModal(
        sheet = state.sheet,
        currency = state.simulation?.currency?.code ?: state.currency,
        baseCurrency = state.currency,
        onEvent = onEvent,
    )
    SimulationDialogs(state, onEvent)
    PlanSheetModal(plan = state.plan, currency = state.simulation?.currency?.code ?: state.currency, onEvent = onEvent)
}

@Composable
private fun SimulatorContent(state: SimulatorState, onEvent: (SimulatorEvent) -> Unit) {
    val ahead = state.ahead
    val projection = state.projection
    val simulation = state.simulation
    val planned = state.items.any { it.whatIf != null }
    val currency = state.currency

    if (ahead != null && ahead.months == null) {
        Spacer(Modifier.height(24.dp))
        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = stringResource(R.string.simulator_needs_months, ahead.past.size),
            style = MaterialTheme.typography.bodyMedium.copy(color = Gray),
        )
    }
    if (projection != null) {
        Spacer(Modifier.height(24.dp))
        PressureHeadline(projection, planned, currency)
        Spacer(Modifier.height(16.dp))
        UsualMonthPanel(projection.most.month, state.items, currency)
    }

    GroupTitle(stringResource(R.string.simulator_what_if))
    if (simulation == null) {
        NoSimulation { onEvent(SimulatorEvent.New) }
    } else {
        ItemsPanel(
            items = state.items,
            currency = simulation.currency.code,
            // An item switched on that does nothing: its currency has no rate to the base currency.
            noRate = if (state.items.any { it.item.on && it.whatIf == null }) {
                stringResource(R.string.simulator_no_rate, simulation.currency.code, currency)
            } else {
                null
            },
            onSwitch = { plan, on -> onEvent(SimulatorEvent.SwitchItem(plan.item.id, on)) },
            onEdit = { onEvent(SimulatorEvent.EditItem(it.item.id)) },
            onAdd = { onEvent(SimulatorEvent.AddItem) },
        )
    }

    if (projection != null) {
        if (state.range != SimulatorRange.FiveYears) {
            GroupTitle(stringResource(R.string.simulator_month_by_month))
            val months = projection.months
            PressurePanel(
                months = months,
                selected = (state.selectedMonth ?: months.indices.maxBy { months[it].share }).coerceIn(months.indices),
                items = state.items,
                currency = currency,
                onSelect = { onEvent(SimulatorEvent.SelectMonth(it)) },
            )
        }
        GroupTitle(stringResource(R.string.simulator_your_savings))
        SavingsPanel(
            projection = projection,
            planned = planned,
            now = ahead?.now ?: 0.0,
            start = ahead?.start ?: 0.0,
            guide = paidOffGuide(state, projection),
            currency = currency,
        )
    }

    state.items.filter { it.item.on }.forEach { plan ->
        val kind = plan.item.kind as? SimulationItemKind.Financing ?: return@forEach
        GroupTitle(plan.item.title.value)
        FinancingTiles(
            kind = kind,
            financing = financing(kind, 1.0),
            currency = simulation?.currency?.code ?: currency,
            monthlyInBase = (plan.whatIf as? WhatIf.Financed)?.financing?.monthly,
            moneyIn = projection?.most?.month?.let { it.usual.moneyIn + it.received },
        )
    }

    if (simulation != null) {
        if (state.items.any { it.item.on }) AddAsPlanned { onEvent(SimulatorEvent.OpenPlan) }
        if (projection != null) {
            Spacer(Modifier.height(24.dp))
            Footnote()
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.padding(horizontal = 16.dp)) {
            NivyOutlinedButton(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.simulator_rename),
                iconStart = R.drawable.ic_edit,
                solidBackground = true,
            ) { onEvent(SimulatorEvent.Rename) }
            Spacer(Modifier.width(12.dp))
            NivyOutlinedButton(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.delete),
                iconStart = R.drawable.ic_delete,
                solidBackground = true,
            ) { onEvent(SimulatorEvent.Delete) }
        }
    }
}

// Going ahead: the items switched on become planned payments.
@Composable
private fun AddAsPlanned(onClick: () -> Unit) {
    Spacer(Modifier.height(24.dp))
    NivyOutlinedButton(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .testTag("simulator_add_planned"),
        text = stringResource(R.string.simulator_add_planned),
        iconStart = R.drawable.ic_planned_payments,
        solidBackground = true,
    ) { onClick() }
    Spacer(Modifier.height(8.dp))
    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = stringResource(R.string.simulator_add_planned_note),
        style = MaterialTheme.typography.labelSmall.copy(color = Gray),
    )
}

// Without a simulation: what one is for, and the button that makes one.
@Composable
private fun NoSimulation(onNew: () -> Unit) {
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraLarge)
            .padding(horizontal = 16.dp, vertical = 20.dp),
    ) {
        Text(
            modifier = Modifier.padding(horizontal = 8.dp),
            text = stringResource(R.string.simulator_none),
            style = MaterialTheme.typography.labelMedium.copy(color = Gray),
        )
        Spacer(Modifier.height(20.dp))
        NivyOutlinedButton(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("simulator_new"),
            text = stringResource(R.string.simulator_new),
            iconStart = R.drawable.ic_plus,
            solidBackground = true,
        ) { onNew() }
    }
}

// Where the savings chart marks a loan paid off: the first financing whose last payment falls
// within the range, the month after it.
@Composable
@ReadOnlyComposable
private fun paidOffGuide(state: SimulatorState, projection: Projection): Pair<Int, String>? {
    val months = projection.months.map { it.month }
    return state.items.filter { it.whatIf != null }.firstNotNullOfOrNull { plan ->
        val kind = plan.item.kind as? SimulationItemKind.Financing ?: return@firstNotNullOfOrNull null
        val last = kind.payments.value.toLong() + if (kind.finalPayment.value > 0) 1 else 0
        val index = months.indexOf(kind.start.plusMonths(last + 1))
        index.takeIf { it > 0 }?.let { it to stringResource(R.string.simulator_paid_off, plan.item.title.value) }
    }
}
