package com.nivy.reports

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.design.utils.clickableNoIndication
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.ui.R
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.edit.core.ChipFrame
import com.nivy.wallet.ui.edit.core.ChipIcon
import com.nivy.wallet.ui.edit.core.ChipLine
import com.nivy.wallet.ui.edit.core.ChipPart
import com.nivy.wallet.ui.edit.core.ChipStyle
import com.nivy.wallet.ui.edit.core.EditorChip
import com.nivy.wallet.ui.theme.components.CircleButton
import com.nivy.wallet.ui.theme.components.ListItem
import com.nivy.wallet.ui.theme.components.ListItemFlowRow
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.ui.theme.components.SectionTitle
import com.nivy.wallet.ui.theme.modal.formAmountAndCode

// The filter sheet's sections of values, and the pieces every section is made of.

/** Between the sheet's sections, which stand apart by room alone, with no line between them. */
internal val SectionsApart = 32.dp

/**
 * The line under a section's title: grey for context and counts, or, where it says what Apply
 * waits for ([needed]), in the text's color.
 */
internal data class SectionNote(val text: String, val needed: Boolean = false)

/**
 * A section's title at the sheet's edge with its [note] 4 dp under it, and the section's [action]
 * at the row's end, a pill, where it has one: the row is 48 dp tall at least then, and the pill
 * stands centered beside the title and its note.
 */
@Composable
internal fun SectionHeading(
    title: String,
    note: SectionNote?,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (action != null) 48.dp else 0.dp)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            SectionTitle(text = title)

            if (note != null) {
                Spacer(Modifier.height(4.dp))

                Text(
                    text = note.text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = if (note.needed) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = FontWeight.Normal
                    )
                )
            }
        }

        if (action != null) {
            Spacer(Modifier.width(16.dp))

            action()
        }
    }
}

/** An outlined pill with words alone, 40 dp tall, as the pie chart's "Show all" is. */
@Composable
internal fun Pill(text: String, onClick: () -> Unit) {
    NivyOutlinedButton(
        text = text,
        iconStart = null,
        minHeight = 40.dp,
        padding = 8.dp,
        onClick = onClick,
    )
}

/** The types the report keeps, as chips; none chosen, the filter can't apply. */
@Composable
internal fun TypeSection(
    filter: ReportFilter,
    onSetFilter: (ReportFilter) -> Unit,
) {
    SectionHeading(
        title = stringResource(R.string.report_filter_type),
        note = if (filter.trnTypes.isEmpty()) {
            SectionNote(stringResource(R.string.report_filter_pick_at_least_one), needed = true)
        } else {
            null
        },
    )

    Spacer(Modifier.height(16.dp))

    ListItemFlowRow {
        TransactionType.entries.forEach { type ->
            ListItem(
                icon = when (type) {
                    TransactionType.INCOME -> R.drawable.ic_income
                    TransactionType.EXPENSE -> R.drawable.ic_expense
                    TransactionType.TRANSFER -> R.drawable.ic_transfer
                },
                text = when (type) {
                    TransactionType.INCOME -> stringResource(R.string.income)
                    TransactionType.EXPENSE -> stringResource(R.string.expenses)
                    TransactionType.TRANSFER -> stringResource(R.string.report_filter_transfers)
                },
                selected = type in filter.trnTypes,
            ) { selected ->
                // Kept in the app's order, so a filter with every type is the one a new filter starts as.
                val types = if (selected) filter.trnTypes - type else filter.trnTypes + type
                onSetFilter(filter.copy(trnTypes = TransactionType.entries.filter { it in types }))
            }
        }
    }
}

/**
 * The period, as the dialogs' dates are: in words on one line, and at the row's end the round
 * button that opens the picker, as a tap anywhere on the row does. None yet, the row says so in grey.
 */
@Composable
internal fun PeriodSection(
    period: TimePeriod?,
    onChoosePeriod: () -> Unit,
) {
    SectionHeading(
        title = stringResource(R.string.report_filter_period),
        note = if (period == null) {
            SectionNote(stringResource(R.string.report_filter_pick_a_period), needed = true)
        } else {
            null
        },
    )

    Spacer(Modifier.height(16.dp))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickableNoIndication(rememberInteractionSource(), onChoosePeriod),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(24.dp))

        Text(
            modifier = Modifier.weight(1f),
            text = period?.let { periodInWords(it) } ?: stringResource(R.string.report_filter_no_period),
            style = MaterialTheme.typography.titleLarge.copy(
                color = if (period != null) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                fontWeight = FontWeight.Normal
            )
        )

        Spacer(Modifier.width(24.dp))

        // The neutral round button, as the dialogs' dates have it.
        CircleButton(
            modifier = Modifier.size(48.dp),
            icon = R.drawable.ic_calendar,
            contentDescription = stringResource(R.string.report_filter_choose_period),
            onClick = onChoosePeriod,
        )

        Spacer(Modifier.width(24.dp))
    }
}

/**
 * The amounts the report keeps, both ends included: the minimum's chip, then the maximum's. A bound
 * not set is an offer to set it; set, a tap changes it and its × takes it away. A minimum over the
 * maximum keeps the filter from applying, and the line under the title says why. While the app hides
 * its amounts, a bound typed here shows, and one of [opened], the filter the sheet opened with, doesn't.
 */
@Composable
internal fun AmountSection(
    baseCurrency: String,
    filter: ReportFilter,
    opened: ReportFilter?,
    onEditMinimum: () -> Unit,
    onEditMaximum: () -> Unit,
    onSetFilter: (ReportFilter) -> Unit,
) {
    val min = filter.minAmount
    val max = filter.maxAmount
    SectionHeading(
        title = stringResource(R.string.report_filter_amount),
        note = when {
            min == null && max == null -> SectionNote(stringResource(R.string.report_filter_any_amount))
            min != null && max != null && min > max -> SectionNote(
                text = stringResource(R.string.report_filter_minimum_above_maximum),
                needed = true,
            )

            else -> null
        },
    )

    Spacer(Modifier.height(16.dp))

    ListItemFlowRow {
        AmountBound(
            amount = min,
            saved = opened?.minAmount,
            baseCurrency = baseCurrency,
            offer = stringResource(R.string.report_filter_minimum),
            setText = R.string.report_filter_at_least,
            removeLabel = stringResource(R.string.report_filter_remove_minimum),
            onEdit = onEditMinimum,
            onRemove = { onSetFilter(filter.copy(minAmount = null)) },
        )

        AmountBound(
            amount = max,
            saved = opened?.maxAmount,
            baseCurrency = baseCurrency,
            offer = stringResource(R.string.report_filter_maximum),
            setText = R.string.report_filter_at_most,
            removeLabel = stringResource(R.string.report_filter_remove_maximum),
            onEdit = onEditMaximum,
            onRemove = { onSetFilter(filter.copy(maxAmount = null)) },
        )
    }
}

// A bound of the amount: the offer to set it, or, set, a chip of two parts, as the editor's are:
// the amount, a tap that changes it, then the × that takes it away. The [saved] one is hidden while the
// app hides its amounts.
@Composable
private fun AmountBound(
    amount: Double?,
    saved: Double?,
    baseCurrency: String,
    offer: String,
    @StringRes setText: Int,
    removeLabel: String,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    if (amount == null) {
        EditorChip(text = offer, icon = R.drawable.ic_plus, set = false, onClick = onEdit)
    } else {
        ChipFrame(filled = true) {
            ChipPart(
                modifier = Modifier.clickable(onClick = onEdit),
                text = stringResource(setText, formAmountAndCode(amount, saved, baseCurrency)),
                icon = null,
                style = ChipStyle.Numbers,
                end = PartGap,
            )
            ChipLine()
            RemovePart(label = removeLabel, onRemove = onRemove)
        }
    }
}

/**
 * The keywords a transaction's title or note must have, and those it mustn't: a group each, every
 * word with a × that takes it out, and after them the offer to add one.
 */
@Composable
internal fun KeywordsSection(
    filter: ReportFilter,
    onAddWith: () -> Unit,
    onAddWithout: () -> Unit,
    onSetFilter: (ReportFilter) -> Unit,
) {
    SectionHeading(
        title = stringResource(R.string.report_filter_keywords),
        note = SectionNote(stringResource(R.string.report_filter_keywords_where)),
    )

    Spacer(Modifier.height(16.dp))

    ChipGroup(
        label = stringResource(R.string.report_filter_with),
        items = filter.includeKeywords,
        name = { it },
        offer = stringResource(R.string.report_filter_add_keyword),
        onAdd = onAddWith,
        onRemove = { word -> onSetFilter(filter.copy(includeKeywords = filter.includeKeywords - word)) },
    )

    Spacer(Modifier.height(16.dp))

    ChipGroup(
        label = stringResource(R.string.report_filter_without),
        items = filter.excludeKeywords,
        name = { it },
        offer = stringResource(R.string.report_filter_add_keyword),
        onAdd = onAddWithout,
        onRemove = { word -> onSetFilter(filter.copy(excludeKeywords = filter.excludeKeywords - word)) },
    )
}

/**
 * A group of a section: its grey [label] at the sheet's edge, then its [items] as filled chips,
 * each by its [name] and with a × that takes it out, and after the last one the [offer] to add one.
 */
@Composable
internal fun <T> ChipGroup(
    label: String,
    items: List<T>,
    name: (T) -> String,
    offer: String,
    onAdd: () -> Unit,
    onRemove: (T) -> Unit,
) {
    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = label,
        style = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Normal
        )
    )

    Spacer(Modifier.height(8.dp))

    ListItemFlowRow {
        items.forEach { item ->
            key(item) {
                val itemName = name(item)
                RemovableChip(
                    text = itemName,
                    removeLabel = stringResource(R.string.report_filter_remove, itemName),
                    onRemove = { onRemove(item) },
                )
            }
        }

        EditorChip(text = offer, icon = R.drawable.ic_plus, set = false, onClick = onAdd)
    }
}

// Something the filter has, filled: the word itself isn't a tap, its × is.
@Composable
private fun RemovableChip(text: String, removeLabel: String, onRemove: () -> Unit) {
    ChipFrame(filled = true) {
        ChipPart(text = text, icon = null, style = ChipStyle.Set, end = 0.dp)
        RemovePart(label = removeLabel, onRemove = onRemove)
    }
}

// A chip's ×, a tap of its own across 48 dp, in the text's color.
@Composable
private fun RemovePart(label: String, onRemove: () -> Unit) {
    Box(
        modifier = Modifier
            .width(RemoveWidth)
            .fillMaxHeight()
            .clickable(onClick = onRemove),
        contentAlignment = Alignment.Center,
    ) {
        ChipIcon(icon = R.drawable.ic_dismiss, contentDescription = label)
    }
}

// The room on each side of the line between a chip's two parts, as the editor's chips have it.
private val PartGap = 12.dp

// A chip's ×, as wide as a tap.
private val RemoveWidth = 48.dp
