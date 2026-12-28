package com.nivy.transactions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.ui.R
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.utils.amountAndCode
import java.util.UUID

/**
 * The [nextDays] of the page's account, [accountId], under its header, on the list's surface,
 * whose corners start over the header's [itemColor]; none without them. An account's own item:
 * one's list, left open, doesn't open on another's page.
 */
internal fun LazyListScope.nextDaysItem(
    nextDays: NextDays?,
    accountId: UUID?,
    itemColor: Color,
    onFoldingChange: (Boolean) -> Unit,
) {
    if (nextDays == null) return
    item(key = "next_days_$accountId") {
        Box {
            RoundedTopJoin(itemColor)
            NextDaysPanel(
                nextDays = nextDays,
                modifier = Modifier.padding(top = 16.dp),
                onFoldingChange = onFoldingChange,
            )
        }
    }
}

/**
 * An account's next 30 days, under its balance: a strip of the days, red where the balance closes
 * below zero, if that shows ([showsBelowZero]), what that comes to in a few lines, and the list of
 * what's scheduled, which opens under them. A finger held on the strip reads a day. The list starts
 * folded and stays as it's left while the page is shown. [onFoldingChange] as [ChartPanel]'s.
 */
@Composable
internal fun NextDaysPanel(
    nextDays: NextDays,
    modifier: Modifier = Modifier,
    onFoldingChange: (Boolean) -> Unit = {},
) {
    // What a finger holds, forgotten with the days.
    var held by remember(nextDays) { mutableStateOf<Int?>(null) }
    var open by rememberSaveable { mutableStateOf(false) }
    NextDaysPanel(
        nextDays = nextDays,
        held = held,
        onHold = { held = it },
        open = open,
        onOpenChange = { open = it },
        modifier = modifier,
        onFoldingChange = onFoldingChange,
    )
}

/**
 * The panel with the day [held], by its place from today, or none, and its list [open] or folded:
 * [onHold] is told the day a finger holds on the strip, and null once it lets go; [onOpenChange],
 * that the list is to open or fold.
 */
@Composable
internal fun NextDaysPanel(
    nextDays: NextDays,
    held: Int?,
    onHold: (Int?) -> Unit,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onFoldingChange: (Boolean) -> Unit = {},
) {
    val red = expenseRed(MaterialTheme.colorScheme.surfaceVariant)
    val ahead = remember(nextDays) { daysAhead(nextDays) }
    val holding = held?.takeIf { it in nextDays.closes.indices }
    ChartPanel(
        modifier = modifier.testTag("next_days"),
        title = stringResource(R.string.account_next_days),
        legend = {
            if (holding != null) {
                HeldReading(heldReading(nextDays, holding))
            } else if (nextDays.closes.any(::showsBelowZero)) {
                Text(
                    text = stringResource(R.string.account_next_days_below_zero),
                    maxLines = 1,
                    style = MaterialTheme.typography.labelMedium.copy(color = red, fontWeight = FontWeight.ExtraBold),
                )
            }
        },
        // Laid out for the longest of the readings, so that a finger along the strip never moves it.
        widestLegend = {
            HeldReading(nextDays.closes.indices.map { heldReading(nextDays, it) }.maxBy { it.length })
        },
    ) {
        DayStrip(ahead, holding, onHold)
        StripLabels(ahead)
        Spacer(Modifier.height(12.dp))
        NextDaysNotes(daysNotes(ahead))
        Spacer(Modifier.height(12.dp))
        ScheduledFold(nextDays, open, onOpenChange, onFoldingChange)
    }
}

// What's read of the day [held]: its date and its close.
@Composable
@ReadOnlyComposable
private fun heldReading(nextDays: NextDays, held: Int): String = stringResource(
    R.string.chart_reading,
    dayLabel(nextDays.day(held)),
    amountAndCode(nextDays.closes[held], nextDays.currency),
)

// A held day's [reading], in the legend's place, as the Balance tab reads a held point.
@Composable
private fun HeldReading(reading: String) {
    Text(
        text = reading,
        style = MaterialTheme.typography.labelMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
        ),
    )
}

/**
 * "See what's scheduled", the app's arrow at its end turning up while the list is [open]; a tap
 * tells [onOpenChange]. The list opens and folds in place under it, as a panel's fold does,
 * telling [onFoldingChange] while it moves.
 */
@Composable
private fun ScheduledFold(
    nextDays: NextDays,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onFoldingChange: (Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val rotation by animateFloatAsState(targetValue = if (open) OpenRotation else 0f, animationSpec = appearTween())
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource, indication = null, role = Role.Button) { onOpenChange(!open) }
            .padding(horizontal = 8.dp)
            .testTag("next_days_see_scheduled"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            modifier = Modifier.weight(1f),
            text = stringResource(R.string.account_next_days_see_scheduled),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            ),
        )
        NivyIcon(modifier = Modifier.rotate(rotation), icon = R.drawable.ic_expandarrow)
    }
    // Open or folded at once as the panel first shows; a tap opens or folds it softly.
    val fold = remember { MutableTransitionState(open) }
    fold.targetState = open
    val folding = !fold.isIdle
    val currentOnFoldingChange by rememberUpdatedState(onFoldingChange)
    // A list that leaves mid-fold isn't folding anymore.
    DisposableEffect(folding) {
        currentOnFoldingChange(folding)
        onDispose { currentOnFoldingChange(false) }
    }
    AnimatedVisibility(visibleState = fold, enter = openInPlace(), exit = closeInPlace()) {
        ScheduledDays(nextDays, Modifier.padding(top = ListGap))
    }
}

private const val OpenRotation = -180f
private val ListGap = 16.dp
