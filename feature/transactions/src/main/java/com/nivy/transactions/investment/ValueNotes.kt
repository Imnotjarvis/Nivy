package com.nivy.transactions.investment

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.base.time.localDate
import com.nivy.design.system.colors.expenseRed
import com.nivy.transactions.hidesInvested
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.utils.keptAmount
import com.nivy.wallet.utils.showsAsZero
import com.nivy.wallet.utils.unbroken
import java.time.Instant
import kotlin.math.abs

/** What's said under an investment's graph, a line each: the [finding], in red for a [loss], and [more], in grey. */
@Immutable
internal data class ValueNotes(val finding: String?, val loss: Boolean, val more: List<String>)

/** The [notes] under an investment's graph; nothing, nor any room, without one. */
@Composable
internal fun ValueNotes(notes: ValueNotes, modifier: Modifier = Modifier) {
    if (notes.finding == null && notes.more.isEmpty()) return
    Column(modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        notes.finding?.let { finding ->
            val color = with(MaterialTheme.colorScheme) { if (notes.loss) expenseRed(surfaceVariant) else onSurface }
            PanelNote(finding, color = color)
        }
        notes.more.forEach { ContextNote(it) }
    }
}

/**
 * What the graph of a range [shown] comes to, its amounts in [currency], and why a part of its line is dotted. While
 * only some amounts are hidden, a gain would tell them: it's left out.
 */
@Composable
@ReadOnlyComposable
internal fun valueNotes(shown: RangeShown, currency: String): ValueNotes {
    val notes = when (val finding = shown.finding) {
        is ValueFinding.TooFew -> tooFew(finding)
        is ValueFinding.Yearly -> yearly(finding)
        is ValueFinding.Gained -> gained(finding, currency)
    }.takeUnless { hidesInvested() && shown.finding !is ValueFinding.TooFew }
    val dotted = if (shown.graph?.dotted == true) stringResource(R.string.value_dotted) else null
    return ValueNotes(
        finding = notes?.finding,
        loss = notes?.loss == true,
        more = notes?.more.orEmpty() + listOfNotNull(dotted),
    )
}

@Composable
@ReadOnlyComposable
private fun tooFew(finding: ValueFinding.TooFew) = ValueNotes(
    finding = stringResource(if (finding.updates == 0) R.string.value_no_updates else R.string.value_one_update),
    loss = false,
    more = listOf(stringResource(R.string.value_two_updates_needed)),
)

@Composable
@ReadOnlyComposable
private fun yearly(finding: ValueFinding.Yearly): ValueNotes {
    val asOf = dateOf(finding.asOf)
    return ValueNotes(
        finding = when {
            finding.percent > 0 -> stringResource(
                if (finding.lost) R.string.value_yearly_loss else R.string.value_yearly_return,
                finding.percent,
                asOf,
            )
            finding.lost -> stringResource(R.string.value_yearly_loss_least, asOf)
            else -> stringResource(R.string.value_yearly_return_least, asOf)
        },
        loss = finding.lost,
        more = listOf(stringResource(R.string.value_yearly_how)),
    )
}

@Composable
@ReadOnlyComposable
private fun gained(finding: ValueFinding.Gained, currency: String): ValueNotes {
    val shownIn = NivyCurrency.fromCode(currency)
    val lost = finding.lost && !finding.amount.showsAsZero(shownIn)
    val amount = keptAmount(abs(finding.amount), currency)
    val since = dateOf(finding.since)
    val until = finding.until?.let { dateOf(it) }
    val invested = when {
        finding.invested.showsAsZero(shownIn) -> null
        finding.invested > 0 && until == null -> R.string.value_invested_since
        finding.invested > 0 -> R.string.value_invested_between
        until == null -> R.string.value_taken_out_since
        else -> R.string.value_taken_out_between
    }
    return ValueNotes(
        finding = if (until == null) {
            stringResource(if (lost) R.string.value_lost_since else R.string.value_gained_since, amount, since)
        } else {
            val between = if (lost) R.string.value_lost_between else R.string.value_gained_between
            stringResource(between, amount, since, until)
        },
        loss = lost,
        more = listOfNotNull(invested?.let { stringResource(it, keptAmount(abs(finding.invested), currency)) }),
    )
}

// A date in a sentence, kept on one line.
@Composable
@ReadOnlyComposable
private fun dateOf(time: Instant): String = dayLabel(time.localDate(LocalTimeConverter.current)).unbroken()
