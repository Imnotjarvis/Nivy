package com.nivy.simulator

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.data.model.SimulationItemKind
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.motion.InPlace
import com.nivy.design.system.motion.rememberChangeInPlace
import com.nivy.design.system.motion.rememberLastWhole
import com.nivy.navigation.SimulatorScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.simulator.item.ItemSheetModal
import com.nivy.simulator.plan.PlanSheetModal
import com.nivy.ui.PageLoadEffect
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.simulator.WhatIf
import com.nivy.wallet.ui.component.GroupTitle
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.DeleteButton
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.ui.theme.components.PageEnd
import com.nivy.wallet.ui.theme.components.PageHeader

@Composable
fun BoxWithConstraintsScope.SimulatorScreen(screen: SimulatorScreen) {
    val viewModel: SimulatorViewModel = screenScopedViewModel()
    PageLoadEffect { opening ->
        if (opening) viewModel.start(screen) else viewModel.reload()
    }
    SimulatorUi(state = viewModel.uiState(), onEvent = viewModel::onEvent)
}

/**
 * The title, with the buttons that rename and delete the simulation shown; its name, in a bar that
 * opens the others, and the range to look ahead over; then the money pressure, a usual month, the
 * simulation's items, the months one by one, the savings, how much an expense can cost, and each
 * financing's numbers.
 * Another range picked, what's under its selector changes once that range's months are worked out.
 * Its dialogs open over it.
 */
@Composable
internal fun BoxWithConstraintsScope.SimulatorUi(
    state: SimulatorState,
    onEvent: (SimulatorEvent) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
) {
    val nav = navigation()
    // What the page shows under the range's selector is the last state that was whole: while another
    // range's projection is on its way, the one before stays, then turns into it where it is. The same
    // range's projection changes at once. A whole state's projection, if it has one, is its range's.
    // Without a projection the page follows the latest.
    val whole = rememberLastWhole(state) { state.projection == null || state.projection.range == state.range }
    val range = rememberChangeInPlace(target = whole, contentKey = { it.projection?.range })
    // How far the chips of the expenses to explore are scrolled: kept over their panel, which is built
    // anew for another range, and let go with it.
    val chips = key(whole.room == null) { rememberScrollState() }
    // The items are the same over any range: they're taken along as what's around them is built anew for
    // another, so TalkBack stays on a switch, and turn with it where it is, as they can come lower or higher.
    val items = remember {
        movableContentOf<SimulatorState, (SimulatorEvent) -> Unit> { shown, onItemEvent -> Items(shown, onItemEvent) }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scrollState)
            .systemBarsPadding(),
    ) {
        PageHeader(title = stringResource(R.string.simulator), onBack = { nav.back() }) {
            if (state.simulation != null) {
                CircleButtonFilled(
                    icon = R.drawable.ic_edit,
                    contentDescription = stringResource(R.string.simulator_rename),
                ) { onEvent(SimulatorEvent.Rename) }
                DeleteButton { onEvent(SimulatorEvent.Delete) }
            }
        }
        Spacer(Modifier.height(16.dp))
        state.simulation?.let { simulation ->
            NivyOutlinedButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("simulator_simulation"),
                text = simulation.name.value,
                iconStart = R.drawable.ic_calculator,
                minHeight = 48.dp,
            ) { onEvent(SimulatorEvent.Choose) }
            Spacer(Modifier.height(12.dp))
        }
        RangeTrack(state.range) { onEvent(SimulatorEvent.SelectRange(it)) }
        InPlace(range) {
            SimulatorContent(range.shown, chips, onEvent) { items(range.shown, onEvent) }
        }
        Spacer(Modifier.height(PageEnd))
    }

    ItemSheetModal(
        sheet = state.sheet,
        currency = state.simulation?.currency?.code ?: state.currency,
        baseCurrency = state.currency,
        onEvent = onEvent,
    )
    SimulationDialogs(state, onEvent)
    FloorPad(state, onEvent)
    PlanSheetModal(plan = state.plan, currency = state.simulation?.currency?.code ?: state.currency, onEvent = onEvent)
}

// What lies under the range's selector, as one block: the money pressure, a usual month, the
// simulation's items, the months one by one, the savings and how much an expense can cost, each
// financing's numbers and the button that goes ahead with them. [chips] is how far the chips of the
// expenses to explore are scrolled.
@Composable
private fun SimulatorContent(
    state: SimulatorState,
    chips: ScrollState,
    onEvent: (SimulatorEvent) -> Unit,
    items: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        val ahead = state.ahead
        val projection = state.projection
        val simulation = state.simulation
        val planned = state.items.any { it.whatIf != null }
        val currency = state.currency
        val simulationCurrency = simulation?.currency?.code ?: currency

        if (ahead != null && ahead.months == null) {
            // What keeps the months ahead from showing, in the text's color; then how many there are.
            Spacer(Modifier.height(24.dp))
            Text(
                modifier = Modifier.padding(horizontal = 24.dp),
                text = stringResource(R.string.simulator_needs_months),
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                modifier = Modifier.padding(horizontal = 24.dp),
                text = stringResource(R.string.simulator_months_you_have, ahead.past.size),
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
        items()

        if (projection != null) {
            if (projection.range != SimulatorRange.FiveYears) {
                GroupTitle(stringResource(R.string.simulator_month_by_month))
                val months = projection.months
                PressurePanel(
                    months = months,
                    selected = (state.selectedMonth ?: months.indices.maxBy { months[it].share })
                        .coerceIn(months.indices),
                    items = state.items,
                    currency = currency,
                    onSelect = { onEvent(SimulatorEvent.SelectMonth(it)) },
                )
            }
            GroupTitle(stringResource(R.string.simulator_your_savings))
            SavingsPanel(
                projection = projection,
                planned = planned,
                start = ahead?.start ?: 0.0,
                guide = paidOffGuide(state, projection),
                currency = currency,
            )
            ExploredRoom(state, onEvent, chips, Modifier.padding(top = 16.dp))
        }

        state.items.filter { it.item.on }.forEach { plan ->
            val kind = plan.item.kind as? SimulationItemKind.Financing ?: return@forEach
            GroupTitle(plan.item.title.value)
            FinancingTiles(
                financing = financing(kind, 1.0),
                currency = simulationCurrency,
                monthlyInBase = (plan.whatIf as? WhatIf.Financed)?.financing?.monthly,
                moneyIn = projection?.most?.month?.let { it.usual.moneyIn + it.received },
            )
        }

        if (simulation != null) {
            if (state.items.any { it.item.on }) AddAsPlanned { onEvent(SimulatorEvent.OpenPlan) }
            if (projection != null) {
                Spacer(Modifier.height(24.dp))
                Footnote(
                    incomeRepeats = state.ahead?.incomeRepeats == true,
                    datedAhead = state.ahead?.datedAhead == true,
                )
            }
        }
    }
}

// The simulation's items, with the button that adds one.
@Composable
private fun Items(state: SimulatorState, onEvent: (SimulatorEvent) -> Unit) {
    val simulationCurrency = state.simulation?.currency?.code ?: state.currency
    // Without a simulation the button makes one.
    val (add, addEvent) = if (state.simulation == null) {
        R.string.simulator_new to SimulatorEvent.New
    } else {
        R.string.simulator_add to SimulatorEvent.AddItem
    }
    ItemsPanel(
        items = state.items,
        currency = simulationCurrency,
        // An item switched on that does nothing: its currency has no rate to the base currency.
        noRate = if (state.items.any { it.item.on && it.whatIf == null }) {
            stringResource(R.string.simulator_no_rate, simulationCurrency, state.currency)
        } else {
            null
        },
        onSwitch = { plan, on -> onEvent(SimulatorEvent.SwitchItem(plan.item.id, on)) },
        onEdit = { onEvent(SimulatorEvent.EditItem(it.item.id)) },
        add = add,
        onAdd = { onEvent(addEvent) },
    )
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
