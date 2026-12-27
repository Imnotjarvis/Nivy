package com.nivy.simulator

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.base.Toaster
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Simulation
import com.nivy.data.model.SimulationId
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.SimulationItemId
import com.nivy.data.model.SimulationItemKind
import com.nivy.data.model.pickable
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.SimulationRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.navigation.SimulatorScreen
import com.nivy.simulator.item.ItemDraft
import com.nivy.simulator.item.ItemSheet
import com.nivy.simulator.item.preview
import com.nivy.simulator.plan.PlanSheet
import com.nivy.simulator.usecase.AddAsPlannedPaymentsUseCase
import com.nivy.simulator.usecase.MonthsAhead
import com.nivy.simulator.usecase.SimulatorUseCase
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.R
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.pure.simulator.WhatIf
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject
import kotlin.random.Random

/**
 * The simulator's page: the [simulation] shown among the [simulations], its [items], and once
 * [ahead] is read, the [projection] over the [range]. It's [loaded] once all of that is there for the
 * first time, the projection worked out. [selectedMonth] is the month the month by
 * month panel details, of the projection's months; null for the one under the most pressure.
 * [floor] is the lowest the savings may go with the expense the panel "How much it can cost"
 * explores, nothing at first and kept while the page is; [room] is that panel's figures, worked out
 * at a floor. [sheet], [naming], [choosing], [plan] and [settingFloor], the floor's amount pad, are
 * the dialogs open.
 */
@Immutable
data class SimulatorState(
    val loaded: Boolean,
    val currency: String,
    val simulations: ImmutableList<Simulation>,
    val simulation: Simulation?,
    val items: ImmutableList<PlanItem>,
    val range: SimulatorRange,
    val ahead: MonthsAhead?,
    val projection: Projection?,
    val selectedMonth: Int?,
    val sheet: ItemSheet?,
    val naming: Naming?,
    val choosing: Boolean,
    val plan: PlanSheet?,
    val floor: Double,
    val settingFloor: Boolean,
    val room: ItemRoom?,
)

/** The name dialog: a new simulation's, or the [simulation] renamed. */
@Immutable
data class Naming(val simulation: Simulation?, val autoFocusKeyboard: Boolean = true)

sealed interface SimulatorEvent {
    data class SelectRange(val range: SimulatorRange) : SimulatorEvent
    data class SelectMonth(val index: Int) : SimulatorEvent
    data class SwitchItem(val item: SimulationItemId, val on: Boolean) : SimulatorEvent

    // The simulations: the list to choose from, a new one, renaming and deleting the one shown.
    data object Choose : SimulatorEvent
    data class Show(val simulation: SimulationId) : SimulatorEvent
    data object New : SimulatorEvent
    data object Rename : SimulatorEvent
    data class SaveName(val name: String) : SimulatorEvent
    data object Delete : SimulatorEvent

    // The add and edit sheet.
    data object AddItem : SimulatorEvent
    data class EditItem(val item: SimulationItemId) : SimulatorEvent
    data class ChangeDraft(val draft: ItemDraft) : SimulatorEvent
    data object SaveItem : SimulatorEvent
    data object DeleteItem : SimulatorEvent

    // Adding the simulation as planned payments, from or into an account, a new one too.
    data object OpenPlan : SimulatorEvent
    data class PlanAccount(val account: Account) : SimulatorEvent
    data class CreateAccount(val data: CreateAccountData) : SimulatorEvent
    data object ConfirmPlan : SimulatorEvent

    // How much an expense can cost: the one explored, the floor's pad, and what the floor is set to.
    data class Explore(val item: SimulationItemId) : SimulatorEvent
    data object OpenFloor : SimulatorEvent
    data class SetFloor(val amount: Double) : SimulatorEvent

    /** Closes whichever dialog is open. */
    data object Dismiss : SimulatorEvent
}

/**
 * The simulator: the simulation asked for, or the first, laid on the months ahead. A change to
 * its items is saved at once, and the months worked out again with it. Added as planned payments,
 * the months are read again, those payments now planned. How much an expense can cost is worked out
 * with the months, and again for another expense or floor, off the main thread.
 */
@Stable
@HiltViewModel
class SimulatorViewModel @Inject constructor(
    private val simulatorUseCase: SimulatorUseCase,
    private val addAsPlannedPayments: AddAsPlannedPaymentsUseCase,
    private val simulationRepository: SimulationRepository,
    private val deleteWithUndo: DeleteWithUndoUseCase,
    private val accountRepository: AccountRepository,
    private val accountCreator: AccountCreator,
    private val currencyRepository: CurrencyRepository,
    private val exchangeUseCase: ExchangeUseCase,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
    private val userWrites: UserWrites,
    private val toaster: Toaster,
    private val dispatchers: DispatchersProvider,
) : ComposeViewModel<SimulatorState, SimulatorEvent>() {
    private var loaded by mutableStateOf(false)
    private var currency by mutableStateOf("")
    private var simulations by mutableStateOf<ImmutableList<Simulation>>(persistentListOf())
    private var simulation by mutableStateOf<Simulation?>(null)
    private var items by mutableStateOf<ImmutableList<PlanItem>>(persistentListOf())
    private var range by mutableStateOf(SimulatorRange.OneYear)
    private var ahead by mutableStateOf<MonthsAhead?>(null)
    private var projection by mutableStateOf<Projection?>(null)

    // The month picked: by its date, as the months ahead read again may start from a later one by then.
    private var picked by mutableStateOf<YearMonth?>(null)
    private var sheet by mutableStateOf<ItemSheet?>(null)
    private var naming by mutableStateOf<Naming?>(null)
    private var choosing by mutableStateOf(false)
    private var plan by mutableStateOf<PlanSheet?>(null)
    private var floor by mutableDoubleStateOf(0.0)
    private var settingFloor by mutableStateOf(false)
    private var room by mutableStateOf<ItemRoom?>(null)

    // The expense the panel "How much it can cost" was asked to explore, while the page is.
    private var exploring: SimulationItemId? = null

    // The simulation deleted last, which Undo brings back.
    private var deleted: SimulationId? = null
    private var deleting: Job? = null

    // The projections drawn for the plan, by range: the one shown, and those an expense is judged over.
    private var drawn: Drawn? = null

    // What one of the shown simulation's currency is in the base currency; null without a rate.
    private var factor: Double? = 1.0
    private var startDayOfMonth = 1
    private var projectJob: Job? = null

    @Composable
    override fun uiState(): SimulatorState = SimulatorState(
        loaded = loaded,
        currency = currency,
        simulations = simulations,
        simulation = simulation,
        items = items,
        range = range,
        ahead = ahead,
        projection = projection,
        selectedMonth = projection?.months?.indexOfFirst { it.month == picked }?.takeIf { it >= 0 },
        sheet = sheet,
        naming = naming,
        choosing = choosing,
        plan = plan,
        floor = floor,
        settingFloor = settingFloor,
        room = room,
    )

    fun start(screen: SimulatorScreen) {
        viewModelScope.launch {
            val base = currencyRepository.getBaseCurrency()
            currency = base.code
            picked = null
            show(screen.simulationId?.let(::SimulationId))
            startDayOfMonth = appPreferences.startDayOfMonth()
            readAhead()
        }
    }

    /** Reads everything again, as after Undo: the simulation it brought back shows, or the same one. */
    fun reload() {
        viewModelScope.launch {
            val back = simulationRepository.findAll().find { it.id == deleted }
            // Undo can still bring it back after another change.
            if (back != null) deleted = null
            show(back?.id ?: simulation?.id)
            readAhead()
        }
    }

    override fun onEvent(event: SimulatorEvent) {
        when (event) {
            is SimulatorEvent.SelectRange -> if (event.range != range) {
                range = event.range
                picked = null
                project()
            }
            is SimulatorEvent.SelectMonth -> picked = projection?.months?.getOrNull(event.index)?.month
            is SimulatorEvent.SwitchItem -> switchItem(event.item, event.on)
            SimulatorEvent.Choose -> choosing = true
            is SimulatorEvent.Show -> {
                choosing = false
                viewModelScope.launch { show(event.simulation) }
            }
            SimulatorEvent.New -> {
                choosing = false
                naming = Naming(simulation = null)
            }
            SimulatorEvent.Rename -> naming = Naming(simulation)
            is SimulatorEvent.SaveName -> saveName(event.name)
            SimulatorEvent.Delete -> deleteSimulation()
            SimulatorEvent.AddItem -> openSheet(ItemDraft.new(firstMonth(), orderNum = nextItemOrder()))
            is SimulatorEvent.EditItem ->
                items.find { it.item.id == event.item }?.let { openSheet(ItemDraft.of(it.item)) }
            is SimulatorEvent.ChangeDraft -> sheet = sheet?.let { openSheetState(event.draft) }
            SimulatorEvent.SaveItem -> saveItem()
            SimulatorEvent.DeleteItem -> deleteItem()
            SimulatorEvent.OpenPlan -> viewModelScope.launch { openPlan(account = null) }
            is SimulatorEvent.PlanAccount -> viewModelScope.launch { openPlan(event.account) }
            is SimulatorEvent.CreateAccount -> createAccount(event.data)
            SimulatorEvent.ConfirmPlan -> confirmPlan()
            is SimulatorEvent.Explore -> {
                exploring = event.item
                project()
            }
            SimulatorEvent.OpenFloor -> settingFloor = true
            is SimulatorEvent.SetFloor -> {
                floor = event.amount
                project()
            }
            SimulatorEvent.Dismiss -> {
                sheet = null
                naming = null
                choosing = false
                plan = null
                settingFloor = false
            }
        }
    }

    // Shows the simulation with [id], or the first, and works the months out again with it.
    private suspend fun show(id: SimulationId?) {
        val all = simulationRepository.findAll()
        simulations = all.toImmutableList()
        val shown = all.find { it.id == id } ?: all.firstOrNull()
        // The month picked stays while the same one shows, as when Undo brings back an item.
        if (shown?.id != simulation?.id) picked = null
        simulation = shown
        factor = shown?.let { BaseCurrencyRates(exchangeUseCase, AssetCode.unsafe(currency)).factor(it.currency) }
        loadItems()
    }

    private suspend fun loadItems() {
        val shown = simulation
        val factor = factor
        items = shown?.let { simulationRepository.findItems(it.id) }.orEmpty()
            .map { item -> PlanItem(item, if (item.on && factor != null) whatIf(item.kind, factor) else null) }
            .toImmutableList()
        project()
    }

    // Reads what the months ahead are laid on, and works them out with the items.
    private suspend fun readAhead() {
        ahead = simulatorUseCase.monthsAhead(startDayOfMonth, AssetCode.unsafe(currency))
        project()
    }

    // The plan for [account], or the one picked before, or the first that can be picked.
    private suspend fun openPlan(account: Account?) {
        val accounts = accountRepository.findAll().pickable().toImmutableList()
        plan = planFor(accounts, account ?: plan?.account ?: accounts.firstOrNull())
    }

    // The planned payments the items switched on become in [account], in its currency.
    private suspend fun planFor(accounts: ImmutableList<Account>, account: Account?): PlanSheet {
        val shown = simulation
        val toAccount = if (account != null && shown != null) {
            BaseCurrencyRates(exchangeUseCase, account.asset).factor(shown.currency)
        } else {
            null
        }
        val rules = if (account != null && toAccount != null) {
            addAsPlannedPayments.plan(items.map { it.item }, account.id, toAccount, startDayOfMonth)
        } else {
            emptyList()
        }
        return PlanSheet(accounts, account, rules.toImmutableList(), noRate = account != null && toAccount == null)
    }

    private fun createAccount(data: CreateAccountData) {
        viewModelScope.launch {
            accountCreator.createAccount(data) {
                // The new one comes last, and is picked.
                val accounts = accountRepository.findAll().pickable().toImmutableList()
                plan = planFor(accounts, accounts.lastOrNull())
            }
        }
    }

    private fun confirmPlan() {
        val rules = plan?.rules.orEmpty()
        if (rules.isEmpty()) return
        plan = null
        viewModelScope.launch {
            val added = userWrites.save(R.string.msg_change_not_saved) {
                addAsPlannedPayments.add(rules, items.map { it.item })
            }
            if (added) {
                toaster.show(R.string.simulator_plan_added)
                loadItems()
                readAhead()
            }
        }
    }

    // Works out the projection over the range and how much the expense explored can cost with it, at
    // the floor: a newer change replaces work still under way. A projection drawn before for the same
    // plan, months and day is taken again, so another floor or expense only works out the figures.
    private fun project() {
        val ahead = ahead ?: return
        val items = items
        val plan = items.mapNotNull { it.whatIf }
        val range = range
        val chosen = exploring
        val floor = floor
        // The same draws all day, so the savings' range holds still while the day's data does.
        val seed = timeProvider.localDateNow().toEpochDay()
        val known = drawn?.takeIf { it.ahead == ahead && it.plan == plan && it.seed == seed }?.projections
        projectJob?.cancel()
        projectJob = viewModelScope.launch {
            val projections = known.orEmpty().toMutableMap()
            val (projected, explored) = withContext(dispatchers.default) {
                val projectionOf = { over: SimulatorRange ->
                    projections.getOrPut(over) { project(ahead, plan, over, Random(seed)) }
                }
                val shown = projectionOf(range)
                shown to shown?.let { itemRoom(items, ahead, range, chosen, floor, projectionOf) }
            }
            drawn = Drawn(ahead, plan, seed, projections)
            projection = projected
            room = explored
            loaded = true
        }
    }

    private fun switchItem(id: SimulationItemId, on: Boolean) {
        val item = items.find { it.item.id == id }?.item ?: return
        write { simulationRepository.saveItem(item.copy(on = on)) }
    }

    private fun openSheet(draft: ItemDraft) {
        sheet = openSheetState(draft)
    }

    private fun openSheetState(draft: ItemDraft): ItemSheet =
        ItemSheet(
            draft = draft,
            preview = preview(draft, items, ahead, factor),
            first = firstMonth(),
            saved = items.find { it.item.id == draft.id }?.let { ItemDraft.of(it.item) },
        )

    private fun saveItem() {
        val shown = simulation ?: return
        val draft = sheet?.draft ?: return
        val name = draft.name() ?: return
        val kind: SimulationItemKind = draft.kind() ?: return
        val item = SimulationItem(
            id = draft.id ?: SimulationItemId(UUID.randomUUID()),
            simulation = shown.id,
            title = name,
            on = draft.on,
            kind = kind,
            orderNum = draft.orderNum,
        )
        sheet = null
        viewModelScope.launch {
            if (userWrites.save(R.string.msg_change_not_saved) { simulationRepository.saveItem(item) }) loadItems()
        }
    }

    private fun deleteItem() {
        val id = sheet?.draft?.id ?: return
        val item = items.find { it.item.id == id }?.item ?: return
        sheet = null
        write { deleteWithUndo.simulationItem(item) }
    }

    private fun saveName(typed: String) {
        val name = NotBlankTrimmedString.from(typed).getOrNull() ?: return
        val renamed = naming?.simulation
        naming = null
        viewModelScope.launch {
            val saved = renamed?.copy(name = name) ?: Simulation(
                id = SimulationId(UUID.randomUUID()),
                name = name,
                currency = AssetCode.unsafe(currency),
                orderNum = (simulations.maxOfOrNull { it.orderNum } ?: -1.0) + 1,
            )
            if (userWrites.save(R.string.msg_change_not_saved) { simulationRepository.save(saved) }) show(saved.id)
        }
    }

    private fun deleteSimulation() {
        val shown = simulation ?: return
        // The next simulation shows in its place: a second tap would delete that one too.
        if (deleting?.isActive == true) return
        deleting = viewModelScope.launch {
            if (userWrites.run(R.string.msg_change_not_saved) { deleteWithUndo.simulation(shown) }) {
                deleted = shown.id
                show(null)
                delay(SecondTapMillis)
            }
        }
    }

    // An item switched on or off, or deleted: then the items are read back, and the months worked out.
    private fun write(change: suspend () -> Unit) {
        viewModelScope.launch {
            if (userWrites.run(R.string.msg_change_not_saved, change)) loadItems()
        }
    }

    // The first month an item can fall in: the one after the current month.
    private fun firstMonth() = ahead?.first ?: YearMonth.from(timeProvider.localDateNow()).plusMonths(1)

    private fun nextItemOrder(): Double = (items.maxOfOrNull { it.item.orderNum } ?: -1.0) + 1

    private companion object {
        // Two taps closer than this are one, meant once.
        const val SecondTapMillis = 500L
    }
}

// The projections drawn for [plan] on the months [ahead] with the day's [seed], by range.
private class Drawn(
    val ahead: MonthsAhead,
    val plan: List<WhatIf>,
    val seed: Long,
    val projections: Map<SimulatorRange, Projection?>,
)
