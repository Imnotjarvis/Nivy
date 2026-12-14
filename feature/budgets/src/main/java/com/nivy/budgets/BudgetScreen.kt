package com.nivy.budgets

import java.util.UUID
import com.nivy.budgets.buckets.BucketsSections
import com.nivy.budgets.buckets.BucketsSheet
import com.nivy.budgets.buckets.SetUpBucketsPanel
import com.nivy.budgets.buckets.carryLines
import com.nivy.budgets.buckets.splitShown
import com.nivy.budgets.range.RangeSections
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModal
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import com.nivy.wallet.ui.theme.modal.DeleteModal
import com.nivy.wallet.LocalPeriodState
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.navigation.BudgetPage
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.colors.deleteRed
import com.nivy.design.system.motion.rememberFadeThrough
import com.nivy.data.model.Budget
import com.nivy.base.model.TransactionType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.data.model.pickable
import kotlinx.collections.immutable.persistentListOf
import com.nivy.budgets.model.DisplayBudget
import com.nivy.wallet.ui.theme.wallet.PeriodSelector
import com.nivy.wallet.ui.theme.wallet.backToThisMonth
import com.nivy.wallet.ui.theme.components.TabHeader
import com.nivy.wallet.ui.theme.components.BudgetBattery
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.EmptyState
import com.nivy.design.utils.clickableNoIndication
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.design.system.colors.Gray
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.components.ReorderButton
import com.nivy.wallet.ui.theme.components.ReorderModalSingleType
import com.nivy.wallet.ui.theme.wallet.AmountCurrencyB1
import androidx.compose.material3.MaterialTheme

/**
 * The main screen's Budget tab. Each time it shows, it loads again, on the month it showed: the +
 * in its header adds a budget.
 */
@Composable
fun BoxWithConstraintsScope.BudgetTab(modifier: Modifier = Modifier) {
    val viewModel: BudgetViewModel = screenScopedViewModel()
    val uiState = viewModel.uiState()
    LaunchedEffect(Unit) {
        viewModel.onEvent(BudgetScreenEvent.OnOpen)
    }

    UI(
        state = uiState,
        modifier = modifier,
        onEvent = viewModel::onEvent
    )
}

@Composable
internal fun BoxWithConstraintsScope.UI(
    state: BudgetScreenState,
    modifier: Modifier = Modifier,
    onEvent: (BudgetScreenEvent) -> Unit = {}
) {
    var deletingBudget by remember { mutableStateOf<Budget?>(null) }
    var choosePeriodModal by remember { mutableStateOf<ChoosePeriodModalData?>(null) }
    // The buckets' sheet, a new one each time it opens.
    var bucketsSheet by remember { mutableStateOf<UUID?>(null) }

    // What the tab shows of a month is the last state whose month was whole: while another month's
    // content is on its way, the one before stays, then fades through to it, sliding the way time
    // goes. The same month loading again changes where it is. A whole state's period is its content's.
    // Until the first load ends no state is whole, and the tab shows the latest: it fills in as it loads.
    var whole by remember { mutableStateOf(state) }
    if (state.contentPeriod != null || whole.contentPeriod == null) whole = state
    val month = rememberFadeThrough(
        target = whole,
        contentKey = { it.contentPeriod },
        slide = { from, to ->
            if (from.period != null && to.period != null) to.period.directionFrom(from.period) else 0
        },
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        TabHeader(
            title = stringResource(R.string.budgets),
            subtitle = state.timeRange?.toDisplay(LocalTimeFormatter.current),
        ) {
            // The tab's own add, a new budget; the bar's + adds transactions.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircleButtonFilled(
                    modifier = Modifier.testTag("add_budget"),
                    icon = R.drawable.ic_plus,
                    contentDescription = stringResource(R.string.add_budget),
                    onClick = { onEvent(BudgetScreenEvent.OnNewBudget) },
                )
                ReorderButton {
                    onEvent(BudgetScreenEvent.OnReorderModalVisible(true))
                }
            }
        }

        if (state.period != null) {
            Spacer(Modifier.height(16.dp))

            PeriodSelector(
                period = state.period,
                onPreviousMonth = { onEvent(BudgetScreenEvent.OnPreviousMonth) },
                onNextMonth = { onEvent(BudgetScreenEvent.OnNextMonth) },
                onShowChoosePeriodModal = { choosePeriodModal = ChoosePeriodModalData(period = state.period) },
                onThisMonth = backToThisMonth(state.period) { onEvent(BudgetScreenEvent.OnThisMonth) },
            )
        }

        Spacer(Modifier.height(24.dp))

        // A new block for each month shown: a month the fade through brings comes with its bars at
        // their lengths, and the same month loading again keeps its bars, which glide.
        key(month.shown.contentPeriod) {
            MonthContent(
                state = month.shown,
                modifier = month.modifier,
                onEvent = onEvent,
                onBuckets = { bucketsSheet = UUID.randomUUID() },
                onDelete = { deletingBudget = it },
            )
        }

        // With a salary set, the buckets fill the tab: no budgets is no more than an empty list. One
        // taken from each month's income is set before any comes in.
        val salary = state.split?.salary ?: state.range?.parts?.maxOfOrNull { it.salary } ?: 0.0
        if (state.budgets.isEmpty() && salary <= 0 && !state.salaryFromIncome) {
            Spacer(Modifier.weight(1f))

            EmptyState(
                icon = R.drawable.ic_budget_xl,
                title = stringResource(R.string.no_budgets),
                text = stringResource(R.string.no_budgets_text)
            )

            Spacer(Modifier.weight(1f))
        }

        Spacer(Modifier.height(150.dp)) // scroll hack
    }

    ReorderModalSingleType(
        visible = state.reorderModalVisible,
        initialItems = state.budgets,
        dismiss = {
            onEvent(BudgetScreenEvent.OnReorderModalVisible(false))
        },
        onReordered = { onEvent(BudgetScreenEvent.OnReorder(it)) }
    ) { _, item ->
        Text(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 24.dp)
                .padding(vertical = 8.dp),
            text = item.budget.name.value,
            style = MaterialTheme.typography.titleLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        )
    }

    DeleteModal(
        visible = deletingBudget != null,
        title = stringResource(R.string.confirm_deletion),
        description = stringResource(
            R.string.confirm_budget_deletion_warning,
            deletingBudget?.name?.value.orEmpty()
        ),
        dismiss = { deletingBudget = null }
    ) {
        deletingBudget?.let { onEvent(BudgetScreenEvent.OnDeleteBudget(it)) }
        deletingBudget = null
    }

    BudgetModal(
        modal = state.budgetModalData,
        onCreate = { name, amount, categories, accounts ->
            onEvent(BudgetScreenEvent.OnCreateBudget(name, amount, categories, accounts))
        },
        onEdit = { onEvent(BudgetScreenEvent.OnEditBudget(it)) },
        onDelete = { onEvent(BudgetScreenEvent.OnDeleteBudget(it)) },
        dismiss = {
            onEvent(BudgetScreenEvent.OnBudgetModalData(null))
        }
    )

    ChoosePeriodModal(
        modal = choosePeriodModal,
        dismiss = { choosePeriodModal = null },
    ) {
        onEvent(BudgetScreenEvent.OnSetPeriod(it))
    }

    BucketsSheet(
        id = bucketsSheet,
        split = month.shown.split,
        setAsideShare = month.shown.setAsideShare,
        salary = month.shown.fixedSalary,
        fromIncome = month.shown.salaryFromIncome,
        carrySince = month.shown.carrySince,
        firstMonth = month.shown.firstMonth,
        currency = state.baseCurrency,
        dismiss = { bucketsSheet = null },
        onSave = onEvent,
    )
}

// What belongs to the month: its buckets, or the way to set them up, then the budgets, with what was
// spent in it. A budget's tap opens its page on this month. Another period has its range's sections,
// without the budgets' cards.
@Composable
private fun MonthContent(
    state: BudgetScreenState,
    onEvent: (BudgetScreenEvent) -> Unit,
    onBuckets: () -> Unit,
    onDelete: (Budget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val nav = navigation()
    val month = state.period?.toDisplayLong(
        startDateOfMonth = LocalPeriodState.current.startDayOfMonth,
        timeProvider = LocalTimeProvider.current,
        timeConverter = LocalTimeConverter.current,
        timeFormatter = LocalTimeFormatter.current,
    ).orEmpty()

    Column(modifier = modifier.fillMaxWidth()) {
        val split = state.split
        val range = state.range
        val timeRange = state.timeRange?.toCloseTimeRange()
        when {
            range != null -> RangeSections(
                range = range,
                currency = state.baseCurrency,
                salaryFromIncome = state.salaryFromIncome,
                onSetUp = onBuckets,
                onBudget = { budget -> timeRange?.let { nav.navigateTo(budgetPage(budget, month, it)) } },
            )
            split == null -> Unit
            split.salary > 0 || split.fromIncome -> BucketsSections(
                split = split,
                currency = state.baseCurrency,
                budgets = state.budgets.isNotEmpty(),
                carry = carryLines(split, state.carrySince, state.carried),
                splitShown = splitShown(split, state.earlierSalary, state.setAsideShare),
                onChange = onBuckets,
            )
            else -> SetUpBucketsPanel(onSetUp = onBuckets)
        }

        // A month's budgets only: over a range they're in its sections.
        val budgets = if (state.period != null && state.period.month == null) persistentListOf() else state.budgets
        for (item in budgets) {
            // Each budget its own, so that its bar keeps its length when a budget above it goes or the
            // order changes, and doesn't glide from another's.
            key(item.budget.id) {
                Spacer(Modifier.height(24.dp))

                BudgetItem(
                    displayBudget = item,
                    baseCurrency = state.baseCurrency,
                    onEdit = {
                        onEvent(
                            BudgetScreenEvent.OnBudgetModalData(
                                BudgetModalData(
                                    budget = item.budget,
                                    baseCurrency = state.baseCurrency,
                                    categories = state.categories,
                                    accounts = state.accounts.pickable(item.budget.accounts),
                                    autoFocusKeyboard = false
                                )
                            )
                        )
                    },
                    onDelete = { onDelete(item.budget) },
                ) {
                    timeRange?.let { nav.navigateTo(budgetPage(item.budget, month, it)) }
                }
            }
        }
    }
}

@Composable
private fun BudgetItem(
    displayBudget: DisplayBudget,
    baseCurrency: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickableNoIndication(rememberInteractionSource()) {
                onClick()
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 24.dp)
        ) {
            Text(
                text = displayBudget.budget.name.value,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold
                )
            )

            Spacer(Modifier.height(4.dp))

            Text(
                text = determineBudgetType(displayBudget.budget.categories.size),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = Gray,
                    fontWeight = FontWeight.Bold
                )
            )
        }

        AmountCurrencyB1(
            amount = displayBudget.budget.amount.value,
            currency = baseCurrency,
            amountFontWeight = FontWeight.ExtraBold
        )

        Spacer(Modifier.width(24.dp))
    }

    Spacer(Modifier.height(12.dp))

    BudgetBattery(
        modifier = Modifier.padding(horizontal = 16.dp),
        currency = baseCurrency,
        expenses = displayBudget.spentAmount,
        budget = displayBudget.budget.amount.value,
        backgroundNotFilled = MaterialTheme.colorScheme.surfaceVariant,
        onClick = onClick,
        trailing = { tint -> BudgetMenu(tint = tint, onEdit = onEdit, onDelete = onDelete) },
    )
}

/** The budget's ⋮: Edit and Delete, in [tint], which reads on the bar under it. */
@Composable
private fun BudgetMenu(
    tint: Color,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        NivyIcon(
            modifier = Modifier
                .clip(PillShape)
                .clickable { expanded = true }
                .padding(4.dp)
                .testTag("budget_menu"),
            icon = R.drawable.ic_more_vertical,
            tint = tint,
            contentDescription = stringResource(R.string.more_options),
        )

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = MaterialTheme.shapes.medium,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            BudgetMenuItem(
                icon = R.drawable.ic_edit,
                text = stringResource(R.string.edit),
                color = MaterialTheme.colorScheme.onSurface,
            ) {
                expanded = false
                onEdit()
            }
            BudgetMenuItem(
                icon = R.drawable.ic_delete,
                text = stringResource(R.string.delete),
                color = deleteRed(),
            ) {
                expanded = false
                onDelete()
            }
        }
    }
}

@Composable
private fun BudgetMenuItem(
    @DrawableRes icon: Int,
    text: String,
    color: Color,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge.copy(color = color, fontWeight = FontWeight.SemiBold)
            )
        },
        leadingIcon = { NivyIcon(icon = icon, tint = color) },
        onClick = onClick,
    )
}

/** The budget's page: the pie chart of its expenses in [month], which [range] covers, listed under it. */
private fun budgetPage(budget: Budget, month: String, range: ClosedTimeRange) = PieChartStatisticScreen(
    type = TransactionType.EXPENSE,
    budgetPage = BudgetPage(budget = budget, month = month, range = range),
)
