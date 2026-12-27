package com.nivy.loans.loan

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.loans.loan.data.DisplayLoan
import com.nivy.ui.R
import com.nivy.ui.rememberScrollPositionListState
import com.nivy.wallet.ui.component.Animated
import com.nivy.wallet.ui.component.transaction.FoldingSectionHeader
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.theme.components.BarRoom
import com.nivy.wallet.ui.theme.components.EmptyState

/**
 * The loans list: the header, the tiles of what's left of the open loans and the open loans, a panel
 * with a row each; then the loans paid back, in a section that folds, unfolded while
 * [paidBackUnfolded]: a panel whose header says how many there are, and a row each. With no loans at
 * all, or none open, a message says so.
 */
@Composable
internal fun LoansOneList(
    state: LoanScreenState,
    paidBackUnfolded: Boolean,
    setPaidBackUnfolded: (Boolean) -> Unit,
    onBack: () -> Unit,
    onOpen: (DisplayLoan) -> Unit,
    onReorder: () -> Unit,
) {
    val open = state.pendingLoans
    val paidBack = state.completedLoans
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = rememberScrollPositionListState(key = "loans_lazy_column"),
        contentPadding = WindowInsets.systemBars.add(WindowInsets(bottom = BarRoom)).asPaddingValues(),
    ) {
        item(key = "header") {
            // Only the open loans are in an order of their own.
            LoansHeader(canReorder = open.size > 1, onBack = onBack, onReorder = onReorder)

            Spacer(Modifier.height(16.dp))
        }

        if (state.hasTotals()) {
            item(key = "totals") {
                LoansTotals(state = state)

                Spacer(Modifier.height(16.dp))
            }
        }

        // A loan added or paid back shows where it is at once, as before. Each list has its own keys: a loan
        // can be in both while they reload, and the same key twice closes the app.
        itemsIndexed(open, key = { _, item -> "open ${item.loan.id.value}" }) { index, loan ->
            val last = index == open.lastIndex
            LoanRow(
                modifier = Modifier.padding(bottom = if (last) 16.dp else 0.dp),
                displayLoan = loan,
                piece = PanelPiece(first = index == 0, last = last),
                onClick = { onOpen(loan) },
            )
        }

        if (open.isEmpty()) {
            item(key = "empty") {
                // None open: none at all, or every one paid back, whose section follows close under.
                val none = paidBack.isEmpty()
                EmptyState(
                    icon = R.drawable.ic_loans_l,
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
                // 24 dp under the open loans, as a section is under the panel before it.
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
                itemsIndexed(paidBack, key = { _, item -> "paid back ${item.loan.id.value}" }) { index, loan ->
                    Animated {
                        LoanRow(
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
