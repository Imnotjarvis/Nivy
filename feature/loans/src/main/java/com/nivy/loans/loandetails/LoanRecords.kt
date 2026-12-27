package com.nivy.loans.loandetails

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivy.base.model.LoanRecordType
import com.nivy.base.model.LoanType
import com.nivy.data.model.Account
import com.nivy.data.model.Loan
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.loans.loan.data.DisplayLoanRecord
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.TimeFormatter
import com.nivy.wallet.humanReadableType
import com.nivy.wallet.ui.component.GroupTitle
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountAndCode

/**
 * The loan's payments under "Payments", as rows of one panel, newest first, and the loan's start
 * as its last row. With none yet, a grey note over the start says what to add.
 * @param loanAccount the loan's own account, which the start's money went into or came from.
 */
internal fun LazyListScope.loanRecords(
    loan: Loan,
    displayLoanRecords: List<DisplayLoanRecord>,
    loanCurrency: String,
    loanAccount: Account?,
    onClick: (DisplayLoanRecord) -> Unit
) {
    item(key = "payments_title") {
        GroupTitle(text = stringResource(R.string.loan_payments))
    }

    if (displayLoanRecords.isEmpty()) {
        item(key = "no_payments") {
            Text(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 16.dp),
                text = stringResource(
                    if (loan.type == LoanType.BORROW) {
                        R.string.loan_no_payments_borrowed
                    } else {
                        R.string.loan_no_payments_lent
                    }
                ),
                style = greyLine()
            )
        }
    }

    itemsIndexed(items = displayLoanRecords, key = { _, item -> item.loanRecord.id.value }) { index, record ->
        LoanRecordRow(
            loan = loan,
            record = record,
            piece = PanelPiece(first = index == 0, last = false),
        ) {
            onClick(record)
        }
    }

    item(key = "start") {
        StartRow(
            loan = loan,
            currency = loanCurrency,
            account = loanAccount,
            piece = PanelPiece(first = displayLoanRecords.isEmpty(), last = true),
        )
    }
}

/**
 * A payment as a row of the panel, laid out as a transaction's: what it did, by the loan's type and
 * its own, with its amount at the end, in the text's color and with no sign, the money having gone
 * the way the title says; an amount in another currency has what it counts as in the loan's under
 * it. Then grey lines: its date, the account the money came from or went into, and its note. The
 * row opens the payment.
 */
@Composable
private fun LoanRecordRow(
    loan: Loan,
    record: DisplayLoanRecord,
    piece: PanelPiece,
    onClick: () -> Unit
) {
    val loanRecord = record.loanRecord
    val converted = loanRecord.convertedAmount?.value
        ?.takeIf { record.loanRecordCurrencyCode != record.loanCurrencyCode }
    val kind = paymentKind(loan.type, loanRecord.type)
    PanelRow(
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("loan_record_item"),
        piece = piece,
        title = stringResource(recordTitle(loan.type, loanRecord.type, loanRecord.interest)),
        amount = amountAndCode(loanRecord.amount.value, record.loanRecordCurrencyCode, kind),
        convertedAmount = converted?.let {
            stringResource(R.string.loan_counts_as, amountAndCode(it, record.loanCurrencyCode, kind))
        },
        date = with(LocalTimeFormatter.current) {
            loanRecord.dateTime.formatLocal(TimeFormatter.Style.DateOnly(includeWeekDay = true))
        },
        account = record.account?.let {
            stringResource(
                if (moneyLeaves(loan.type, loanRecord.type)) R.string.loan_from_account else R.string.loan_into_account,
                it.name.value
            )
        },
        note = loanRecord.note?.value,
    )
}

/**
 * The loan's start as the panel's last row, laid out as a payment's: "Borrowed" or "Lent", the
 * loan's amount, its date, the account the money went into or came from, and its note. It opens
 * nothing: the loan is changed in Edit.
 */
@Composable
private fun StartRow(
    loan: Loan,
    currency: String,
    account: Account?,
    piece: PanelPiece,
) {
    PanelRow(
        modifier = Modifier.testTag("loan_start"),
        piece = piece,
        title = loan.humanReadableType(),
        amount = amountAndCode(loan.amount.value, currency),
        convertedAmount = null,
        date = loan.dateTime?.let {
            with(LocalTimeFormatter.current) { it.format(TimeFormatter.Style.DateOnly(includeWeekDay = true)) }
        },
        account = account?.let {
            stringResource(
                if (loan.type == LoanType.BORROW) R.string.loan_into_account else R.string.loan_from_account,
                it.name.value
            )
        },
        note = loan.note?.value,
    )
}

// A row of the payments' panel: [title] and [amount] on its first line, [convertedAmount] in grey
// under the amount, and a grey line each for its [date], its [account] and its [note].
@Composable
private fun PanelRow(
    piece: PanelPiece,
    title: String,
    amount: String,
    convertedAmount: String?,
    date: String?,
    account: String?,
    note: String?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = Modifier
            .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
            .then(modifier)
            .padding(horizontal = 16.dp)
            .padding(
                top = if (piece.first) PanelEdge else RowEdge,
                bottom = if (piece.last) PanelEdge else RowEdge
            )
    ) {
        Row(verticalAlignment = Alignment.Top) {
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

            Spacer(Modifier.width(12.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = amount,
                    style = MaterialTheme.typography.numberBodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End
                    )
                )

                if (convertedAmount != null) {
                    Text(
                        text = convertedAmount,
                        style = greyLine().copy(textAlign = TextAlign.End)
                    )
                }
            }
        }

        listOfNotNull(date, account).forEach {
            Spacer(Modifier.height(4.dp))
            Text(text = it, style = greyLine())
        }

        if (note != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = note,
                style = greyLine(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
@ReadOnlyComposable
private fun greyLine(): TextStyle = MaterialTheme.typography.labelMedium.copy(
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    fontWeight = FontWeight.Normal
)

/**
 * What a payment did, by the loan's [loanType] and its own [recordType]: on a loan borrowed, a
 * decrease is "Paid back" and an increase "Borrowed more"; on one lent, "Got back" and "Lent more".
 * Interest is "Interest".
 */
@StringRes
internal fun recordTitle(loanType: LoanType, recordType: LoanRecordType, interest: Boolean): Int = when {
    interest -> R.string.interest
    loanType == LoanType.BORROW && recordType == LoanRecordType.DECREASE -> R.string.loan_record_paid_back
    loanType == LoanType.BORROW -> R.string.loan_record_borrowed_more
    recordType == LoanRecordType.DECREASE -> R.string.loan_record_got_back
    else -> R.string.loan_record_lent_more
}

/**
 * Whether the money of a payment of [recordType] on a loan of [loanType] left the account, "From
 * Bank": paying back what was borrowed, and lending more; otherwise it came in, "Into Bank".
 */
internal fun moneyLeaves(loanType: LoanType, recordType: LoanRecordType): Boolean =
    (loanType == LoanType.BORROW) == (recordType == LoanRecordType.DECREASE)

/**
 * What the amount of a payment of [recordType] on a loan of [loanType] is, to hide it by: spending where its
 * [money leaves][moneyLeaves], otherwise income.
 */
internal fun paymentKind(loanType: LoanType, recordType: LoanRecordType): AmountKind =
    if (moneyLeaves(loanType, recordType)) AmountKind.Spending else AmountKind.Income

// A row's room over and under it: 16 dp at the panel's ends, 12 dp between rows.
private val PanelEdge = 16.dp
private val RowEdge = 12.dp
