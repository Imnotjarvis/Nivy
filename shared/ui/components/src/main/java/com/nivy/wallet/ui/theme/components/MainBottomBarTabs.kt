package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.base.model.BottomBarStyle
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.R
import com.nivy.wallet.data.model.MainTab

/**
 * The main screen's tabs as the bar shows them, [tab] selected: their icons alone, the selected one
 * in the accent. Without [selectTab] they're a picture, as the settings' sample of each [style]
 * draws them.
 */
@Composable
fun RowScope.MainBottomBarTabs(
    tab: MainTab,
    style: BottomBarStyle = AppBottomBar.style,
    selectTab: ((MainTab) -> Unit)? = null,
) {
    MainTab.entries.forEach { mainTab ->
        BottomBarTab(
            icon = mainTab.icon,
            name = stringResource(mainTab.label),
            selected = tab == mainTab,
            selectedColor = mainTab.bottomBarColor,
            showName = false,
            iconSize = mainTab.iconSize,
            style = style,
            onClick = selectTab?.let { { it(mainTab) } },
        )
    }
}

// The tabs as the bar shows them, each in the palette's accent while it's selected. Each drawing
// fills its box differently, so each is drawn at its own size and the four look as big as each
// other, about 21 dp across, the dollar sign, a narrow shape, a little taller.
@get:DrawableRes
private val MainTab.icon: Int
    get() = when (this) {
        MainTab.HOME -> R.drawable.ic_home
        MainTab.ACCOUNTS -> R.drawable.ic_accounts
        MainTab.BUDGET -> R.drawable.ic_budget_xl
        MainTab.TRENDS -> R.drawable.ic_vue_chart_diagram
    }

@get:StringRes
private val MainTab.label: Int
    get() = when (this) {
        MainTab.HOME -> R.string.home
        MainTab.ACCOUNTS -> R.string.accounts
        MainTab.BUDGET -> R.string.budgets
        MainTab.TRENDS -> R.string.trends
    }

/**
 * The tab's color: its icon's while it's selected. A selected tab is a state, so every tab takes
 * the accent: green means money in, orange what's upcoming and blue tags.
 */
val MainTab.bottomBarColor: Color
    get() = Nivy

private val MainTab.iconSize: Dp
    get() = when (this) {
        MainTab.HOME, MainTab.ACCOUNTS -> 43.dp
        MainTab.BUDGET -> 32.dp
        MainTab.TRENDS -> 24.dp
    }
