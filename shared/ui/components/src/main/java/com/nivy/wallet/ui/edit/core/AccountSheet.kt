package com.nivy.wallet.ui.edit.core

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Account
import com.nivy.data.model.CreditCard
import com.nivy.design.system.colors.Gray
import com.nivy.design.utils.thenIf
import com.nivy.domain.usecase.creditcard.cardOfTappedAccount
import com.nivy.ui.R
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.theme.components.ChoiceFrame
import com.nivy.wallet.ui.theme.components.ChoiceTick
import com.nivy.wallet.ui.theme.components.choiceColor
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.dialogOpening
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.unbroken
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/**
 * Where an account is chosen, titled as the row that opens it: every account with what it holds, and its
 * credit cards under it. Only what's chosen, the [account] itself or the [creditCard] it's paid with, has
 * the accent and a tick, and it's in sight as the sheet opens. A tap on another picks it and closes; on
 * what's chosen already it closes too, after [onKeep].
 *
 * An account's row pays as a new expense on it starts ([cardOfTappedAccount]). Under the card chosen,
 * with a [charge], two chips move that by a month, and the sheet stays open.
 */
@Composable
fun BoxScope.AccountSheet(
    visible: Boolean,
    title: String,
    accounts: ImmutableList<AccountChoice>,
    account: Account?,
    onChoose: (Account, CreditCard?) -> Unit,
    onAddAccount: () -> Unit,
    dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    creditCard: CreditCard? = null,
    charge: CardCharge? = null,
    onMoveCharge: (months: Int) -> Unit = {},
    onKeep: () -> Unit = {},
) {
    // What's picked shows on the page: the sheet closes as it was.
    val shown = dialogData(ShownAccounts(title, accounts, account, creditCard, charge), visible)
    val scroll = remember(dialogOpening(visible)) { ScrollState(initial = 0) }

    NivyModal(
        modifier = modifier,
        visible = visible,
        dismiss = dismiss,
        primaryAction = {},
        scrollState = scroll,
    ) {
        var chosen by remember { mutableStateOf(Rect.Zero) }
        var height by remember { mutableIntStateOf(0) }
        LaunchedEffect(scroll) { scroll.showAtOpening(chosen = { chosen }, listHeight = { height }) }

        Column(
            Modifier
                .onSizeChanged { height = it.height }
                .selectableGroup()
        ) {
            Spacer(Modifier.height(28.dp))
            ModalTitle(text = shown.title)
            Spacer(Modifier.height(16.dp))

            shown.accounts.forEach { choice ->
                AccountRows(
                    choice = choice,
                    shown = shown,
                    reportChosen = { chosen = it },
                    onPick = { card ->
                        onChoose(choice.account, card)
                        dismiss()
                    },
                    onKeep = {
                        onKeep()
                        dismiss()
                    },
                    onMoveCharge = onMoveCharge,
                )
            }

            Spacer(Modifier.height(8.dp))
            EditorChip(
                modifier = Modifier.padding(horizontal = 24.dp),
                text = stringResource(R.string.add_account),
                icon = R.drawable.ic_plus,
                onClick = onAddAccount,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Immutable
private data class ShownAccounts(
    val title: String,
    val accounts: ImmutableList<AccountChoice>,
    val account: Account?,
    val creditCard: CreditCard?,
    val charge: CardCharge?,
)

// As the sheet opens, scrolls to what's [chosen] when it isn't in sight already: to the middle of what
// the sheet's foot, measured after the list, leaves of it.
private suspend fun ScrollState.showAtOpening(chosen: () -> Rect, listHeight: () -> Int) {
    val foot = snapshotFlow { if (maxValue == Int.MAX_VALUE) 0 else maxValue + viewportSize - listHeight() }
        .first { it > 0 }
    val seen = viewportSize - foot
    if (chosen().bottom > seen) scrollTo((chosen().center.y - seen / 2).roundToInt())
}

/** An account's row, and its cards' under it, further in. */
@Composable
private fun AccountRows(
    choice: AccountChoice,
    shown: ShownAccounts,
    reportChosen: (Rect) -> Unit,
    onPick: (CreditCard?) -> Unit,
    onKeep: () -> Unit,
    onMoveCharge: (months: Int) -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surface
    val account = choice.account
    val accountChosen = shown.creditCard == null && account.id == shown.account?.id
    SheetRow(
        name = account.name.value,
        end = choice.balance?.let { amountAndCode(it, account.asset.code, AmountKind.Balance) },
        chosen = accountChosen,
        reportChosen = reportChosen,
        onClick = { if (accountChosen) onKeep() else onPick(cardOfTappedAccount(choice.ownCard, shown.creditCard)) },
    ) {
        AccountIcon(account, on = surface)
    }

    choice.cards.forEach { card ->
        val cardChosen = card.id == shown.creditCard?.id
        val charge = shown.charge?.takeIf { cardChosen }
        SheetRow(
            start = CardStart,
            name = card.name.value,
            end = if (charge != null) {
                stringResource(R.string.charged_on_date, dayLabel(charge.day).unbroken())
            } else {
                stringResource(R.string.charged_on_day, card.chargeDay.toString())
            },
            chosen = cardChosen,
            reportChosen = reportChosen,
            onClick = { if (cardChosen) onKeep() else onPick(card) },
        ) {
            CardIcon(account, on = surface)
        }
        if (charge != null) ChargeChips(charge, onMoveCharge)
    }
}

// The tick only takes room where it is, so the icons of the others stay at the rows' edge.
@Composable
private fun SheetRow(
    name: String,
    end: String?,
    chosen: Boolean,
    reportChosen: (Rect) -> Unit,
    onClick: () -> Unit,
    start: Dp = 24.dp,
    icon: @Composable () -> Unit,
) {
    ChoiceFrame(
        chosen = chosen,
        onClick = onClick,
        modifier = Modifier.thenIf(chosen) { onPlaced { reportChosen(it.boundsInParent()) } },
        start = start,
    ) { share, color ->
        ChoiceTick(share, color, start = 12.dp, bare = 12.dp)
        Spacer(Modifier.width(4.dp * share))
        // The name says whose it is, so the icon isn't read.
        Box(Modifier.clearAndSetSemantics {}) { icon() }
        Spacer(Modifier.width(12.dp))
        NameAndEnd(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp),
            name = {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge.copy(color = color, fontWeight = FontWeight.Bold),
                )
            },
            end = {
                if (end != null) {
                    Text(
                        text = end,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = choiceColor(share, off = Gray),
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
            },
            gap = 12.dp,
            wrapsName = true,
        )
    }
}

@Composable
private fun ChargeChips(charge: CardCharge, onMove: (months: Int) -> Unit) {
    FlowRow(
        modifier = Modifier.padding(start = CardStart, end = 16.dp, top = 4.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (charge.canMoveEarlier) ChargeChip(stringResource(R.string.a_month_earlier)) { onMove(-1) }
        ChargeChip(stringResource(R.string.a_month_later)) { onMove(1) }
    }
}

@Composable
private fun ChargeChip(text: String, onClick: () -> Unit) {
    ChipFrame(filled = false) {
        ChipPart(
            modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
            text = text,
            icon = null,
            style = ChipStyle.Offer,
            end = 12.dp,
        )
    }
}

// Under its account's name, past its icon.
private val CardStart = 64.dp
