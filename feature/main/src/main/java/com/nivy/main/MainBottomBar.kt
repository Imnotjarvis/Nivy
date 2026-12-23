package com.nivy.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nivy.data.model.QuickAdd
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.colors.shown
import com.nivy.design.system.motion.CoveredDimAlpha
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.shapes.PillShape
import com.nivy.ui.R
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.model.MainTab
import com.nivy.wallet.ui.component.quickadd.QuickAddMenuRow
import com.nivy.wallet.ui.theme.components.BottomBarFab
import com.nivy.wallet.ui.theme.components.BottomBarMenu
import com.nivy.wallet.ui.theme.components.MainBottomBarTabs
import com.nivy.wallet.ui.theme.components.MenuRow
import com.nivy.wallet.ui.theme.components.TabsBottomBar
import com.nivy.wallet.ui.theme.modal.AddModalBackHandling
import kotlinx.collections.immutable.ImmutableList
import java.util.UUID

// The add menu is open while [expanded]; the + and the menu share its animation. The bar and its +
// slide down off the screen as [hiddenFraction] has them.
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

    hiddenFraction: () -> Float = { 0f },
) {
    val modalId = remember { UUID.randomUUID() }

    AddModalBackHandling(
        modalId = modalId,
        visible = expanded
    ) {
        setExpanded(false)
    }

    // Like a dialog, the menu comes and goes in 200 ms: over the screen, which dims, the list grows
    // out of the +'s corner as the + turns into an x, all together. The bar stays as it is.
    val appeared = animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = appearTween(),
        label = "add_menu",
    )
    val shown by remember { derivedStateOf { appeared.value > 0f } }

    TabsBottomBar(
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

        BottomBarMenu(shown = { appeared.value }, open = expanded) {
            // The ways to add, expenses first. Income's icon in its green, whatever the palette, as
            // its amounts are; the others in the text's color; all of them the text's color in
            // minimal colors.
            val text = MaterialTheme.colorScheme.onSurface
            MenuRow(R.drawable.ic_expense, stringResource(R.string.expense), text, onClick = onAddExpense)
            MenuRow(
                icon = R.drawable.ic_income,
                name = stringResource(R.string.income),
                iconTint = incomeGreen(MaterialTheme.colorScheme.surface).shown(),
                onClick = onAddIncome,
            )
            MenuRow(R.drawable.ic_transfer, stringResource(R.string.transfer), text, onClick = onAddTransfer)
            MenuRow(
                icon = R.drawable.ic_planned_payments,
                name = stringResource(R.string.planned_payment),
                iconTint = text,
                onClick = onAddPlannedPayment,
            )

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
        }
    }

    // + & x button: in the accent, the add menu on every tab (as an x, the theme's gray): it adds
    // transactions. Accounts and Budget have their own + in their headers.
    // The accent, or the menu's grey as it opens: fading as the menu does, its + to what's readable
    // on the new color.
    val fabColor = if (expanded) MaterialTheme.colorScheme.onSurfaceVariant else Nivy
    val fabFill by animateColorAsState(fabColor, appearTween(), label = "add_fill")
    val fabSign by animateColorAsState(readableTint(fabColor, White), appearTween(), label = "add_sign")
    BottomBarFab(
        iconRotation = { 45f * appeared.value },
        hiddenFraction = hiddenFraction,
        modifier = Modifier.testTag("fab_add"),
        backgroundColor = fabFill,
        contentColor = fabSign,
        // It opens the add menu, and as an x closes it.
        contentDescription = stringResource(if (expanded) R.string.close else R.string.add_transaction),
    ) {
        setExpanded(!expanded)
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
 * The quick adds under their heading, after the ways to add, a row each: those added most often
 * are a tap away as the menu opens.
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            modifier = Modifier.weight(1f),
            text = stringResource(R.string.quick_add),
            style = MaterialTheme.typography.labelLarge.copy(color = Gray),
        )
        // 48 dp tall to tap, as the row right under it would take a tap any nearer to it; its text
        // ends 16 dp in, as the amounts under it do.
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(PillShape)
                .clickable(onClick = onEdit, role = Role.Button)
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.edit),
                style = MaterialTheme.typography.labelLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    textDecoration = TextDecoration.Underline,
                ),
            )
        }
    }
    quickAdds.forEach { quickAdd ->
        QuickAddMenuRow(
            quickAdd = quickAdd,
            baseData = baseData,
            onClick = { onQuickAdd(quickAdd) },
            onLongClick = { onEditQuickAdd(quickAdd) },
        )
    }
}
