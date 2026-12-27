package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Transaction
import com.nivy.data.model.getFromValue
import com.nivy.data.model.getTransactionType
import com.nivy.domain.Undoable
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.domain.pure.transaction.amountKind
import com.nivy.wallet.ui.component.transaction.label
import com.nivy.wallet.ui.theme.components.BottomBarMessage
import com.nivy.wallet.ui.theme.components.PageFoot
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.amountKind
import com.nivy.wallet.utils.unbroken
import kotlinx.collections.immutable.ImmutableList
import java.time.Instant

/**
 * What was just [done], with Undo, over the page while it can be taken back; null hides it. A
 * transaction goes by its title, or else its category's name, found in [categories]. It stands over what the
 * page has at its [foot], if it has something there.
 */
@Composable
fun BoxWithConstraintsScope.UndoMessage(
    done: Undoable?,
    categories: ImmutableList<Category>,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
    foot: PageFoot? = null,
) {
    val text = done?.text(categories)
    // Always there, hidden while there's nothing to take back, so that it fades in; it reads as
    // it did while it fades out.
    var shown by remember { mutableStateOf(text) }
    if (text != null) shown = text
    BottomBarMessage(
        modifier = modifier,
        visible = text != null,
        text = shown.orEmpty(),
        action = stringResource(R.string.undo),
        onAction = onUndo,
        foot = foot,
    )
}

@Composable
@ReadOnlyComposable
private fun Undoable.text(categories: List<Category>): String = when (this) {
    is Undoable.QuickAdded -> stringResource(
        R.string.quick_add_added,
        transaction.nameOrType(categories),
        transaction.amount(),
    )
    is Undoable.AddedAutomatically -> transactions.singleOrNull()?.let {
        stringResource(R.string.automatic_payment_added, it.nameOrType(categories), it.amount())
    } ?: pluralStringResource(R.plurals.automatic_payments_added, transactions.size, transactions.size)
    is Undoable.Paid -> transaction.paid(categories)
    is Undoable.Skipped -> transactions.singleOrNull()?.let {
        stringResource(R.string.undo_skipped, it.nameAndAmount(categories))
    } ?: pluralStringResource(R.plurals.undo_skipped_several, transactions.size, transactions.size)
    is Undoable.DeletedTransaction ->
        stringResource(R.string.undo_deleted, transaction.nameAndAmount(categories))
    is Undoable.DeletedPlannedPayment -> {
        val name = rule.title?.value ?: categories.nameOf(rule.category)
        val amount = currency?.let { amountAndCode(rule.amount.value, it.code, rule.type.amountKind) }
        stringResource(
            R.string.undo_deleted_planned_payment,
            listOfNotNull(name, amount).joinToString().ifEmpty { stringResource(rule.type.label()) },
        )
    }
    is Undoable.DeletedQuickAdd -> stringResource(
        R.string.undo_deleted_quick_add,
        quickAdd.title?.value ?: categories.nameOf(quickAdd.category) ?: stringResource(quickAdd.type.label()),
    )
    is Undoable.DeletedBudget -> stringResource(R.string.undo_deleted_budget, budget.name.value)
    is Undoable.DeletedLoanPayment -> stringResource(
        R.string.undo_deleted_loan_payment,
        record.dateTime.day(),
        amountAndCode(record.amount.value, currency.code, kind),
    )
    is Undoable.DeletedSimulation -> stringResource(R.string.undo_deleted_simulation, simulation.name.value)
    is Undoable.DeletedSimulationItem -> stringResource(R.string.undo_deleted, item.title.value)
    is Undoable.DeletedAccountValue -> stringResource(
        R.string.undo_deleted_value,
        value.time.day(),
        amountAndCode(value.total, currency.code),
    )
    Undoable.ClearedChat -> stringResource(R.string.undo_cleared_chat)
}

// The verb of the button that paid it, and, when it counts on another day than today, that day.
@Composable
@ReadOnlyComposable
private fun Transaction.paid(categories: List<Category>): String {
    val paid = stringResource(
        when (getTransactionType()) {
            TransactionType.INCOME -> R.string.undo_received
            TransactionType.EXPENSE -> R.string.undo_paid
            TransactionType.TRANSFER -> R.string.undo_transferred
        },
        nameAndAmount(categories),
    )
    val day = with(LocalTimeConverter.current) { time.toLocalDate() }
    if (day == LocalTimeProvider.current.localDateNow()) return paid
    return stringResource(R.string.undo_on_day, paid, time.day())
}

// "Nov 1", kept on one line.
@Composable
@ReadOnlyComposable
private fun Instant.day(): String = with(LocalTimeFormatter.current) {
    formatLocal(TimeFormatter.Style.DateOnly(includeWeekDay = false))
}.unbroken()

// Its amount alone when it has no name.
private fun Transaction.nameAndAmount(categories: List<Category>): String =
    name(categories)?.let { "$it, ${amount()}" } ?: amount()

@Composable
@ReadOnlyComposable
private fun Transaction.nameOrType(categories: List<Category>): String =
    name(categories) ?: stringResource(getTransactionType().label())

private fun Transaction.name(categories: List<Category>): String? =
    title?.value ?: categories.nameOf(category)

private fun List<Category>.nameOf(id: CategoryId?): String? = find { it.id == id }?.name?.value

private fun Transaction.amount(): String =
    getFromValue().let { amountAndCode(it.amount.value, it.asset.code, amountKind) }
