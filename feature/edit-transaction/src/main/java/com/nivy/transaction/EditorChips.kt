package com.nivy.transaction

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Category
import com.nivy.design.system.colors.categoryColor
import com.nivy.design.system.colors.tinted
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.domain.RootScreen
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.ui.theme.components.getCustomIconIdS
import java.time.Instant
import java.time.LocalDateTime

/**
 * What the transaction has besides its title and description, in one wrapping row of chips: its
 * category, tags, due date, date, card, rate, and whether it's left out of the statistics.
 *
 * @param coveredBottom how high the amount panel covers the screen: the rate, as it comes, moves
 * clear of it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditorChips(
    state: EditTransactionViewState,
    open: OpenModals,
    onEvent: (EditTransactionViewEvent) -> Unit,
    coveredBottom: () -> Dp,
    modifier: Modifier = Modifier,
) {
    val now = LocalTimeProvider.current.utcNow()
    FlowRow(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ChipGap),
    ) {
        Spaced { CategoryChip(state.category) { open.chooseCategory = true } }

        Spaced { TagsChip(state.transactionAssociatedTags.size) { open.tags = true } }

        Fold(value = state.dueDate, loaded = state.loaded) { dueDate ->
            DueDateChip(dueDate) { onEvent(EditTransactionViewEvent.OnDueDateChanged(it)) }
        }

        // When it was made, unless it's a payment to come; a new one's is now until it's saved.
        Fold(value = (state.dateTime ?: now).takeIf { state.showsDate }, loaded = state.loaded) { dateTime ->
            DateTimeChip(dateTime = dateTime, onEvent = onEvent)
        }

        Fold(value = state.cardChoice(), loaded = state.loaded) { choice ->
            CardChip(choice = choice, onEvent = onEvent)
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

        Spaced {
            LeftOutChip(leftOut = state.leftOut) { onEvent(EditTransactionViewEvent.OnLeftOutChanged(it)) }
        }
    }
}

@Composable
private fun CategoryChip(category: Category?, onClick: () -> Unit) {
    if (category == null) {
        OneChip(text = stringResource(R.string.add_category), icon = R.drawable.ic_plus, set = false, onClick = onClick)
        return
    }
    // As the category's button colors it: a light tint of its color, its name and icon deeper.
    val tint = categoryColor(category.color.value).tinted(MaterialTheme.colorScheme.surface)
    ChipFrame(filled = true, fill = tint.fill) {
        ChipPart(
            modifier = Modifier.clickable(onClick = onClick),
            text = category.name.value,
            icon = getCustomIconIdS(iconName = category.icon?.id, defaultIcon = R.drawable.ic_custom_category_s),
            style = ChipStyle.Set,
            color = tint.content,
        )
    }
}

@Composable
private fun TagsChip(count: Int, onClick: () -> Unit) {
    if (count > 0) {
        OneChip(
            text = pluralStringResource(R.plurals.tags_count, count, count),
            icon = R.drawable.ic_label_hashtag,
            set = true,
            onClick = onClick,
        )
    } else {
        OneChip(text = stringResource(R.string.add_tags), icon = R.drawable.ic_plus, set = false, onClick = onClick)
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
    OneChip(text = stringResource(R.string.planned_for_date, date), icon = R.drawable.ic_planned_payments, set = true) {
        (context as RootScreen).pickDate(initialDate = with(timeConverter) { dueDate.toLocalDate() }) {
            onChange(it.atTime(12, 0))
        }
    }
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

/** What it's paid with, and when a credit card charges it; a tap opens the menu to change them. */
@Composable
private fun CardChip(choice: CardChoiceShown, onEvent: (EditTransactionViewEvent) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val name = choice.selected?.name?.value ?: stringResource(R.string.card_choice_debit)
    val label = choice.chargeDate?.let { charge ->
        val date = with(LocalTimeFormatter.current) {
            charge.format(TimeFormatter.Style.DateOnly(includeWeekDay = false))
        }
        stringResource(R.string.card_charged_on, name, date)
    } ?: name
    Box {
        ChipFrame(filled = true, modifier = Modifier.testTag("card_choice")) {
            ChipPart(
                modifier = Modifier.clickable { expanded = true },
                text = label,
                icon = R.drawable.ic_vue_money_card,
                style = ChipStyle.Set,
                iconInset = LargeIconInset,
            )
        }

        EditorDropdown(expanded = expanded, onDismiss = { expanded = false }) {
            CardMenuItems(
                cards = choice.cards,
                selected = choice.selected,
                hasChargeDate = choice.chargeDate != null,
                canMoveEarlier = choice.canMoveEarlier,
                onSelect = {
                    expanded = false
                    onEvent(EditTransactionViewEvent.OnCreditCardChanged(it))
                },
                // The menu stays open: the chip above it shows the new date.
                onMove = { onEvent(EditTransactionViewEvent.OnMoveCharge(it)) },
            )
        }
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

/** Leaves the transaction out of the statistics, still counted in the balance: a switch. */
@Composable
private fun LeftOutChip(leftOut: Boolean, onLeftOutChange: (Boolean) -> Unit) {
    ChipFrame(filled = leftOut) {
        ChipPart(
            modifier = Modifier
                .toggleable(value = leftOut, role = Role.Switch, onValueChange = onLeftOutChange)
                .testTag("editor_left_out"),
            text = stringResource(if (leftOut) R.string.left_out_of_statistics else R.string.leave_out_of_statistics),
            icon = R.drawable.home_more_menu_reports,
            style = if (leftOut) ChipStyle.Set else ChipStyle.Offer,
            iconInset = LargeIconInset,
        )
    }
}

/** A chip of one part: filled once [set], outlined while it's an offer. */
@Composable
private fun OneChip(text: String, @DrawableRes icon: Int, set: Boolean, onClick: () -> Unit) {
    ChipFrame(filled = set) {
        ChipPart(
            modifier = Modifier.clickable(onClick = onClick),
            text = text,
            icon = icon,
            style = if (set) ChipStyle.Set else ChipStyle.Offer,
        )
    }
}

// A chip with the room under it, so the next row starts below.
@Composable
private fun Spaced(content: @Composable () -> Unit) {
    Box(Modifier.padding(bottom = ChipGap)) { content() }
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
            Spaced { last.value?.let { content(it) } }
        }
    }
}

private val ChipGap = 8.dp

// The room on each side of the line between a chip's two parts.
private val PartGap = 12.dp

// The card and statistics icons are drawn larger than the others: inset, they look as big.
private val LargeIconInset = 3.dp

// The rate's refresh, a tap of its own.
private val RefreshWidth = 48.dp

// The room the rate keeps above the amount panel.
private val Clearance = 16.dp
