package com.nivy.main

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import com.nivy.design.system.motion.CoveredDimAlpha
import com.nivy.design.system.motion.appearTween
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.zIndex
import com.nivy.wallet.data.model.MainTab
import com.nivy.ui.R
import com.nivy.design.system.colors.Blue
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.Orange
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.shown
import com.nivy.design.system.colors.Nivy
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.ui.theme.modal.AddModalBackHandling
import java.util.UUID
import androidx.compose.material3.MaterialTheme
import com.nivy.wallet.ui.theme.components.TabsBottomBar
import com.nivy.wallet.ui.theme.components.BottomBarTab
import com.nivy.wallet.ui.theme.components.BottomBarFab
import com.nivy.wallet.ui.theme.components.BottomBarMenu
import com.nivy.wallet.ui.theme.components.BottomBarMenuButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.data.model.QuickAdd
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.shapes.PillShape
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.component.quickadd.QuickAddTile
import kotlinx.collections.immutable.ImmutableList

// The bar's buttons and their expand animation share one state.
@Composable
internal fun BoxWithConstraintsScope.BottomBar(
    tab: MainTab,
    selectTab: (MainTab) -> Unit,

    onAddIncome: () -> Unit,
    onAddExpense: () -> Unit,
    onAddTransfer: () -> Unit,
    onAddPlannedPayment: () -> Unit,

    quickAdds: QuickAddsMenu,

    showAddAccountModal: () -> Unit,
    onAddBudget: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    val modalId = remember { UUID.randomUUID() }

    AddModalBackHandling(
        modalId = modalId,
        visible = expanded
    ) {
        expanded = false
    }

    // Like a dialog, the menu comes and goes in a fifth of a second: over the screen, which dims,
    // the panel turns solid along the bottom edge and the buttons come out of the + as it rises
    // level with them and turns into an x, all together.
    val appeared = animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = appearTween(),
        label = "add_menu",
    )
    val shown by remember { derivedStateOf { appeared.value > 0f } }

    TabsBottomBar(
        contentAlpha = { 1f - appeared.value },
        tabs = {
            // Their icons alone, each in its palette color when it's selected.
            MainTab.entries.forEach { mainTab ->
                BottomBarTab(
                    icon = mainTab.icon,
                    name = stringResource(mainTab.label),
                    selected = tab == mainTab,
                    selectedColor = mainTab.color,
                    showName = false,
                    iconSize = mainTab.iconSize,
                ) {
                    selectTab(mainTab)
                }
            }
        },
    )

    if (shown) {
        // The animated values are read while drawing, not in composition.
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind { drawRect(Color.Black, alpha = CoveredDimAlpha * appeared.value) }
                // No ripple: on the dim it would wash over the whole screen as the menu closes.
                .clickable(interactionSource = null, indication = null, enabled = expanded) {
                    expanded = false
                }
                .zIndex(100f)
        )

        BottomBarMenu(
            shown = { appeared.value },
            above = {
                NivyOutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    iconStart = R.drawable.ic_planned_payments,
                    text = stringResource(R.string.add_planned_payment),
                    solidBackground = true
                ) {
                    onAddPlannedPayment()
                }

                if (quickAdds.quickAdds.isNotEmpty()) {
                    QuickAdds(
                        quickAdds = quickAdds.quickAdds,
                        baseData = quickAdds.baseData,
                        onQuickAdd = {
                            expanded = false
                            quickAdds.onQuickAdd(it)
                        },
                        onEditQuickAdd = {
                            expanded = false
                            quickAdds.onEditQuickAdd(it)
                        },
                        onEdit = {
                            expanded = false
                            quickAdds.onEdit()
                        },
                    )
                }
            },
        ) {
            // Income's green and expenses' red, as their amounts are, whatever the palette; the text
            // color in minimal colors.
            BottomBarMenuButton(
                icon = R.drawable.ic_income,
                name = stringResource(R.string.income),
                color = incomeGreen(MaterialTheme.colorScheme.surface).shown(),
                onClick = onAddIncome
            )
            BottomBarMenuButton(
                icon = R.drawable.ic_expense,
                name = stringResource(R.string.expense),
                color = expenseRed(MaterialTheme.colorScheme.surface).shown(),
                onClick = onAddExpense
            )
            BottomBarMenuButton(
                icon = R.drawable.ic_transfer,
                name = stringResource(R.string.transfer),
                color = Nivy,
                onClick = onAddTransfer
            )
        }
    }

    // + & x button: in the tab's color, the add menu on Home and Trends (as an x, the theme's gray),
    // a new account on Accounts and a new budget on Budget.
    BottomBarFab(
        open = { appeared.value },
        iconRotation = { 45f * appeared.value },
        modifier = Modifier.testTag("fab_add"),
        backgroundColor = if (expanded) MaterialTheme.colorScheme.onSurfaceVariant else tab.color,
        contentDescription = when (tab) {
            // It opens the add menu, and as an x closes it.
            MainTab.HOME, MainTab.TRENDS -> stringResource(if (expanded) R.string.close else R.string.add)
            MainTab.ACCOUNTS -> stringResource(R.string.add_account)
            MainTab.BUDGET -> stringResource(R.string.add_budget)
        },
    ) {
        when (tab) {
            MainTab.HOME, MainTab.TRENDS -> expanded = !expanded
            MainTab.ACCOUNTS -> showAddAccountModal()
            MainTab.BUDGET -> onAddBudget()
        }
    }
}

// The tabs as the bar shows them: Home in the palette's accent, Accounts in its second color,
// Budget in its third and Trends in its fourth. Their icons are a third bigger than elsewhere, as
// the + beside them is: Home's and Accounts' are drawn on 32 dp, and Budget's and Trends', on a
// smaller grid, on 22 dp, to look as big.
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

private val MainTab.color: Color
    get() = when (this) {
        MainTab.HOME -> Nivy
        MainTab.ACCOUNTS -> Green
        MainTab.BUDGET -> Orange
        MainTab.TRENDS -> Blue
    }

private val MainTab.iconSize: Dp
    get() = when (this) {
        MainTab.HOME, MainTab.ACCOUNTS -> 32.dp * TabIconScale
        MainTab.BUDGET, MainTab.TRENDS -> 22.dp * TabIconScale
    }

private const val TabIconScale = 4f / 3

/**
 * The quick adds the add menu shows, in their order, with the accounts and categories they show: a
 * tap adds one, a long press opens the transaction editor filled in with it, Edit opens their list.
 */
internal class QuickAddsMenu(
    val quickAdds: ImmutableList<QuickAdd>,
    val baseData: AppBaseData,
    val onQuickAdd: (QuickAdd) -> Unit,
    val onEditQuickAdd: (QuickAdd) -> Unit,
    val onEdit: () -> Unit,
)

/**
 * The quick adds under their heading, three to a row, by the buttons that add a transaction:
 * those added most often are within the thumb's reach, Add planned payment above them.
 */
@Composable
private fun QuickAdds(
    quickAdds: ImmutableList<QuickAdd>,
    baseData: AppBaseData,
    onQuickAdd: (QuickAdd) -> Unit,
    onEditQuickAdd: (QuickAdd) -> Unit,
    onEdit: () -> Unit,
) {
    Spacer(Modifier.height(8.dp))
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            modifier = Modifier.weight(1f),
            text = stringResource(R.string.quick_add),
            style = MaterialTheme.typography.labelLarge.copy(color = Gray),
        )
        // Taller than its text, to be easy to tap.
        Text(
            modifier = Modifier
                .clip(PillShape)
                .clickable(onClick = onEdit, role = Role.Button)
                .padding(vertical = 8.dp, horizontal = 4.dp),
            text = stringResource(R.string.edit),
            style = MaterialTheme.typography.labelLarge.copy(color = Nivy),
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(QuickAddGap)) {
        quickAdds.chunked(QuickAddsPerRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(QuickAddGap)) {
                row.forEach { quickAdd ->
                    QuickAddTile(
                        modifier = Modifier.weight(1f),
                        quickAdd = quickAdd,
                        baseData = baseData,
                        onClick = { onQuickAdd(quickAdd) },
                        onLongClick = { onEditQuickAdd(quickAdd) },
                    )
                }
                // A last row that isn't full keeps the others' widths.
                repeat(QuickAddsPerRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private const val QuickAddsPerRow = 3
private val QuickAddGap = 8.dp
