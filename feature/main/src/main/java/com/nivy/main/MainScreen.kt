package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nivy.accounts.AccountsTab
import com.nivy.base.model.TransactionType
import com.nivy.home.HomeTab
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.data.model.QuickAdd
import com.nivy.navigation.QuickAddsScreen
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.component.quickadd.currency
import com.nivy.wallet.ui.component.quickadd.name
import com.nivy.wallet.ui.theme.components.BottomBarScroll
import com.nivy.wallet.ui.theme.components.rememberBottomBarScroll
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import kotlinx.collections.immutable.ImmutableList
import java.util.UUID

/**
 * The main screen: the tab the user's on, under the bottom bar. Budget and Trends come from their
 * own features, which this one doesn't depend on, so the app hands them in: [budgetTab] and
 * [trendsTab], each taking its content's modifier as the other tabs do. [undoMessage] comes from it
 * too, as every page has it. The bar hides as the page scrolls down and comes back as it scrolls up,
 * and the message with it.
 */
@Composable
fun BoxWithConstraintsScope.MainScreen(
    budgetTab: @Composable BoxWithConstraintsScope.(Modifier) -> Unit,
    trendsTab: @Composable BoxWithConstraintsScope.(Modifier) -> Unit,
    undoMessage: @Composable BoxWithConstraintsScope.(hiddenFraction: () -> Float) -> Unit,
) {
    val viewModel: MainViewModel = viewModel()
    val barScroll = rememberBottomBarScroll()

    LaunchedEffect(Unit) {
        viewModel.start()
    }
    // Each time the app opens or comes back to the main screen: what came due adds itself, and the
    // bar shows again.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.addAutomaticPayments()
        barScroll.show()
    }

    val mainScreenState = LocalMainScreenState.current
    // Back from another tab goes to Home; from Home it leaves the app.
    BackHandler(enabled = mainScreenState.tab != MainTab.HOME) {
        mainScreenState.selectTab(MainTab.HOME)
    }
    UI(
        tab = mainScreenState.tab,
        barScroll = barScroll,
        budgetTab = budgetTab,
        trendsTab = trendsTab,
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

    undoMessage { barScroll.hiddenFraction }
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

@Composable
private fun BoxWithConstraintsScope.UI(
    tab: MainTab,
    barScroll: BottomBarScroll,
    budgetTab: @Composable BoxWithConstraintsScope.(Modifier) -> Unit,
    trendsTab: @Composable BoxWithConstraintsScope.(Modifier) -> Unit,

    selectTab: (MainTab) -> Unit,
    onCreateAccount: (CreateAccountData) -> Unit,
    quickAdds: ImmutableList<QuickAdd>,
    baseData: AppBaseData,
    onQuickAdd: (QuickAdd) -> Unit,
    onEditQuickAdd: (QuickAdd) -> Unit,
) {
    // Each tab comes with the bar shown.
    LaunchedEffect(barScroll, tab) {
        barScroll.show()
    }
    // A new account's dialog: the + in the Accounts tab's header opens it.
    var accountModalData: AccountModalData? by remember { mutableStateOf(null) }
    // What each page scrolls, a list or a column, reaches the bar from the page's content.
    TabPages(tab) { shown, content ->
        val page = content.nestedScroll(barScroll.connection)
        when (shown) {
            MainTab.HOME -> HomeTab(page)
            MainTab.ACCOUNTS -> AccountsTab(
                page,
                onAddAccount = {
                    accountModalData = AccountModalData(
                        account = null,
                        balance = 0.0,
                        baseCurrency = baseData.baseCurrency
                    )
                },
            )
            MainTab.BUDGET -> budgetTab(page)
            MainTab.TRENDS -> trendsTab(page)
        }
    }

    var addMenuExpanded by remember { mutableStateOf(false) }
    // Open, the add menu keeps the bar shown: it opens from the +, and the page scrolling on under
    // it, as a fling, doesn't take the bar away.
    SideEffect { barScroll.keepShown = addMenuExpanded }

    val nav = navigation()
    BottomBar(
        tab = tab,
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

        hiddenFraction = { barScroll.hiddenFraction },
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
