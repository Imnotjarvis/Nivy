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
import com.nivy.design.system.colors.Blue
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.Orange
import com.nivy.ui.R
import com.nivy.wallet.data.model.MainTab

@Composable
fun RowScope.MainBottomBarTabs(tab: MainTab, style: BottomBarStyle, selectTab: ((MainTab) -> Unit)? = null) {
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

val MainTab.bottomBarColor: Color
    get() = when (this) {
        MainTab.HOME -> Nivy
        MainTab.ACCOUNTS -> Green
        MainTab.BUDGET -> Orange
        MainTab.TRENDS -> Blue
    }

// Each icon is a third bigger than elsewhere. Budget and Trends are drawn on a smaller grid.
private val MainTab.iconSize: Dp
    get() = when (this) {
        MainTab.HOME, MainTab.ACCOUNTS -> 32.dp * TabIconScale
        MainTab.BUDGET, MainTab.TRENDS -> 22.dp * TabIconScale
    }

private const val TabIconScale = 4f / 3
