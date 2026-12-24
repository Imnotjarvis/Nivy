package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.SoftOutline
import com.nivy.design.system.shapes.outline
import com.nivy.ui.R
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.pointLabel
import java.time.YearMonth

/**
 * The app's one way to pick a month, across a dialog: the [year] shown, which its arrows change
 * through [onYear], within [years], over its twelve months, all in sight. The [picked] month is
 * filled with the accent, a tap on another sends it to [onPick], and one [canPick] turns down is
 * greyed. [underYear] goes between the two, as a line that says what's picked in another year does.
 */
@Composable
fun MonthPicker(
    year: Int,
    picked: YearMonth?,
    onYear: (Int) -> Unit,
    onPick: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    years: IntRange = AnyYear,
    canPick: (YearMonth) -> Boolean = { true },
    underYear: @Composable () -> Unit = {},
) {
    Column(modifier) {
        YearLine(
            year = year,
            onEarlier = (year - 1).takeIf { it in years }?.let { { onYear(it) } },
            onLater = (year + 1).takeIf { it in years }?.let { { onYear(it) } },
        )
        underYear()
        Spacer(Modifier.height(16.dp))
        MonthGrid(year = year, picked = picked, canPick = canPick, onPick = onPick)
    }
}

// The year's months, three a line, each by its whole name; where a whole name doesn't fit its pill,
// as on a narrow phone, every month by its short name, "Sep", so that none is cut and the grid reads
// alike. TalkBack still says each whole.
@Composable
private fun MonthGrid(year: Int, picked: YearMonth?, canPick: (YearMonth) -> Boolean, onPick: (YearMonth) -> Unit) {
    val names = Months.map { Month.fromMonthValue(it).displayName() }
    val widest = widestPill(names)
    BoxWithConstraints(Modifier.padding(horizontal = 24.dp)) {
        val short = widest > pillWidth(maxWidth, inRow = MonthsInRow)
        PillRows(places = Months, inRow = MonthsInRow) { value, pill ->
            val month = YearMonth.of(year, value)
            val name = names[value - 1]
            ChoicePill(
                modifier = pill,
                text = if (short) pointLabel(month.atDay(1), ChartStep.Month, spansYears = false) else name,
                description = name.takeIf { short },
                selected = month == picked,
                onClick = if (canPick(month)) ({ onPick(month) }) else null,
            )
        }
    }
}

// The year shown, as the month bar: an arrow each side that moves a year, greyed and not tappable
// where there's no year further, without [onEarlier] or [onLater].
@Composable
private fun YearLine(year: Int, onEarlier: (() -> Unit)?, onLater: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .outline(SoftOutline, PillShape),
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
        size = IconSize.Large,
        tint = if (onClick != null) MaterialTheme.colorScheme.onSurface else Gray,
        contentDescription = stringResource(if (back) R.string.year_earlier else R.string.year_later),
    )
}

private val AnyYear = 1..9999
private val Months = 1..12
private const val MonthsInRow = 3
