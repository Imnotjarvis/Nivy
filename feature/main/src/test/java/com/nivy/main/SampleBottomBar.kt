package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.model.MainTab
import kotlinx.collections.immutable.persistentListOf

/** The main screen's bar on [tab], its add menu open when [expanded], with nothing behind its actions. */
@Composable
internal fun BoxWithConstraintsScope.SampleBottomBar(tab: MainTab = MainTab.HOME, expanded: Boolean = false) =
    BottomBar(
        tab = tab,
        selectTab = {},
        expanded = expanded,
        setExpanded = {},
        onAddIncome = {},
        onAddExpense = {},
        onAddTransfer = {},
        onAddPlannedPayment = {},
        quickAdds = QuickAddsMenu(
            quickAdds = persistentListOf(),
            baseData = AppBaseData("EUR", persistentListOf(), persistentListOf()),
            onQuickAdd = {},
            onEditQuickAdd = {},
            onEdit = {},
        ),
        showAddAccountModal = {},
        onAddBudget = {},
    )
