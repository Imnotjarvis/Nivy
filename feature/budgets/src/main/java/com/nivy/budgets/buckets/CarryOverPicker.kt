package com.nivy.budgets.buckets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.shapes.PillShape
import com.nivy.ui.R
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import java.time.YearMonth
import java.util.UUID

/**
 * The month what a month doesn't spend carries over from, picked over the buckets' sheet, open while
 * [visible], a new [id] each time it opens: a year from [choices]' years, its twelve months, and Off
 * under them. It opens on [year], that of the month [picked] now or the running one's. A tap on a
 * month that can be picked, or on Off, sends it to [onPick] and closes it; [picked] is filled in the
 * app's color.
 */
@Composable
internal fun BoxWithConstraintsScope.CarryOverPicker(
    id: UUID?,
    visible: Boolean,
    choices: CarryChoices,
    picked: YearMonth?,
    dismiss: () -> Unit,
    onPick: (YearMonth?) -> Unit,
    year: Int = choices.openYear(picked),
) {
    var shownYear by remember(id) { mutableIntStateOf(year) }
    val pick: (YearMonth?) -> Unit = {
        onPick(it)
        dismiss()
    }

    NivyModal(
        id = id,
        visible = visible,
        dismiss = dismiss,
        primaryAction = {},
    ) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(stringResource(R.string.buckets_carry_over_from))
        Spacer(Modifier.height(24.dp))
        YearLine(
            year = shownYear,
            onEarlier = (shownYear - 1).takeIf { it in choices.years }?.let { { shownYear = it } },
            onLater = (shownYear + 1).takeIf { it in choices.years }?.let { { shownYear = it } },
        )
        Spacer(Modifier.height(16.dp))
        Column(
            modifier = Modifier.padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(GridGap),
        ) {
            for (row in (1..MonthsInYear).chunked(MonthsInRow)) {
                Row(horizontalArrangement = Arrangement.spacedBy(GridGap)) {
                    for (value in row) {
                        val month = YearMonth.of(shownYear, value)
                        MonthPill(
                            text = Month.fromMonthValue(value).displayName(),
                            selected = month == picked,
                            onClick = if (choices.canPick(month)) ({ pick(month) }) else null,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        OffButton(selected = picked == null) { pick(null) }
        Spacer(Modifier.height(24.dp))
    }
}

// The year shown, as the Budget tab's month header: a bordered pill, an arrow each side that moves a
// year, greyed and not tappable where there's no year further, without [onEarlier] or [onLater].
@Composable
private fun YearLine(year: Int, onEarlier: (() -> Unit)?, onLater: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .border(2.dp, MaterialTheme.colorScheme.surfaceVariant, PillShape)
            .testTag("carry_over_year"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(8.dp))
        YearArrow(onClick = onEarlier, back = true)
        Text(
            modifier = Modifier.weight(1f),
            text = year.toString(),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
        )
        YearArrow(onClick = onLater, back = false)
        Spacer(Modifier.width(8.dp))
    }
}

@Composable
private fun YearArrow(onClick: (() -> Unit)?, back: Boolean) {
    NivyIcon(
        modifier = Modifier
            .size(48.dp)
            .clip(PillShape)
            .clickable(enabled = onClick != null, role = Role.Button) { onClick?.invoke() }
            .padding(all = 8.dp)
            .rotate(if (back) -180f else 0f),
        icon = R.drawable.ic_arrow_right,
        tint = if (onClick != null) MaterialTheme.colorScheme.onSurface else Gray,
        contentDescription = stringResource(
            if (back) R.string.buckets_carry_year_earlier else R.string.buckets_carry_year_later
        ),
    )
}

// A month of the grid: the period dialog's month pill, filled in the app's color when [selected], its
// name in the text color while it can be picked; one that can't, without [onClick], has no fill and
// its name in grey.
@Composable
private fun MonthPill(text: String, selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val fill = when {
        selected -> Nivy
        onClick != null -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(PillShape)
            .background(fill, PillShape)
            .clickable(enabled = onClick != null, role = Role.Button) { onClick?.invoke() }
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            maxLines = 1,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = when {
                    // Readable on the fill, also where minimal colors turn it into the text color.
                    selected -> readableTint(fill, White)
                    onClick != null -> MaterialTheme.colorScheme.onSurface
                    else -> Gray
                },
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

// Off, under the months across their width: outlined, filled as a picked month when carrying over is off.
@Composable
private fun OffButton(selected: Boolean, onClick: () -> Unit) {
    val fill = if (selected) Nivy else MaterialTheme.colorScheme.surface
    Box(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .height(48.dp)
            .clip(PillShape)
            .border(2.dp, if (selected) Nivy else MaterialTheme.colorScheme.surfaceVariant, PillShape)
            .background(fill, PillShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .testTag("carry_over_off"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.buckets_carry_off),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = if (selected) readableTint(fill, White) else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

private val GridGap = 8.dp
private const val MonthsInYear = 12
private const val MonthsInRow = 3
