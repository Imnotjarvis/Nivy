package com.nivy.loans.loan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.loans.loan.data.DisplayLoan
import com.nivy.ui.R
import com.nivy.ui.rememberScrollPositionListState
import com.nivy.wallet.humanReadableType
import com.nivy.wallet.ui.component.transaction.FoldingSectionHeader
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.ui.theme.components.EmptyState
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.getDefaultFIATCurrency

/**
 * The loans list: the header, the tiles of what's left of the open loans and the open loans' cards;
 * then the loans paid back, in a section that folds, unfolded while [paidBackUnfolded]: a panel
 * whose header says how many there are, and a row each. With no loans at all, or none open, a
 * message says so.
 */
@Composable
internal fun LoansOneList(
    state: LoanScreenState,
    paidBackUnfolded: Boolean,
    setPaidBackUnfolded: (Boolean) -> Unit,
    onOpen: (DisplayLoan) -> Unit,
    onReorder: () -> Unit,
) {
    val open = state.pendingLoans
    val paidBack = state.completedLoans
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        state = rememberScrollPositionListState(key = "loans_lazy_column"),
        contentPadding = PaddingValues(bottom = BarRoom),
    ) {
        item(key = "header") {
            Spacer(Modifier.height(32.dp))

            // Only the open loans are in an order of their own.
            LoansHeader(canReorder = open.size > 1, onReorder = onReorder)

            Spacer(Modifier.height(16.dp))
        }

        if (state.hasTotals()) {
            item(key = "totals") {
                LoansTotals(state = state)

                Spacer(Modifier.height(16.dp))
            }
        }

        // A loan added or paid back shows where it is at once, as before.
        items(open, key = { it.loan.id.value }) { loan ->
            Column {
                LoanCard(displayLoan = loan, onClick = { onOpen(loan) })

                Spacer(Modifier.height(16.dp))
            }
        }

        if (open.isEmpty()) {
            item(key = "empty") {
                // None open: none at all, or every one paid back, whose section follows close under.
                val none = paidBack.isEmpty()
                EmptyState(
                    icon = R.drawable.ic_custom_loan_l,
                    title = stringResource(if (none) R.string.no_loans else R.string.all_loans_paid_back),
                    text = stringResource(
                        if (none) R.string.no_loans_description else R.string.all_loans_paid_back_description
                    ),
                    spaceBelow = if (none) 96.dp else 32.dp,
                )
            }
        }

        if (paidBack.isNotEmpty()) {
            item(key = "paid_back_header") {
                // 24 dp under the cards, as a section is under the panel before it.
                Spacer(Modifier.height(8.dp))

                FoldingSectionHeader(
                    expanded = paidBackUnfolded,
                    title = stringResource(R.string.loans_paid_back),
                    titleColor = MaterialTheme.colorScheme.onSurface,
                    setExpanded = setPaidBackUnfolded,
                ) {
                    Spacer(Modifier.height(4.dp))

                    Text(
                        text = loansCount(paidBack.size),
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Normal
                        )
                    )
                }
            }

            // Unfolded, the rows fade in, as Planned payments' do; folded, they fade out.
            if (paidBackUnfolded) {
                itemsIndexed(paidBack, key = { _, item -> item.loan.id.value }) { index, loan ->
                    Animated {
                        PaidBackRow(
                            displayLoan = loan,
                            piece = PanelPiece(first = false, last = index == paidBack.lastIndex),
                            onClick = { onOpen(loan) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * A loan paid back, as a row of its section's panel, 48 dp tall at least: its name, in bold, over its
 * type in grey, and at the end what it came to. The row opens the loan.
 */
@Composable
private fun PaidBackRow(
    displayLoan: DisplayLoan,
    piece: PanelPiece,
    onClick: () -> Unit,
) {
    val loan = displayLoan.loan
    Row(
        modifier = Modifier
            .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .testTag("loan_paid_back_row")
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = if (piece.last) 16.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = loan.name.value,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(4.dp))

            Text(
                text = loan.humanReadableType(),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Normal
                )
            )
        }

        Spacer(Modifier.width(12.dp))

        Text(
            text = amountAndCode(
                displayLoan.loanTotalAmount,
                displayLoan.currencyCode ?: getDefaultFIATCurrency().currencyCode
            ),
            style = MaterialTheme.typography.numberBodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End
            )
        )
    }
}
