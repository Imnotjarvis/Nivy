package com.nivy.quickadd.list

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.motion.appearTween
import com.nivy.navigation.EditQuickAddScreen
import com.nivy.navigation.navigation
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.wallet.ui.component.quickadd.QuickAddRow
import com.nivy.wallet.ui.component.quickadd.name
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.theme.components.BarRoom
import com.nivy.wallet.ui.theme.components.IconSize
import com.nivy.wallet.ui.theme.components.MainActionBar
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.components.PageHeader
import com.nivy.wallet.ui.theme.components.ReorderButton
import com.nivy.wallet.ui.theme.components.ReorderModal

@Composable
fun BoxWithConstraintsScope.QuickAddsScreen() {
    val viewModel: QuickAddsViewModel = screenScopedViewModel()
    UI(state = viewModel.uiState(), onEvent = viewModel::onEvent)
}

/** The quick adds, each opening its editor, with a new one to add and their order to change. */
@Composable
internal fun BoxWithConstraintsScope.UI(
    state: QuickAddsState,
    onEvent: (QuickAddsEvent) -> Unit,
) {
    val nav = navigation()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = WindowInsets.systemBars.asPaddingValues(),
    ) {
        item {
            PageHeader(title = stringResource(R.string.quick_adds), onBack = { nav.back() }) {
                if (state.quickAdds.size > 1) {
                    ReorderButton { onEvent(QuickAddsEvent.ReorderVisible(true)) }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        if (state.quickAdds.isEmpty()) {
            item { NoQuickAdds() }
        }

        itemsIndexed(state.quickAdds, key = { _, quickAdd -> quickAdd.id.value }) { index, quickAdd ->
            QuickAddRow(
                quickAdd = quickAdd,
                baseData = state.baseData,
                piece = PanelPiece(first = index == 0, last = index == state.quickAdds.lastIndex),
                onClick = { nav.navigateTo(EditQuickAddScreen(quickAddId = quickAdd.id.value, type = quickAdd.type)) },
                modifier = Modifier.animateItem(
                    fadeInSpec = appearTween(),
                    placementSpec = appearTween(),
                    fadeOutSpec = appearTween(),
                ),
            )
        }

        item {
            Spacer(Modifier.height(BarRoom))
        }
    }

    MainActionBar {
        NivyButton(text = stringResource(R.string.new_quick_add), iconStart = R.drawable.ic_plus) {
            nav.navigateTo(EditQuickAddScreen(quickAddId = null, type = TransactionType.EXPENSE))
        }
    }

    ReorderModal(
        visible = state.reorderVisible,
        initialItems = state.quickAdds.map(::QuickAddItem),
        dismiss = { onEvent(QuickAddsEvent.ReorderVisible(false)) },
        onReordered = { items -> onEvent(QuickAddsEvent.Reorder(items.map { it.quickAdd })) },
    ) { _, item ->
        Text(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 24.dp)
                .padding(vertical = 8.dp),
            text = item.quickAdd.name(state.baseData),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

@Composable
private fun NoQuickAdds() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        NivyIcon(icon = R.drawable.ic_star_l, size = IconSize.Page, tint = Gray)
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.no_quick_adds),
            style = MaterialTheme.typography.titleLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
            ),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.no_quick_adds_description),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = Gray,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            ),
        )
    }
}
