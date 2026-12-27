package com.nivy.wallet.ui.component

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.HalfCent
import com.nivy.wallet.utils.amountAndCode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** A line saying how much a statistic leaves out: its [text], a string with the [amount] in it. */
@Immutable
data class LeftOutLine(@StringRes val text: Int, val amount: Double) {
    /** What the [amount] is: money in, or money out as any other line's. */
    val kind: AmountKind
        get() = if (text == R.string.left_out_income_amount) AmountKind.Income else AmountKind.Spending
}

/**
 * The lines saying what these figures leave out of a statistic: the [spending], the [income], the
 * [bills], what was [invested] and what was [withdrawn] from investments it would count, those asked
 * for, in that order. An amount that would read as 0.00 isn't said.
 */
fun LeftOut.lines(
    spending: Boolean = false,
    income: Boolean = false,
    bills: Boolean = false,
    invested: Boolean = false,
    withdrawn: Boolean = false,
): ImmutableList<LeftOutLine> = listOfNotNull(
    LeftOutLine(R.string.left_out_amount, this.spending).takeIf { spending },
    LeftOutLine(R.string.left_out_income_amount, this.income).takeIf { income },
    LeftOutLine(R.string.left_out_bills_amount, this.bills).takeIf { bills },
    LeftOutLine(R.string.left_out_invested_amount, this.invested).takeIf { invested },
    LeftOutLine(R.string.left_out_withdrawn_amount, this.withdrawn).takeIf { withdrawn },
).filter { it.amount >= HalfCent }.toImmutableList()

/**
 * A quiet grey line under the figures it concerns for each of [lines], the amounts in [currency],
 * the base one: nothing when nothing was left out. Each hides by its own kind, or by the page's [kind]
 * where all that's on it is of one.
 */
@Composable
fun LeftOutNote(
    lines: ImmutableList<LeftOutLine>,
    currency: String,
    modifier: Modifier = Modifier,
    kind: AmountKind? = null,
) {
    if (lines.isEmpty()) return
    Column(modifier) {
        lines.forEachIndexed { index, line ->
            if (index > 0) Spacer(Modifier.height(4.dp))
            val amount = amountAndCode(line.amount, currency, kind ?: line.kind)
            PanelNote(text = stringResource(line.text, amount), color = Gray)
        }
    }
}
