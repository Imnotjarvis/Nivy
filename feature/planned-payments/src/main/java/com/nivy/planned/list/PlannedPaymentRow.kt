package com.nivy.planned.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.design.system.colors.categoryColor
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.tinted
import com.nivy.design.system.colors.upcomingOrange
import com.nivy.domain.usecase.planned.monthlyAmount
import com.nivy.navigation.TransactionsScreen
import com.nivy.navigation.navigation
import com.nivy.planned.edit.everyPlural
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.ui.component.EndsLine
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.SignedAmount
import com.nivy.wallet.ui.component.transaction.TransferAccounts
import com.nivy.wallet.ui.component.transaction.chipHeight
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.components.getCustomIconIdS
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountKind
import com.nivy.wallet.utils.keptAmount
import com.nivy.wallet.utils.unbroken
import kotlinx.collections.immutable.ImmutableList
import java.time.Instant

/**
 * A planned payment as a row of its section's panel, as [piece] places it, laid out as a
 * transaction's row is: its title, two lines at most, with its signed amount at the end, green for
 * money in and otherwise in the text's color; under them, when it's due ([DateNotes]); then its
 * chips. Without a title, its chips take the title's place. The row is the tap target: it opens the
 * plan, unless its account is gone.
 */
@Composable
internal fun PlannedPaymentRow(
    baseCurrency: String,
    categories: ImmutableList<Category>,
    accounts: ImmutableList<Account>,
    plan: ListedPlan,
    piece: PanelPiece,
    onClick: (PlannedPaymentRule) -> Unit,
) {
    val plannedPayment = plan.rule
    val account = accounts.find { it.id == plannedPayment.account }
    val currency = account?.asset?.code ?: baseCurrency
    val title = plannedPayment.title?.value
    val chips = @Composable { chipsModifier: Modifier ->
        PlannedPaymentChips(
            modifier = chipsModifier,
            plannedPayment = plannedPayment,
            categories = categories,
            accounts = accounts,
        )
    }
    Column(
        modifier = Modifier
            .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
            .clickable {
                if (account != null) {
                    onClick(plannedPayment)
                }
            }
            .testTag("planned_payment_row")
            .padding(horizontal = RowSide)
            .padding(
                top = if (piece.first) PanelEdge else RowEdge,
                bottom = if (piece.last) PanelEdge else RowEdge
            )
    ) {
        // Where a word at the start has no room beside the amount, the amount goes under, still at the end.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (title == null) {
                chips(Modifier.weight(1f))
            } else {
                Text(
                    modifier = Modifier.weight(1f),
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Beside chips, in the middle of their first line; beside a title, on its first line.
            Box(
                modifier = Modifier.heightIn(min = if (title == null) chipHeight() else 0.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                SignedAmount(
                    type = plannedPayment.type,
                    amount = plannedPayment.amount.value,
                    currency = currency,
                    // Money in green, as read on the panel; money out and a transfer, money that
                    // only moves, in the text's color.
                    color = if (plannedPayment.type == TransactionType.INCOME) {
                        incomeGreen(MaterialTheme.colorScheme.surfaceVariant)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }

        DateNotes(plan, currency)

        if (title != null) {
            Spacer(Modifier.height(8.dp))
            chips(Modifier)
        }
    }
}

/**
 * Under the title, or the chips in its place, a line each: a payment whose day has passed, neither
 * paid nor skipped, in red ("Overdue since Nov 3"); when the plan is due next, in orange, and how
 * often in grey ("Next on Nov 27, every month"), with what it comes to a month at the line's end
 * where that isn't its amount ("40.52 EUR a month"); and, for one that ends, its last day, in grey.
 * A one-time plan has one line, "Planned for Dec 12" until that day has passed.
 */
@Composable
private fun DateNotes(plan: ListedPlan, currency: String) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val style = MaterialTheme.typography.labelMedium.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Normal
    )
    val (next, overdueSince) = plan.dates

    if (overdueSince != null) {
        DateNote(
            text = stringResource(R.string.plan_overdue_since, overdueSince.dateText()),
            style = style.copy(color = expenseRed(panel))
        )
    }

    val interval = plan.rule.interval
    if (interval != null) {
        Spacer(Modifier.height(NotesApart))
        RepeatsLine(
            next = next,
            interval = interval,
            aMonth = plan.rule.monthlyAmount().takeIf { interval.type != IntervalType.MONTH || interval.n.value != 1 },
            currency = currency,
            kind = plan.rule.type.amountKind,
            style = style,
        )
        plan.rule.endDate?.let {
            DateNote(text = stringResource(R.string.ends_date, it.dateText()), style = style)
        }
    } else if (overdueSince == null) {
        DateNote(
            text = stringResource(R.string.planned_for_date, (next ?: plan.rule.startDate).dateText()),
            style = if (next != null) style.copy(color = upcomingOrange(panel)) else style
        )
    }
}

@Composable
private fun DateNote(text: String, style: TextStyle) {
    Spacer(Modifier.height(NotesApart))
    Text(text = text, style = style)
}

// "Next on Nov 27, every month", the date in orange, or how often alone with nothing left to pay; at
// the end [aMonth], what the plan comes to a month, or under it where the two don't fit side by side. It
// hides by the plan's [kind], as its amount does.
@Composable
private fun RepeatsLine(
    next: Instant?,
    interval: PlannedPaymentInterval,
    aMonth: Double?,
    currency: String,
    kind: AmountKind,
    style: TextStyle,
) {
    val orange = upcomingOrange(MaterialTheme.colorScheme.surfaceVariant)
    val nextOn = next?.let { stringResource(R.string.plan_next_on, it.dateText()) }
    val every = pluralStringResource(everyPlural(interval.type), interval.n.value, interval.n.value).unbroken()
    val repeats = @Composable {
        Text(
            text = buildAnnotatedString {
                if (nextOn == null) {
                    append(every)
                } else {
                    withStyle(SpanStyle(color = orange)) { append(nextOn) }
                    append(", ")
                    append(every.replaceFirstChar { it.lowercaseChar() })
                }
            },
            style = style
        )
    }
    if (aMonth == null) {
        repeats()
    } else {
        EndsLine(
            start = repeats,
            end = { Text(stringResource(R.string.buckets_a_month, keptAmount(aMonth, currency, kind)), style = style) },
            linesApart = NotesApart,
        )
    }
}

// "Nov 27", or "Jan 1, 2027" in another year, as Upcoming says it, never on two lines.
@Composable
@ReadOnlyComposable
private fun Instant.dateText(): String = with(LocalTimeFormatter.current) {
    formatLocal(TimeFormatter.Style.DateOnly(includeWeekDay = false)).unbroken()
}

/**
 * The plan's chips, 8 dp apart on as many lines as they take, as a transaction row's: its
 * category's, a tint of its color, and its account's, or a transfer's two accounts. A chip opens
 * its category's or its account's transactions; a deleted account's says so, and opens nothing.
 */
@Composable
private fun PlannedPaymentChips(
    plannedPayment: PlannedPaymentRule,
    categories: ImmutableList<Category>,
    accounts: ImmutableList<Account>,
    modifier: Modifier = Modifier,
) {
    val nav = navigation()

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val category =
            plannedPayment.category?.let { targetId -> categories.find { it.id == targetId } }
        if (category != null) {
            // A light tint of the category's color, its name and icon in a deeper shade of it.
            val tinted = categoryColor(category.color.value).tinted(MaterialTheme.colorScheme.surfaceVariant)
            NivyButton(
                iconTint = tinted.content,
                iconStart = getCustomIconIdS(
                    category.icon?.id,
                    R.drawable.ic_custom_category_s
                ),
                pickedIcon = true,
                text = category.name.value,
                backgroundColor = tinted.fill,
                textStyle = MaterialTheme.typography.labelMedium.copy(
                    color = tinted.content,
                    fontWeight = FontWeight.ExtraBold
                ),
                padding = 8.dp,
                iconEdgePadding = 8.dp,
                // As much room after the text as before the icon's drawing.
                textEdgePadding = 14.dp,
                shape = MaterialTheme.shapes.large
            ) {
                nav.navigateTo(
                    TransactionsScreen(
                        accountId = null,
                        categoryId = category.id.value
                    )
                )
            }
        }

        val account = accounts.find { it.id == plannedPayment.account }
        if (plannedPayment.type == TransactionType.TRANSFER) {
            // Both its accounts, as a transfer's row shows them.
            TransferAccounts(
                account = account,
                toAccount = accounts.find { it.id == plannedPayment.toAccount },
                accountColors = false,
            )
        } else {
            NivyButton(
                backgroundColor = MaterialTheme.colorScheme.surface,
                text = account?.name?.value ?: stringResource(R.string.deleted),
                iconTint = MaterialTheme.colorScheme.onSurface,
                iconStart = getCustomIconIdS(account?.icon?.id, R.drawable.ic_custom_account_s),
                pickedIcon = true,
                textStyle = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold
                ),
                padding = 8.dp,
                iconEdgePadding = 8.dp,
                // As much room after the text as before the icon's drawing.
                textEdgePadding = 14.dp,
                shape = MaterialTheme.shapes.large
            ) {
                account?.let {
                    nav.navigateTo(
                        TransactionsScreen(
                            accountId = account.id.value,
                            categoryId = null
                        )
                    )
                }
            }
        }
    }
}

// As a transaction's row: its content 16 dp in from the panel's sides, 12 dp from the next row's
// and 16 dp from the panel's own ends.
private val RowSide = 16.dp
private val RowEdge = 12.dp
private val PanelEdge = 16.dp

// Between the lines under a title.
private val NotesApart = 4.dp
