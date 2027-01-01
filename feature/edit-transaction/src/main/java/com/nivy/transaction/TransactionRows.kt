package com.nivy.transaction

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nivy.base.model.TransactionType
import com.nivy.ui.R
import com.nivy.ui.time.LocalDateTimePicker
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.ui.component.dayName
import com.nivy.wallet.ui.edit.core.AmountTyping
import com.nivy.wallet.ui.edit.core.CategoryRow
import com.nivy.wallet.ui.edit.core.EditorChipsRow
import com.nivy.wallet.ui.edit.core.EditorFold
import com.nivy.wallet.ui.edit.core.EditorRow
import com.nivy.wallet.ui.edit.core.EditorSwitchRow
import com.nivy.wallet.ui.edit.core.PanelChip
import com.nivy.wallet.ui.edit.core.PayWithRow
import com.nivy.wallet.ui.edit.core.RowIcon
import com.nivy.wallet.ui.edit.core.ToAccountRow
import kotlinx.collections.immutable.ImmutableList
import java.time.Instant
import java.time.LocalDateTime

/**
 * What the transaction has besides its amount, title and description, each on a row of its own, always in
 * this order; what depends on the kind it is comes and goes in place. A tap on any of them closes the
 * number keys first ([typing]).
 */
@Composable
internal fun TransactionRows(
    state: EditTransactionViewState,
    typing: AmountTyping,
    open: OpenModals,
    onEvent: (EditTransactionViewEvent) -> Unit,
) {
    PayWithRow(
        type = state.transactionType,
        account = state.account,
        creditCard = state.creditCard,
        charge = state.charge,
        loaded = state.loaded,
        onClick = typing.closing { open.payWith = true },
    )

    EditorFold(value = Unit.takeIf { state.transactionType == TransactionType.TRANSFER }, loaded = state.loaded) {
        ToAccountRow(account = state.toAccount, onClick = typing.closing { open.toAccount = true })
    }

    EditorFold(value = state.rateLabel(), loaded = state.loaded) { rate ->
        EditorRow(
            name = stringResource(R.string.rate),
            value = rate,
            onClick = typing.closing { open.exchangeRate = true },
        ) {
            RowIcon(R.drawable.ic_currency)
        }
    }

    EditorFold(value = state.displayLoanHelper.loanName, loaded = state.loaded) { loan ->
        EditorRow(name = stringResource(R.string.loan), value = loan) {
            RowIcon(R.drawable.home_more_menu_loans)
        }
    }

    CategoryRow(category = state.category, onClick = typing.closing { open.chooseCategory = true })

    EditorFold(value = state.dueDate, loaded = state.loaded) { dueDate ->
        PlannedForRow(dueDate, typing) { onEvent(EditTransactionViewEvent.OnDueDateChanged(it)) }
    }

    // When it was made, unless it's a payment to come; a new one's is now until it's saved.
    val timeProvider = LocalTimeProvider.current
    EditorFold(value = Unit.takeIf { state.showsDate }, loaded = state.loaded) {
        DateRow(made = { state.dateTime ?: timeProvider.utcNow() }, typing) {
            onEvent(EditTransactionViewEvent.OnDateTimeChanged(it))
        }
    }

    TagsRow(names = state.tagNames, onClick = typing.closing { open.tags = true })

    EditorSwitchRow(
        name = stringResource(R.string.leave_out_of_statistics),
        on = state.leftOut,
        onChange = {
            typing.close()
            onEvent(EditTransactionViewEvent.OnLeftOutChanged(it))
        },
    ) {
        RowIcon(R.drawable.home_more_menu_reports)
    }
}

/** A planned payment's due date; a tap picks another day, at noon. */
@Composable
private fun PlannedForRow(dueDate: Instant, typing: AmountTyping, onChange: (LocalDateTime) -> Unit) {
    val dateTimePicker = LocalDateTimePicker.current
    val day = with(LocalTimeConverter.current) { dueDate.toLocalDate() }
    EditorRow(
        name = stringResource(R.string.planned_for),
        value = dayName(day),
        onClick = typing.closing {
            dateTimePicker.pickDate(initialDate = day) { onChange(it.atTime(12, 0)) }
        },
    ) {
        RowIcon(R.drawable.ic_planned_payments)
    }
}

/** The day and the time it was [made], each changed with a tap of its own, which keeps the other. */
@Composable
private fun DateRow(made: () -> Instant, typing: AmountTyping, onChange: (LocalDateTime) -> Unit) {
    val dateTimePicker = LocalDateTimePicker.current
    val timeConverter = LocalTimeConverter.current
    val dateTime = { with(timeConverter) { made().toLocalDateTime() } }
    val shown = dateTime()
    EditorChipsRow(
        name = stringResource(R.string.date),
        icon = { RowIcon(R.drawable.ic_calendar) },
    ) {
        PanelChip(
            text = dayName(shown.toLocalDate()),
            onClick = typing.closing {
                dateTimePicker.pickDate(initialDate = dateTime().toLocalDate()) { onChange(dateTime().with(it)) }
            },
        )
        PanelChip(
            text = with(LocalTimeFormatter.current) { shown.toLocalTime().format() },
            onClick = typing.closing {
                dateTimePicker.pickTime(initialTime = dateTime().toLocalTime()) { onChange(dateTime().with(it)) }
            },
        )
    }
}

@Composable
private fun TagsRow(names: ImmutableList<String>, onClick: () -> Unit) {
    EditorRow(
        name = stringResource(R.string.tags),
        value = if (names.isEmpty()) stringResource(R.string.add) else names.joinToString(),
        offers = names.isEmpty(),
        onClick = onClick,
    ) {
        RowIcon(R.drawable.ic_label_hashtag)
    }
}
