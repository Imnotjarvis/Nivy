package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Account
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.SoftOutline
import com.nivy.design.system.shapes.outline
import com.nivy.ui.R
import kotlinx.coroutines.flow.first

/**
 * The accounts to pick one from, with Add account last, in a row that brings the picked one into
 * view: 24 dp in, where the first one starts, unless it's in full view already. It opens there, and
 * glides there as another is picked.
 */
@Composable
@Suppress("ParameterNaming")
fun AccountsRow(
    accounts: List<Account>,
    selectedAccount: Account?,
    onSelectedAccountChanged: (Account) -> Unit,
    modifier: Modifier = Modifier,
    childrenTestTag: String? = null,
    onAddNewAccount: () -> Unit,
) {
    val lazyState = rememberLazyListState()
    var opened by remember { mutableStateOf(false) }
    val tickRoom = with(LocalDensity.current) { (TickIn + IconSize.Medium.box - NoTick).toPx() }

    LaunchedEffect(accounts, selectedAccount) {
        val selectedIndex = accounts.indexOf(selectedAccount)
        if (selectedIndex == -1) return@LaunchedEffect
        // Once the row is laid out, the chosen account stays where it is if it's in full view, and
        // otherwise comes to rest at the row's 24 dp margin, the one before it peeking out.
        val layout = snapshotFlow { lazyState.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
        val shown = layout.visibleItemsInfo.firstOrNull { it.index == selectedIndex }
        // One picked just now is about to open the tick's room.
        val opening = if (opened) tickRoom else 0f
        val inFullView = shown != null &&
            shown.offset >= layout.viewportStartOffset &&
            shown.offset + shown.size + opening <= layout.viewportEndOffset
        if (!inFullView) {
            if (opened) lazyState.animateScrollToItem(selectedIndex) else lazyState.scrollToItem(selectedIndex)
        }
        opened = true
    }

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        state = lazyState,
        contentPadding = PaddingValues(horizontal = 24.dp),
    ) {
        itemsIndexed(accounts, key = { _, account -> account.id.value }) { _, account ->
            Account(
                account = account,
                selected = selectedAccount == account,
                testTag = childrenTestTag ?: "account"
            ) {
                onSelectedAccountChanged(account)
            }
            Spacer(Modifier.width(8.dp))
        }

        item {
            AddAccount {
                onAddNewAccount()
            }
        }
    }
}

@Composable
private fun Account(
    account: Account,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    // Picked, it's filled with the accent and has a tick before its icon; the tick, the icon and the
    // name are readable on it, as on a button. The others are outlined. As tall either way: the tick
    // is as big as the icon.
    val share = chosenShare(selected)
    val textColor = choiceColor(share)

    Row(
        modifier = Modifier
            .clip(PillShape)
            .choiceFrame(share, SoftOutline, PillShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ChoiceTick(share, textColor, start = TickIn, bare = NoTick)

        ItemIconSDefaultIcon(
            iconName = account.icon?.id,
            defaultIcon = R.drawable.ic_custom_account_s,
            tint = textColor
        )

        Spacer(Modifier.width(4.dp))

        Text(
            modifier = Modifier.padding(vertical = 12.dp),
            text = account.name.value,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = textColor,
                fontWeight = FontWeight.ExtraBold
            )
        )

        Spacer(Modifier.width(24.dp))
    }
}

// Outlined as the accounts not picked are, and as every offer to add one is.
@Composable
private fun AddAccount(
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(PillShape)
            .outline(SoftOutline, PillShape)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(NoTick))

        NivyIcon(
            icon = R.drawable.ic_plus,
            tint = MaterialTheme.colorScheme.onSurface
        )

        Spacer(Modifier.width(4.dp))

        Text(
            modifier = Modifier.padding(vertical = 12.dp),
            text = stringResource(R.string.add_account),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold
            )
        )

        Spacer(Modifier.width(24.dp))
    }
}

// How far in from a chip's own 8 dp its tick is, and its icon without one.
private val TickIn = 4.dp
private val NoTick = 12.dp
