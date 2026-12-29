package com.nivy.importdata.csvimport.flow

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.importdata.cashew.LeftOut
import com.nivy.importdata.cashew.LeftOut.Reason
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.ui.component.GreyText
import com.nivy.wallet.ui.component.PanelSectionTitle
import com.nivy.wallet.ui.component.RowName
import com.nivy.wallet.ui.component.ShowAllChip
import com.nivy.wallet.ui.component.panel
import com.nivy.wallet.ui.component.shownOf
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.utils.unbroken

/**
 * What of Cashew's stayed out, then what came over without a part of it: each reason with what it's
 * about under it, a line each. A reason with many shows them all once it's in [whole].
 */
internal fun LazyListScope.cashewLeftOut(
    leftOut: List<LeftOut>,
    whole: Set<Reason>,
    onShowAll: (Reason) -> Unit,
) {
    val (inPart, out) = leftOut.partition { it.reason in InPart }
    reasons(R.string.import_left_out, out, whole, onShowAll)
    reasons(R.string.import_in_part, inPart, whole, onShowAll)
}

// Budgets that came over without these limits, and loans' payments counted as they are.
private val InPart = setOf(Reason.CategoryLimits, Reason.LoanPaymentWithoutRate)

private fun LazyListScope.reasons(
    @StringRes title: Int,
    leftOut: List<LeftOut>,
    whole: Set<Reason>,
    onShowAll: (Reason) -> Unit,
) {
    if (leftOut.isEmpty()) return
    item { PanelSectionTitle(stringResource(title)) }
    panel(leftOut.flatMap { linesOf(it, whole = it.reason in whole) }) { line, piece ->
        Box(
            modifier = Modifier
                .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 16.dp)
                .padding(bottom = if (piece.last) 16.dp else 0.dp),
        ) {
            when (line) {
                is Line.Why -> RowName(stringResource(line.reason.text()), Modifier.padding(top = 16.dp))
                is Line.About -> GreyText(line.item.text(), Modifier.padding(top = 4.dp))
                is Line.More -> ShowAllChip(line.count, Modifier.padding(top = 12.dp), onPanel = true) {
                    onShowAll(line.reason)
                }
            }
        }
    }
}

/** A line of a panel of reasons, each an item of the page's list, as a reason can have thousands. */
internal sealed interface Line {
    data class Why(val reason: Reason) : Line
    data class About(val item: LeftOut.Item) : Line

    /** The chip that shows all [count] of the [reason]'s. */
    data class More(val reason: Reason, val count: Int) : Line
}

/** A reason's lines: why, what it's about, the first ones or, [whole], all of it, and the chip for the rest. */
internal fun linesOf(leftOut: LeftOut, whole: Boolean): List<Line> = buildList {
    val (reason, items) = leftOut
    add(Line.Why(reason))
    val shown = shownOf(items, whole)
    shown.mapTo(this) { Line.About(it) }
    if (shown.size < items.size) add(Line.More(reason, items.size))
}

/** A name, with its day when it has one: "Free coffee, Mar 8, 2026". */
@Composable
@ReadOnlyComposable
private fun LeftOut.Item.text(): String {
    val day = date?.let {
        with(LocalTimeFormatter.current) {
            it.atStartOfDay().format(TimeFormatter.Style.DateOnly(includeWeekDay = false, withYear = true)).unbroken()
        }
    }
    return listOfNotNull(name.takeIf { it.isNotBlank() }, day).joinToString()
}

@StringRes
private fun Reason.text(): Int = when (this) {
    Reason.NoAmount -> R.string.cashew_no_amount
    Reason.NotPaid -> R.string.cashew_not_paid
    Reason.NoAccount -> R.string.cashew_no_account
    Reason.CantRepeat -> R.string.cashew_cant_repeat
    Reason.Budget -> R.string.cashew_budget
    Reason.CategoryLimits -> R.string.cashew_category_limits
    Reason.BudgetWithoutRate -> R.string.cashew_budget_without_rate
    Reason.LoanPaymentWithoutRate -> R.string.cashew_loan_payment_without_rate
    Reason.InNivyAlready -> R.string.cashew_in_nivy_already
}
