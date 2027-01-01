package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.TransactionType
import com.nivy.data.model.QuickAdd
import com.nivy.ui.testing.PxPerDp
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.model.MainTab
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

// Side margin of the centered 282 dp pill on Paparazzi's Pixel 6 Pro, in dp.
internal const val PhonePillMargin = (1440 / PxPerDp - 282) / 2

/** How far up from the screen's bottom the bar reaches in this style, and its menu stands, in dp. */
internal val BottomBarStyle.barHeight: Int
    get() = when (this) {
        BottomBarStyle.PILL -> 80
        BottomBarStyle.CLASSIC -> 64
    }

/**
 * The main screen's bar on [tab], its add menu open when [expanded]. The menu holds [quickAdds], of
 * [baseData]'s accounts and categories: none unless a test gives some. What the bar and the menu do
 * goes to [actions], each as [BarAction] names it: nowhere unless a test listens.
 */
@Composable
internal fun BoxWithConstraintsScope.SampleBottomBar(
    tab: MainTab = MainTab.HOME,
    expanded: Boolean = false,
    quickAdds: ImmutableList<QuickAdd> = persistentListOf(),
    baseData: AppBaseData = AppBaseData("EUR", persistentListOf(), persistentListOf()),
    actions: (String) -> Unit = {},
) =
    BottomBar(
        tab = tab,
        selectTab = {},
        expanded = expanded,
        setExpanded = { actions(if (it) BarAction.OPEN else BarAction.CLOSE) },
        onAdd = {
            actions(
                when (it) {
                    TransactionType.INCOME -> BarAction.INCOME
                    TransactionType.EXPENSE -> BarAction.EXPENSE
                    TransactionType.TRANSFER -> BarAction.TRANSFER
                }
            )
        },
        onAddPlannedPayment = { actions(BarAction.PLANNED) },
        quickAdds = QuickAddsMenu(
            quickAdds = quickAdds,
            baseData = baseData,
            onQuickAdd = { actions(BarAction.add(it)) },
            onEditQuickAdd = { actions(BarAction.edit(it)) },
            onEdit = { actions(BarAction.EDIT_QUICK_ADDS) },
        ),
    )

/** What [SampleBottomBar] tells a test it was asked to do. */
internal object BarAction {
    const val OPEN = "open the menu"
    const val CLOSE = "close the menu"
    const val INCOME = "add income"
    const val EXPENSE = "add an expense"
    const val TRANSFER = "add a transfer"
    const val PLANNED = "add a planned payment"
    const val EDIT_QUICK_ADDS = "edit the quick adds"

    /** Adding [quickAdd], by its title. */
    fun add(quickAdd: QuickAdd) = "add ${quickAdd.title?.value}"

    /** Editing [quickAdd], by its title. */
    fun edit(quickAdd: QuickAdd) = "edit ${quickAdd.title?.value}"
}
