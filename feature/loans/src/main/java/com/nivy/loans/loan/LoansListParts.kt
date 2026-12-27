package com.nivy.loans.loan

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nivy.ui.R
import com.nivy.wallet.ui.component.TotalTile
import com.nivy.wallet.ui.component.TotalsTiles
import com.nivy.wallet.ui.theme.components.PageHeader
import com.nivy.wallet.ui.theme.components.ReorderButton
import com.nivy.wallet.utils.AmountKind

/** The page's header: when there's more than one loan to put in order, [canReorder], with the reorder button. */
@Composable
internal fun LoansHeader(
    canReorder: Boolean,
    onBack: () -> Unit,
    onReorder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PageHeader(title = stringResource(R.string.loans), modifier = modifier, onBack = onBack) {
        if (canReorder) {
            ReorderButton(onClick = onReorder)
        }
    }
}

/**
 * What's left of the open loans, in the base currency, as Home's tiles: "You owe" for the loans
 * borrowed and "You're owed" for those lent, each with how many it counts. A side with none open is
 * left out; with neither, there are no tiles.
 */
@Composable
internal fun LoansTotals(state: LoanScreenState, modifier: Modifier = Modifier) {
    val tiles = buildList {
        if (state.oweCount > 0) {
            add(
                TotalTile(
                    label = stringResource(R.string.loans_you_owe),
                    total = state.totalOwe,
                    currency = state.baseCurrency,
                    count = loansCount(state.oweCount),
                    kind = AmountKind.Balance,
                )
            )
        }
        if (state.owedCount > 0) {
            add(
                TotalTile(
                    label = stringResource(R.string.loans_you_are_owed),
                    total = state.totalOwed,
                    currency = state.baseCurrency,
                    count = loansCount(state.owedCount),
                    kind = AmountKind.Balance,
                )
            )
        }
    }
    TotalsTiles(
        modifier = modifier,
        tiles = tiles,
        tileColor = MaterialTheme.colorScheme.surfaceVariant,
    )
}

/** Whether [LoansTotals] shows any tile. */
internal fun LoanScreenState.hasTotals(): Boolean = oweCount > 0 || owedCount > 0

// "2 loans".
@Composable
@ReadOnlyComposable
internal fun loansCount(count: Int): String = pluralStringResource(R.plurals.loans_count, count, count)
