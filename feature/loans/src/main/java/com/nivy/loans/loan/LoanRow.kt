package com.nivy.loans.loan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivy.base.model.LoanRecordType
import com.nivy.data.model.Loan
import com.nivy.design.system.colors.tinted
import com.nivy.design.system.colors.toComposeColor
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.loans.loan.data.DisplayLoan
import com.nivy.loans.loandetails.paymentKind
import com.nivy.ui.R
import com.nivy.wallet.humanReadableType
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.ui.theme.components.ItemIconSDefaultIcon
import com.nivy.wallet.ui.theme.components.ProgressBar
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format
import com.nivy.wallet.utils.keptAmount

/**
 * A loan as a row of its panel, [piece]: its icon on a light tint of its color, as a compact
 * transaction's is, its name over its type, and at the end what's left of it or, paid back, what it
 * came to. An open one has its bar of what's paid back under its name, clear of the icon, and a grey
 * line saying how much of how much. The whole row opens the loan. Of its amounts, what's left is a
 * balance, what's paid back is a payment's, and what it came to tells both, so it hides with any;
 * the bar, which would tell one from the other, goes while only some are hidden.
 */
@Composable
internal fun LoanRow(
    displayLoan: DisplayLoan,
    piece: PanelPiece,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val open = !displayLoan.paidOff
    val currency = displayLoan.currencyCode
    val total = displayLoan.loanTotalAmount
    Row(
        modifier = modifier
            .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(if (open) "loan_item" else "loan_paid_back_row")
            .padding(horizontal = 16.dp)
            .padding(top = if (piece.first) 16.dp else 12.dp, bottom = if (piece.last) 16.dp else 12.dp),
        verticalAlignment = if (open) Alignment.Top else Alignment.CenterVertically,
    ) {
        LoanIcon(displayLoan.loan)

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            NameAndAmount(
                name = { NameAndType(displayLoan.loan) },
                amount = {
                    Text(
                        text = if (open) {
                            amountAndCode(total - displayLoan.amountPaid, currency, AmountKind.Balance)
                        } else {
                            amountAndCode(total, currency)
                        },
                        style = MaterialTheme.typography.numberBodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                },
                word = { if (open) GreyLine(stringResource(R.string.loan_left)) },
            )

            if (open) {
                if (!AmountPrivacy.hidesHint(AmountKind.Mixed)) {
                    Spacer(Modifier.height(12.dp))

                    ProgressBar(percent = displayLoan.percentPaid)
                }

                Spacer(Modifier.height(8.dp))

                val paidKind = paymentKind(displayLoan.loan.type, LoanRecordType.DECREASE)
                GreyLine(
                    stringResource(
                        R.string.loan_paid_back_of,
                        displayLoan.amountPaid.format(currency, paidKind),
                        keptAmount(total, currency),
                    )
                )
            }
        }
    }
}

// The loan's icon in a deeper shade of its color, on a light tint of it.
@Composable
private fun LoanIcon(loan: Loan) {
    val tinted = loan.color.value.toComposeColor().tinted(MaterialTheme.colorScheme.surfaceVariant)
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(PillShape)
            .background(tinted.fill),
        contentAlignment = Alignment.Center,
    ) {
        ItemIconSDefaultIcon(
            iconName = loan.icon?.id,
            defaultIcon = R.drawable.ic_custom_loan_s,
            tint = tinted.content,
        )
    }
}

@Composable
private fun NameAndType(loan: Loan) {
    Column {
        Text(
            text = loan.name.value,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            ),
        )

        GreyLine(loan.humanReadableType())
    }
}

/**
 * A loan's [name] and type, with its [amount] at the end and, under that, the [word] that says what
 * it is; without one, the amount is centered beside them. The amount is never cut: the name wraps to
 * leave it its room and, where one of its words is too wide for that, as in large text on a narrow
 * phone, the amount goes under the name, its word after it.
 */
@Composable
private fun NameAndAmount(
    name: @Composable () -> Unit,
    amount: @Composable () -> Unit,
    word: @Composable () -> Unit,
) {
    Layout(contents = listOf(name, amount, word)) { (names, amounts, words), constraints ->
        val width = constraints.maxWidth
        val gap = 8.dp.roundToPx()
        val whole = Constraints(maxWidth = width)
        val figure = amounts.single().measure(whole)
        val said = words.singleOrNull()?.measure(whole)
        val end = maxOf(figure.width, said?.width ?: 0)
        if (names.single().minIntrinsicWidth(Constraints.Infinity) + gap + end <= width) {
            val start = names.single().measure(Constraints(maxWidth = width - gap - end))
            val height = maxOf(start.height, figure.height + (said?.height ?: 0))
            val top = if (said == null) (height - figure.height) / 2 else 0
            layout(width, height) {
                start.placeRelative(0, 0)
                figure.placeRelative(width - figure.width, top)
                said?.placeRelative(width - said.width, top + figure.height)
            }
        } else {
            val start = names.single().measure(whole)
            val top = start.height + 4.dp.roundToPx()
            // On the amount's baseline, or under it where the line has no room for both.
            val after = said != null && figure.width + gap + said.width <= width
            val saidTop = when {
                said == null -> top
                after -> top + figure[FirstBaseline] - said[FirstBaseline]
                else -> top + figure.height
            }
            layout(width, maxOf(top + figure.height, saidTop + (said?.height ?: 0))) {
                start.placeRelative(0, 0)
                figure.placeRelative(0, top)
                said?.placeRelative(if (after) figure.width + gap else 0, saidTop)
            }
        }
    }
}

@Composable
private fun GreyLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Normal,
        ),
    )
}
