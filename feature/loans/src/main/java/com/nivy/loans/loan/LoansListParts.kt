package com.nivy.loans.loan

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.motion.appearTween
import com.nivy.ui.R
import com.nivy.wallet.ui.component.TotalTile
import com.nivy.wallet.ui.component.TotalsTiles
import com.nivy.wallet.ui.theme.components.ReorderButton

/**
 * The list's top row, as Categories' is: its title at the page text's edge and, when there's more
 * than one loan to put in order, [canReorder], the reorder button at the end.
 */
@Composable
internal fun LoansHeader(
    canReorder: Boolean,
    onReorder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        // As tall with the button as without it, so what's under it stays put.
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = HeaderHeight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(24.dp))

        Text(
            modifier = Modifier.weight(1f),
            text = stringResource(R.string.loans),
            style = MaterialTheme.typography.headlineSmall.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold
            )
        )

        if (canReorder) {
            ReorderButton(onClick = onReorder)
        }

        Spacer(Modifier.width(24.dp))
    }
}

// The reorder button's height, its 32 dp icon and 8 dp around it: the row's with it.
private val HeaderHeight = 48.dp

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

/**
 * [content], fading in as its item is added, fading out as it's removed and sliding to its new place
 * when what's above it changes, as Planned payments' rows do.
 */
@Composable
internal fun LazyItemScope.Animated(content: @Composable () -> Unit) {
    Column(
        Modifier.animateItem(fadeInSpec = appearTween(), placementSpec = appearTween(), fadeOutSpec = appearTween())
    ) {
        content()
    }
}

// Under the list's end, room for the bottom bar, its fade, its buttons and the room under them, so
// the last of the list scrolls clear of it.
internal val BarRoom = 96.dp
