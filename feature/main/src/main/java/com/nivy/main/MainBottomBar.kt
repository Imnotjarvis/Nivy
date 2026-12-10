package com.nivy.main

import androidx.compose.animation.core.animateFloatAsState
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.zIndex
import com.nivy.wallet.data.model.MainTab
import com.nivy.ui.R
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.shown
import com.nivy.design.system.colors.Nivy
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.ui.theme.modal.AddModalBackHandling
import java.util.UUID
import androidx.compose.material3.MaterialTheme
import com.nivy.wallet.ui.theme.components.TabsBottomBar
import com.nivy.wallet.ui.theme.components.MainBottomBarTabs
import com.nivy.wallet.ui.theme.components.bottomBarColor
import com.nivy.wallet.ui.theme.components.BottomBarFab
import com.nivy.wallet.ui.theme.components.BottomBarMenu
import com.nivy.wallet.ui.theme.components.BottomBarMenuButton
import com.nivy.wallet.ui.theme.components.BottomBarMenuLineInset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nivy.data.model.QuickAdd
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.shapes.PillShape
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.component.quickadd.QuickAddTile
import kotlinx.collections.immutable.ImmutableList

// The add menu is open while [expanded]; the + and the menu's buttons share its animation. The bar
// and its + slide down off the screen as [hiddenFraction] has them.
@Composable
internal fun BoxWithConstraintsScope.BottomBar(
    tab: MainTab,
    selectTab: (MainTab) -> Unit,
    expanded: Boolean,
    setExpanded: (Boolean) -> Unit,

    onAddIncome: () -> Unit,
    onAddExpense: () -> Unit,
    onAddTransfer: () -> Unit,
    onAddPlannedPayment: () -> Unit,

    quickAdds: QuickAddsMenu,

    showAddAccountModal: () -> Unit,
    onAddBudget: () -> Unit,
    hiddenFraction: () -> Float = { 0f },
) {
    val modalId = remember { UUID.randomUUID() }

    AddModalBackHandling(
        modalId = modalId,
        visible = expanded
    ) {
        setExpanded(false)
    }

    // Like a dialog, the menu comes and goes in 200 ms: over the screen, which dims,
    // the panel turns solid along the bottom edge and the buttons come out from behind the + as it
    // turns into an x, all together.
    val appeared = animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = appearTween(),
        label = "add_menu",
    )
    val shown by remember { derivedStateOf { appeared.value > 0f } }

    TabsBottomBar(
        iconsOnly = true,
        contentAlpha = { 1f - appeared.value },
        hiddenFraction = hiddenFraction,
        tabs = { MainBottomBarTabs(tab, selectTab = selectTab) },
    )

    if (shown) {
        // The animated values are read while drawing, not in composition.
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind { drawRect(Color.Black, alpha = CoveredDimAlpha * appeared.value) }
                // No ripple: on the dim it would wash over the whole screen as the menu closes.
                .clickable(interactionSource = null, indication = null, enabled = expanded) {
                    setExpanded(false)
                }
                .zIndex(100f)
        )

        BottomBarMenu(
            shown = { appeared.value },
            above = {
                // A block of the menu: the theme's corners, nested in the island's on the island.
                NivyOutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    iconStart = R.drawable.ic_planned_payments,
                    text = stringResource(R.string.add_planned_payment),
                    solidBackground = true,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    onAddPlannedPayment()
                }

                if (quickAdds.quickAdds.isNotEmpty()) {
                    QuickAdds(
                        quickAdds = quickAdds.quickAdds,
                        baseData = quickAdds.baseData,
                        onQuickAdd = {
                            setExpanded(false)
                            quickAdds.onQuickAdd(it)
                        },
                        onEditQuickAdd = {
                            setExpanded(false)
                            quickAdds.onEditQuickAdd(it)
                        },
                        onEdit = {
                            setExpanded(false)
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
    // The tab's color, or the menu's grey as it opens: fading as the page or the menu does, its +
    // to what's readable on the new color.
    val fabColor = if (expanded) MaterialTheme.colorScheme.onSurfaceVariant else tab.bottomBarColor
    val fabFill by animateColorAsState(fabColor, appearTween(), label = "add_fill")
    val fabSign by animateColorAsState(readableTint(fabColor, White), appearTween(), label = "add_sign")
    BottomBarFab(
        iconRotation = { 45f * appeared.value },
        hiddenFraction = hiddenFraction,
        modifier = Modifier.testTag("fab_add"),
        backgroundColor = fabFill,
        contentColor = fabSign,
        contentDescription = when (tab) {
            // It opens the add menu, and as an x closes it.
            MainTab.HOME, MainTab.TRENDS -> stringResource(if (expanded) R.string.close else R.string.add)
            MainTab.ACCOUNTS -> stringResource(R.string.add_account)
            MainTab.BUDGET -> stringResource(R.string.add_budget)
        },
    ) {
        when (tab) {
            MainTab.HOME, MainTab.TRENDS -> setExpanded(!expanded)
            MainTab.ACCOUNTS -> showAddAccountModal()
            MainTab.BUDGET -> onAddBudget()
        }
    }
}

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
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = BottomBarMenuLineInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
