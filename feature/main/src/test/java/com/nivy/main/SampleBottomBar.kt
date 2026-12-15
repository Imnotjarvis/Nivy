package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.nivy.data.model.QuickAdd
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.model.MainTab
import com.nivy.wallet.ui.theme.components.BottomBarScroll
import com.nivy.wallet.ui.theme.components.rememberBottomBarScroll
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * The main screen's bar on [tab], its add menu open when [expanded], with nothing behind its
 * actions, hidden as [scroll] has it: shown, unless a test scrolls it away. The menu holds
 * [quickAdds], of [baseData]'s accounts and categories: none unless a test gives some.
 */
@Composable
internal fun BoxWithConstraintsScope.SampleBottomBar(
    tab: MainTab = MainTab.HOME,
    expanded: Boolean = false,
    scroll: BottomBarScroll = rememberBottomBarScroll(),
    quickAdds: ImmutableList<QuickAdd> = persistentListOf(),
    baseData: AppBaseData = AppBaseData("EUR", persistentListOf(), persistentListOf()),
) =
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
            quickAdds = quickAdds,
            baseData = baseData,
            onQuickAdd = {},
            onEditQuickAdd = {},
            onEdit = {},
        ),
        hiddenFraction = { scroll.hiddenFraction },
    )
