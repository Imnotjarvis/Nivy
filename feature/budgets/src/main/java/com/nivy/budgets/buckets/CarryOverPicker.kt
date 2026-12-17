package com.nivy.budgets.buckets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.design.system.shapes.PillShape
import com.nivy.ui.R
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.pointLabel
import com.nivy.wallet.ui.theme.components.NivyIcon
import java.time.YearMonth

/**
 * The month what a month doesn't spend carries over from, picked in place, under the buckets'
 * sheet's Carry over line: the [year] shown, one of [choices]' years, which its arrows change
 * through [onYear], its twelve months, and Off under them on a line of its own. A tap on a month
 * that can be picked, or on Off, sends it to [onPick]; [picked] is filled in the app's color. On a
 * year other than the one it opens on for [picked], a grey line under the year says what's picked;
 * on a year with months still to come, a grey line under the months says they can't be picked.
 */
@Composable
internal fun CarryOverPicker(
    choices: CarryChoices,
    picked: YearMonth?,
    year: Int,
    onYear: (Int) -> Unit,
    onPick: (YearMonth?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.testTag("carry_over_picker")) {
        Spacer(Modifier.height(16.dp))
        YearLine(
            year = year,
            onEarlier = (year - 1).takeIf { it in choices.years }?.let { { onYear(it) } },
            onLater = (year + 1).takeIf { it in choices.years }?.let { { onYear(it) } },
        )
        AnimatedVisibility(visible = year != choices.openYear(picked), enter = openInPlace(), exit = closeInPlace()) {
            PickerNote(pickedText(picked), top = 8.dp)
        }
        Spacer(Modifier.height(16.dp))
        MonthGrid(year = year, choices = choices, picked = picked, onPick = onPick)
        AnimatedVisibility(visible = choices.hasMonthsToCome(year), enter = openInPlace(), exit = closeInPlace()) {
            PickerNote(stringResource(R.string.buckets_carry_months_to_come), top = 12.dp)
        }
        Spacer(Modifier.height(16.dp))
        OffButton(selected = picked == null) { onPick(null) }
    }
}

/** What's picked, said while the picker shows another year: "Carrying over from November 2025", or that it's off. */
@Composable
@ReadOnlyComposable
internal fun pickedText(picked: YearMonth?): String = if (picked != null) {
    stringResource(
        R.string.buckets_carrying_over_from,
        "${Month.fromMonthValue(picked.monthValue).displayName()} ${picked.year}",
    )
} else {
    stringResource(R.string.buckets_carrying_over_off)
}

// A grey line of the picker's, [top] under what's over it, at the sheet's text edge.
@Composable
private fun PickerNote(text: String, top: Dp) {
    Column {
        Spacer(Modifier.height(top))
        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(color = Gray),
        )
    }
}

// The year's months, three a line, 8 dp apart, each by its whole name; where a whole name doesn't
// fit its pill with room on each side, as on a narrow phone, every month by its short name, "Sep",
// so that none is cut and the grid reads alike. TalkBack still says each whole.
@Composable
private fun MonthGrid(year: Int, choices: CarryChoices, picked: YearMonth?, onPick: (YearMonth) -> Unit) {
    val style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer()
    val names = (1..MonthsInYear).map { Month.fromMonthValue(it).displayName() }
    val shortNames = (1..MonthsInYear).map {
        pointLabel(YearMonth.of(year, it).atDay(1), ChartStep.Month, spansYears = false)
    }
    BoxWithConstraints(modifier = Modifier.padding(horizontal = 24.dp)) {
        val pill = (maxWidth - GridGap * (MonthsInRow - 1)) / MonthsInRow
        val room = with(LocalDensity.current) { (pill - NameRoom * 2).roundToPx() }
        val short = remember(names, style, room) {
            names.any { measurer.measure(it, style, maxLines = 1).size.width > room }
        }
        Column(verticalArrangement = Arrangement.spacedBy(GridGap)) {
            for (row in (1..MonthsInYear).chunked(MonthsInRow)) {
                Row(horizontalArrangement = Arrangement.spacedBy(GridGap)) {
                    for (value in row) {
                        val month = YearMonth.of(year, value)
                        MonthPill(
                            text = if (short) shortNames[value - 1] else names[value - 1],
                            description = names[value - 1].takeIf { short },
                            selected = month == picked,
                            onClick = if (choices.canPick(month)) ({ onPick(month) }) else null,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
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

// A month of the grid, or Off: picked, filled with the accent, its name readable on it, without a
// tick, as a month's name fills its pill; one that can be picked outlined in grey, its name in the
// text color; one that can't, without [onClick], neither filled nor outlined, its name in grey. A
// short name is read as the whole one, [description].
@Composable
private fun MonthPill(
    text: String,
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val frame = when {
        selected -> Modifier.background(Nivy, PillShape)
        onClick != null -> Modifier.border(1.dp, Gray, PillShape)
        else -> Modifier
    }
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(PillShape)
            .then(frame)
            .clickable(enabled = onClick != null, role = Role.Button) { onClick?.invoke() }
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            modifier = if (description != null) Modifier.semantics { contentDescription = description } else Modifier,
            text = text,
            maxLines = 1,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = when {
                    // Readable on the accent, also where minimal colors turn it into the text color.
                    selected -> readableTint(Nivy, White)
                    onClick != null -> MaterialTheme.colorScheme.onSurface
                    else -> Gray
                },
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

// Off, under the months across their width: as a month, filled with the accent when carrying over is off.
@Composable
private fun OffButton(selected: Boolean, onClick: () -> Unit) {
    MonthPill(
        text = stringResource(R.string.buckets_carry_off),
        selected = selected,
        onClick = onClick,
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .testTag("carry_over_off"),
    )
}

private val GridGap = 8.dp
private const val MonthsInYear = 12
private const val MonthsInRow = 3

// The least room on each side of a month's whole name in its pill; less, and the grid goes short.
private val NameRoom = 12.dp
