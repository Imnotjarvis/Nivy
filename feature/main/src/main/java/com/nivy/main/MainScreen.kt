package com.nivy.main

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nivy.accounts.AccountsTab
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromValue
import com.nivy.domain.usecase.planned.AutoPaid
import com.nivy.home.HomeTab
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.LocalMainScreenState
import com.nivy.wallet.data.model.MainTab
import com.nivy.navigation.EditPlannedScreen
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.navigation
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.ui.theme.modal.edit.AccountModal
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.data.model.QuickAdd
import com.nivy.navigation.QuickAddsScreen
import com.nivy.ui.R
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.component.quickadd.currency
import com.nivy.wallet.ui.component.quickadd.name
import com.nivy.wallet.ui.theme.components.BottomBarMessage
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.utils.amountAndCode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.util.UUID

/**
 * The main screen: the tab the user's on, under the bottom bar. Budget and Trends come from their
 * own features, which this one doesn't depend on, so the app hands them in: [budgetTab],
 * [trendsTab], and what the bar's + does on Budget, as [rememberNewBudget] remembers it.
 */
@ExperimentalAnimationApi
@ExperimentalFoundationApi
@Composable
fun BoxWithConstraintsScope.MainScreen(
    bottomBarStyle: BottomBarStyle,
    budgetTab: @Composable BoxWithConstraintsScope.() -> Unit,
    trendsTab: @Composable BoxWithConstraintsScope.() -> Unit,
    rememberNewBudget: @Composable () -> () -> Unit,
) {
    val viewModel: MainViewModel = viewModel()

    LaunchedEffect(Unit) {
        viewModel.start()
    }
    // Each time the app opens or comes back to the main screen: what came due adds itself.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.addAutomaticPayments()
    }

    val mainScreenState = LocalMainScreenState.current
    // Back from another tab goes to Home; from Home it leaves the app.
    BackHandler(enabled = mainScreenState.tab != MainTab.HOME) {
        mainScreenState.selectTab(MainTab.HOME)
    }
    UI(
        tab = mainScreenState.tab,
        bottomBarStyle = bottomBarStyle,
        budgetTab = budgetTab,
        trendsTab = trendsTab,
        rememberNewBudget = rememberNewBudget,
        selectTab = viewModel::selectTab,
        onCreateAccount = viewModel::createAccount,
        quickAdds = viewModel.quickAdds,
        baseData = viewModel.baseData,
        onQuickAdd = viewModel::quickAdd,
        onEditQuickAdd = { viewModel.edit(it) },
    )

    QuickAddAmount(
        quickAdd = viewModel.amountAsked,
        baseData = viewModel.baseData,
        onAmount = viewModel::enterAmount,
        dismiss = viewModel::dismissAmount,
    )

    AddedMessage(
        style = bottomBarStyle,
        added = viewModel.added,
        autoAdded = viewModel.autoAdded,
        baseData = viewModel.baseData,
        onUndo = viewModel::undo,
        onUndoAutomatic = viewModel::undoAutomatic,
    )
}

/** The amount of [quickAdd], which has none of its own, entered on the keypad, under its name. */
@Composable
internal fun BoxWithConstraintsScope.QuickAddAmount(
    quickAdd: QuickAdd?,
    baseData: AppBaseData,
    onAmount: (Double) -> Unit,
    dismiss: () -> Unit,
) {
    // Always there, closed while nothing asks for an amount, so that it opens as dialogs do; it
    // reads as it did while it closes. Each time it opens, it starts empty.
    var shown by remember { mutableStateOf(quickAdd) }
    if (quickAdd != null) shown = quickAdd
    val id = remember(quickAdd) { UUID.randomUUID() }
    AmountModal(
        id = id,
        visible = quickAdd != null,
        currency = shown?.currency(baseData) ?: baseData.baseCurrency,
        initialAmount = null,
        header = {
            Spacer(Modifier.height(24.dp))
            Text(
                modifier = Modifier.padding(start = 32.dp),
                text = shown?.name(baseData).orEmpty(),
                style = MaterialTheme.typography.titleLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
        },
        dismiss = dismiss,
        onAmountChanged = onAmount,
    )
}

/**
 * What was just added, with Undo, above the bar while it can be taken back: what the last quick add
 * saved, or the automatic planned payments added as the app opened.
 */
@Composable
internal fun BoxWithConstraintsScope.AddedMessage(
    added: QuickAdded?,
    autoAdded: ImmutableList<AutoPaid>?,
    baseData: AppBaseData,
    onUndo: () -> Unit,
    onUndoAutomatic: () -> Unit,
    style: BottomBarStyle = BottomBarStyle.PILL,
) {
    val text = when {
        added != null -> stringResource(
            R.string.quick_add_added,
            added.quickAdd.name(baseData),
            amountAndCode(added.value.amount.value, added.value.asset.code),
        )
        autoAdded != null -> autoAdded.message(baseData)
        else -> null
    }
    // Always there, hidden while there's nothing to take back, so that it fades in; it reads as
    // it did while it fades out.
    var shown by remember { mutableStateOf(text) }
    if (text != null) shown = text
    BottomBarMessage(
        style = style,
        visible = text != null,
        text = shown.orEmpty(),
        action = stringResource(R.string.undo),
        onAction = if (added != null) onUndo else onUndoAutomatic,
    )
}

// One payment by its name and amount, as a quick add is; more by their count.
@Composable
@ReadOnlyComposable
private fun ImmutableList<AutoPaid>.message(baseData: AppBaseData): String {
    val paid = singleOrNull()?.paid ?: return pluralStringResource(R.plurals.automatic_payments_added, size, size)
    val value = paid.getFromValue()
    return stringResource(
        R.string.automatic_payment_added,
        paid.name(baseData),
        amountAndCode(value.amount.value, value.asset.code),
    )
}

// Its title, or else its category's name, or else what it is.
@Composable
@ReadOnlyComposable
private fun Transaction.name(baseData: AppBaseData): String =
    title?.value
        ?: baseData.categories.find { it.id == category }?.name?.value
        ?: stringResource(
            when (this) {
                is Income -> R.string.income
                is Expense -> R.string.expense
                is Transfer -> R.string.transfer
            }
        )

@ExperimentalAnimationApi
@ExperimentalFoundationApi
@Composable
private fun BoxWithConstraintsScope.UI(
    tab: MainTab,
    budgetTab: @Composable BoxWithConstraintsScope.() -> Unit,
    trendsTab: @Composable BoxWithConstraintsScope.() -> Unit,
    rememberNewBudget: @Composable () -> () -> Unit,

    selectTab: (MainTab) -> Unit,
    onCreateAccount: (CreateAccountData) -> Unit,
    quickAdds: ImmutableList<QuickAdd>,
    baseData: AppBaseData,
    onQuickAdd: (QuickAdd) -> Unit,
    onEditQuickAdd: (QuickAdd) -> Unit,
    bottomBarStyle: BottomBarStyle = BottomBarStyle.PILL,
) {
    when (tab) {
        MainTab.HOME -> HomeTab()
        MainTab.ACCOUNTS -> AccountsTab()
        MainTab.BUDGET -> budgetTab()
        MainTab.TRENDS -> trendsTab()
    }

    var accountModalData: AccountModalData? by remember { mutableStateOf(null) }
    var addMenuExpanded by remember { mutableStateOf(false) }

    val nav = navigation()
    BottomBar(
        tab = tab,
        style = bottomBarStyle,
        selectTab = selectTab,
        expanded = addMenuExpanded,
        setExpanded = { addMenuExpanded = it },

        onAddIncome = {
            nav.navigateTo(
                EditTransactionScreen(
                    initialTransactionId = null,
                    type = TransactionType.INCOME
                )
            )
        },
        onAddExpense = {
            nav.navigateTo(
                EditTransactionScreen(
                    initialTransactionId = null,
                    type = TransactionType.EXPENSE
                )
            )
        },
        onAddTransfer = {
            nav.navigateTo(
                EditTransactionScreen(
                    initialTransactionId = null,
                    type = TransactionType.TRANSFER
                )
            )
        },
        onAddPlannedPayment = {
            nav.navigateTo(
                EditPlannedScreen(
                    type = TransactionType.EXPENSE,
                    plannedPaymentRuleId = null
                )
            )
        },

        quickAdds = QuickAddsMenu(
            quickAdds = quickAdds,
            baseData = baseData,
            onQuickAdd = onQuickAdd,
            onEditQuickAdd = onEditQuickAdd,
            onEdit = { nav.navigateTo(QuickAddsScreen) },
        ),

        showAddAccountModal = {
            accountModalData = AccountModalData(
                account = null,
                balance = 0.0,
                baseCurrency = baseData.baseCurrency
            )
        },
        onAddBudget = rememberNewBudget(),
    )

    AccountModal(
        modal = accountModalData,
        onCreateAccount = onCreateAccount,
        onEditAccount = { _, _, _ -> },
        dismiss = {
            accountModalData = null
        }
    )
}

@ExperimentalAnimationApi
@ExperimentalFoundationApi
@Preview
@Composable
private fun PreviewMainScreen() {
    NivyPreview {
        UI(
            tab = MainTab.HOME,
            budgetTab = {},
            trendsTab = {},
            rememberNewBudget = { {} },
            selectTab = {},
            onCreateAccount = { },
            quickAdds = persistentListOf(),
            baseData = AppBaseData("BGN", persistentListOf(), persistentListOf()),
            onQuickAdd = {},
            onEditQuickAdd = {},
        )
    }
}
