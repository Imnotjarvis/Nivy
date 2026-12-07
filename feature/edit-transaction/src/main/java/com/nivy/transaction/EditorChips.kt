package com.nivy.transaction

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.domain.RootScreen
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.ui.edit.core.CardChip
import com.nivy.wallet.ui.edit.core.CategoryChip
import com.nivy.wallet.ui.edit.core.ChipFrame
import com.nivy.wallet.ui.edit.core.ChipIcon
import com.nivy.wallet.ui.edit.core.ChipIconInset
import com.nivy.wallet.ui.edit.core.ChipLine
import com.nivy.wallet.ui.edit.core.ChipPart
import com.nivy.wallet.ui.edit.core.ChipSlot
import com.nivy.wallet.ui.edit.core.ChipStyle
import com.nivy.wallet.ui.edit.core.EditorChip
import com.nivy.wallet.ui.edit.core.EditorChipRow
import com.nivy.wallet.ui.edit.core.SwitchChip
import java.time.Instant
import java.time.LocalDateTime

/**
 * What the transaction has besides its title and description, in one wrapping row of chips: its
 * category, tags, due date, date, card, rate, and whether it's left out of the statistics.
 *
 * @param coveredBottom how high the amount panel covers the screen: the rate, as it comes, moves
 * clear of it.
 */
@Composable
internal fun EditorChips(
    state: EditTransactionViewState,
    open: OpenModals,
    onEvent: (EditTransactionViewEvent) -> Unit,
    coveredBottom: () -> Dp,
    modifier: Modifier = Modifier,
) {
    val now = LocalTimeProvider.current.utcNow()
    EditorChipRow(modifier = modifier) {
        ChipSlot { CategoryChip(category = state.category, onClick = { open.chooseCategory = true }) }

        ChipSlot { TagsChip(state.transactionAssociatedTags.size) { open.tags = true } }

        Fold(value = state.dueDate, loaded = state.loaded) { dueDate ->
            DueDateChip(dueDate) { onEvent(EditTransactionViewEvent.OnDueDateChanged(it)) }
        }

        // When it was made, unless it's a payment to come; a new one's is now until it's saved.
        Fold(value = (state.dateTime ?: now).takeIf { state.showsDate }, loaded = state.loaded) { dateTime ->
            DateTimeChip(dateTime = dateTime, onEvent = onEvent)
        }

        Fold(value = state.cardChoice(), loaded = state.loaded) { choice ->
            CardChip(
                cards = choice.cards,
                selected = choice.selected,
                onSelect = { onEvent(EditTransactionViewEvent.OnCreditCardChanged(it)) },
                chargeDate = choice.chargeDate,
                canMoveEarlier = choice.canMoveEarlier,
                onMoveCharge = { onEvent(EditTransactionViewEvent.OnMoveCharge(it)) },
            )
        }

        Fold(value = state.rateLabel(), loaded = state.loaded) { rate ->
            RateChip(
                rate = rate,
                coveredBottom = coveredBottom,
                onEdit = { open.exchangeRate = true },
                // A rate of null puts back the market's.
                onReset = { onEvent(EditTransactionViewEvent.UpdateExchangeRate(null)) },
            )
        }

        ChipSlot {
            // Left out of the statistics, still counted in the balance.
            SwitchChip(
                on = state.leftOut,
                offText = stringResource(R.string.leave_out_of_statistics),
                onText = stringResource(R.string.left_out_of_statistics),
                icon = R.drawable.home_more_menu_reports,
                onChange = { onEvent(EditTransactionViewEvent.OnLeftOutChanged(it)) },
                switchModifier = Modifier.testTag("editor_left_out"),
                iconInset = ChipIconInset,
            )
        }
    }
}

@Composable
private fun TagsChip(count: Int, onClick: () -> Unit) {
    if (count > 0) {
        EditorChip(
            text = pluralStringResource(R.plurals.tags_count, count, count),
            icon = R.drawable.ic_label_hashtag,
            set = true,
            onClick = onClick,
        )
    } else {
        EditorChip(text = stringResource(R.string.add_tags), icon = R.drawable.ic_plus, set = false, onClick = onClick)
    }
}

/** A planned payment's due date; a tap picks another day, at noon. */
@Composable
private fun DueDateChip(dueDate: Instant, onChange: (LocalDateTime) -> Unit) {
    // looked up on tap, so previews without the activity still draw
    val context = LocalContext.current
    val timeConverter = LocalTimeConverter.current
    val date = with(LocalTimeFormatter.current) {
        dueDate.formatLocal(TimeFormatter.Style.DateOnly(includeWeekDay = false))
    }
    EditorChip(
        text = stringResource(R.string.planned_for_date, date),
        icon = R.drawable.ic_planned_payments,
        set = true,
        onClick = {
            (context as RootScreen).pickDate(initialDate = with(timeConverter) { dueDate.toLocalDate() }) {
                onChange(it.atTime(12, 0))
            }
        },
    )
}

/** The day and the time it was made, each changed with a tap of its own. */
@Composable
private fun DateTimeChip(dateTime: Instant, onEvent: (EditTransactionViewEvent) -> Unit) {
    val local = with(LocalTimeConverter.current) { dateTime.toLocalDateTime() }
    val formatter = LocalTimeFormatter.current
    ChipFrame(filled = true) {
        ChipPart(
            modifier = Modifier.clickable { onEvent(EditTransactionViewEvent.OnChangeDate) },
            text = with(formatter) { local.format(TimeFormatter.Style.DateOnly(includeWeekDay = false)) },
            icon = R.drawable.ic_calendar,
            style = ChipStyle.Numbers,
            end = PartGap,
        )
        ChipLine()
        ChipPart(
            modifier = Modifier.clickable { onEvent(EditTransactionViewEvent.OnChangeTime) },
            text = with(formatter) { local.toLocalTime().format() },
            icon = null,
            style = ChipStyle.Numbers,
        )
    }
}

/**
 * A transfer's rate between its accounts' currencies: a tap enters another, the refresh puts back
 * the market's. As it comes, it moves into view only as far as it needs to clear [coveredBottom].
 */
@Composable
private fun RateChip(rate: String, coveredBottom: () -> Dp, onEdit: () -> Unit, onReset: () -> Unit) {
    val bringIntoView = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val covered by rememberUpdatedState(coveredBottom)
    LaunchedEffect(size) {
        if (size.height > 0) {
            val bottom = with(density) { (covered() + Clearance).toPx() }
            bringIntoView.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + bottom))
        }
    }

    ChipFrame(
        filled = true,
        modifier = Modifier
            .bringIntoViewRequester(bringIntoView)
            .onSizeChanged { size = it },
    ) {
        ChipPart(
            modifier = Modifier.clickable(onClick = onEdit),
            text = rate,
            icon = R.drawable.ic_currency,
            style = ChipStyle.Numbers,
            end = PartGap,
        )
        ChipLine()
        Box(
            modifier = Modifier
                .width(RefreshWidth)
                .fillMaxHeight()
                .clickable(onClick = onReset),
            contentAlignment = Alignment.Center,
        ) {
            ChipIcon(icon = R.drawable.ic_refresh, contentDescription = stringResource(R.string.rate_reset))
        }
    }
}

// A chip that comes and goes with what the transaction is, with the room under it: once the editor
// is [loaded] it opens and closes in place, what's under it following; before, as the transaction
// is read, it's drawn at once, a new chip each time it comes or goes. While it closes, it's drawn
// with the last value it had.
@Composable
private fun <T : Any> Fold(value: T?, loaded: Boolean, content: @Composable (T) -> Unit) {
    val last = remember { mutableStateOf(value) }
    if (value != null) last.value = value
    val visible = value != null
    key(if (loaded) null else visible) {
        AnimatedVisibility(visible = visible, enter = openInPlace(), exit = closeInPlace()) {
            ChipSlot { last.value?.let { content(it) } }
        }
    }
}

// The room on each side of the line between a chip's two parts.
private val PartGap = 12.dp

// The rate's refresh, a tap of its own.
private val RefreshWidth = 48.dp

// The room the rate keeps above the amount panel.
private val Clearance = 16.dp
