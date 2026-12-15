package com.nivy.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.motion.AppearRiseFraction
import com.nivy.home.usecase.Glance
import com.nivy.home.usecase.NextPayment
import com.nivy.ui.R
import com.nivy.wallet.ui.component.transaction.label
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.formatAmount
import kotlin.math.roundToInt

/** What the glance can show, most urgent first. */
internal enum class GlanceFact { Overdue, SpentToday, NextPayment }

/** The facts that apply: what's overdue, if anything; what was spent today, always; the next payment, if any. */
internal fun Glance.facts(): List<GlanceFact> = buildList {
    if (overdue > 0) add(GlanceFact.Overdue)
    add(GlanceFact.SpentToday)
    if (nextPayment != null) add(GlanceFact.NextPayment)
}

/**
 * One fact about today in place of a greeting: a small grey label over its value, and for the next
 * payment when it's due under it, all at 12 sp so that it fits beside the month. When there's more
 * than one fact, dots beside it say which one shows, and a tap shows the next: the shown one sinks
 * as it fades out, then the next rises a little as it fades in, the way screens come and go, while
 * the dots stay. [firstFact] is the one shown first, for previews and screenshots; the most urgent
 * when null.
 */
@Composable
internal fun HomeGlance(
    glance: Glance,
    hideIncome: Boolean,
    modifier: Modifier = Modifier,
    firstFact: GlanceFact? = null,
) {
    val facts = glance.facts()
    var chosen by rememberSaveable { mutableStateOf(firstFact) }
    val shown = chosen?.takeIf { it in facts } ?: facts.first()
    val place = facts.indexOf(shown)
    val placeSaid = stringResource(R.string.glance_place, place + 1, facts.size)

    Row(
        modifier = modifier
            .clickable(
                enabled = facts.size > 1,
                onClickLabel = stringResource(R.string.glance_next),
                role = Role.Button,
                interactionSource = null,
                indication = null,
            ) {
                chosen = facts[(place + 1) % facts.size]
            }
            .semantics { if (facts.size > 1) stateDescription = placeSaid },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (facts.size > 1) {
            GlanceDots(shown = place, count = facts.size)
            Spacer(Modifier.width(8.dp))
        }
        AnimatedContent(
            targetState = shown,
            transitionSpec = {
                // One after the other, so that the two facts never show over each other: the old
                // one sinks as it fades out, then the new one rises as it fades in, in 200 ms, by a
                // tenth of its height as screens move by a tenth of theirs.
                val rise = { height: Int -> (height * AppearRiseFraction).roundToInt() }
                (fadeIn(come()) + slideInVertically(come(), rise))
                    .togetherWith(fadeOut(leave()) + slideOutVertically(leave(), rise))
                    .using(SizeTransform(clip = false))
            },
            label = "glance",
        ) { fact ->
            val background = MaterialTheme.colorScheme.background
            when (fact) {
                GlanceFact.Overdue -> GlanceLine(
                    label = stringResource(R.string.overdue),
                    number = glance.overdue.toString(),
                    unit = pluralStringResource(R.plurals.glance_payments, glance.overdue),
                    // A warning: red in minimal colors too.
                    color = expenseRed(background),
                )

                GlanceFact.SpentToday -> GlanceLine(
                    label = stringResource(R.string.glance_spent_today),
                    number = formatAmount(glance.spentToday.toDouble(), glance.baseCurrency, shorten = true),
                    unit = glance.baseCurrency,
                    // Money out, in the text's color.
                    color = MaterialTheme.colorScheme.onSurface,
                )

                // Still drawn for a moment, leaving, after the payment is paid.
                GlanceFact.NextPayment -> glance.nextPayment?.let { NextPaymentLine(it, hideIncome) }
            }
        }
    }
}

/**
 * Which of the [count] facts shows: a dot each, one over the other as the facts come and go, the
 * [shown] one's filled with the accent and the others outlined, as chosen things are.
 */
@Composable
private fun GlanceDots(shown: Int, count: Int) {
    val filled = Nivy
    val outline = Gray
    Canvas(Modifier.size(width = DotSize, height = DotSize * count + DotGap * (count - 1))) {
        val dot = DotSize.toPx()
        val step = (DotSize + DotGap).toPx()
        val stroke = 1.dp.toPx()
        repeat(count) { i ->
            val center = Offset(dot / 2, i * step + dot / 2)
            if (i == shown) {
                drawCircle(filled, radius = dot / 2, center = center)
            } else {
                // Inside the dot's room, so that an outlined dot is as big as the filled one.
                drawCircle(outline, radius = (dot - stroke) / 2, center = center, style = Stroke(stroke))
            }
        }
    }
}

private val DotSize = 6.dp
private val DotGap = 4.dp

/** What the glance says of the next payment: its [name], on the label's line, and when it's [due]. */
internal data class NextPaymentText(val name: String, val due: String)

@Composable
@ReadOnlyComposable
internal fun nextPaymentText(payment: NextPayment): NextPaymentText = NextPaymentText(
    name = payment.name ?: stringResource(payment.type.label()),
    due = when (payment.daysLeft) {
        0 -> stringResource(R.string.glance_due_today)
        1 -> stringResource(R.string.glance_due_tomorrow)
        else -> pluralStringResource(R.plurals.glance_due_in_days, payment.daysLeft, payment.daysLeft)
    },
)

@Composable
private fun NextPaymentLine(payment: NextPayment, hideIncome: Boolean) {
    val background = MaterialTheme.colorScheme.background
    // Like the income card: with income hidden, an income's amount is too.
    val hidden = hideIncome && payment.type == TransactionType.INCOME
    val text = nextPaymentText(payment)
    GlanceLine(
        label = text.name,
        under = text.due,
        number = if (hidden) HiddenAmount else formatAmount(payment.amount, payment.currency, shorten = true),
        unit = if (hidden) "" else payment.currency,
        color = when (payment.type) {
            TransactionType.INCOME -> incomeGreen(background)
            TransactionType.EXPENSE, TransactionType.TRANSFER -> MaterialTheme.colorScheme.onSurface
        },
    )
}

/**
 * Like the income and expense cards: a label in regular weight and grey over the value, its
 * number bold and its currency code or unit not, and [under] it, when there's more to say, a line
 * like the label's. A name too long for the room is cut at the end of its line, so that the
 * header keeps its height; an amount too wide breaks before its code, as money is never cut.
 */
@Composable
private fun GlanceLine(
    label: String,
    number: String,
    unit: String,
    color: Color,
    under: String? = null,
) {
    Column {
        val labelStyle = MaterialTheme.typography.labelMedium.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Normal,
        )
        Text(text = label, style = labelStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(number) }
                if (unit.isNotEmpty()) append(" $unit")
            },
            style = MaterialTheme.typography.bodySmall.copy(color = color),
        )
        if (under != null) Text(text = under, style = labelStyle)
    }
}

private const val LeaveMillis = 80
private const val ComeMillis = 120

private fun <T> leave() = tween<T>(LeaveMillis, easing = FastOutSlowInEasing)

private fun <T> come() = tween<T>(ComeMillis, delayMillis = LeaveMillis, easing = FastOutSlowInEasing)
