package com.nivy.reports.trends

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.BucketShade
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.minimalTone
import com.nivy.navigation.FigureScreen
import com.nivy.ui.R
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.data.model.period
import com.nivy.wallet.domain.pure.forecast.Shift
import com.nivy.wallet.domain.pure.spending.CategoryShift
import com.nivy.wallet.domain.pure.spending.FigureCategories.AllBut
import com.nivy.wallet.domain.pure.spending.FigureCategories.Only
import com.nivy.wallet.domain.pure.spending.FigureKind
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.LegendDot
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.StackedBars
import com.nivy.wallet.ui.component.TallRows
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.ui.component.categoryColor
import com.nivy.wallet.ui.component.dashedLine
import com.nivy.wallet.ui.component.percent
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.ui.component.tenthsOfWhole
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.amountsUnbroken
import com.nivy.wallet.utils.format
import kotlin.math.abs

// ---- Spending

/**
 * What each category took month by month, and, a row each, in the [month] at [selected]: how much, the
 * share of it, and, tapped, the transactions it counts.
 */
@Composable
internal fun CategoriesPanel(
    categories: List<CategorySeries>,
    axis: List<Pair<Float, String>>,
    selected: Int,
    month: TimePeriod,
    currency: String,
    onSelect: (Int) -> Unit,
    onOpen: (FigureScreen) -> Unit,
) {
    val colors = categories.map { part -> partColor(categoryColor(part.category), part.other) }
    ChartPanel(title = stringResource(R.string.trends_where_it_goes), legend = {}) {
        StackedBars(
            series = categories.map { it.values },
            colors = colors,
            selected = selected,
            tag = "trends_categories_chart",
            height = CategoryBarsHeight,
            onSelect = onSelect,
        )
        MonthLabels(axis, categories.first().values.size, selected)
        val taken = categories.map { it.values[selected] }
        val spent = taken.sum()
        // All of it says a balance too where every category that took something does.
        val spentKind = categories.filter { it.values[selected] > 0 }.map { it.kinds[selected] }
            .distinct().singleOrNull() ?: AmountKind.Spending
        Spacer(Modifier.height(12.dp))
        PanelNote(stringResource(R.string.trends_in_the_month, monthInYear(month)), fontWeight = FontWeight.Normal)
        Spacer(Modifier.height(4.dp))
        PanelNote(stringResource(R.string.amount_spent, amountAndCode(spent, currency, spentKind)))
        Spacer(Modifier.height(16.dp))
        // Rounded together, so the shares come to 100.0%; a month without spending has none to share.
        val shares = tenthsOfWhole(taken.map { if (spent > 0) it / spent else 0.0 })
        val drawn = categories.filterNot { it.other }.map { it.category?.id }.toSet()
        TallRows {
            categories.forEachIndexed { index, series ->
                val name = categoryName(series)
                val figure = monthFigure(
                    kind = FigureKind.Purchases,
                    month = month,
                    title = name,
                    categories = if (series.other) AllBut(drawn) else Only(series.category?.id),
                )
                InfoRow(
                    dot = colors[index],
                    title = name,
                    wrapsTitle = true,
                    value = amountAndCode(taken[index], currency, series.kinds[selected]),
                    trailing = percentTenths(shares[index]),
                    onOpen = { onOpen(figure) }.takeIf { taken[index] > 0 },
                    // The same when the category took nothing, so that the rows stay put as months are picked.
                    tall = true,
                )
            }
        }
    }
}

/**
 * The categories that changed the most, by their average a month over the last full months before the
 * [current] one: tapped, each opens those months' transactions.
 */
@Composable
internal fun ChangesPanel(
    changes: List<CategoryShift>,
    current: TimePeriod,
    currency: String,
    onOpen: (FigureScreen) -> Unit,
) {
    ChartPanel(
        title = stringResource(R.string.trends_biggest_changes),
        legend = { LegendText(stringResource(R.string.trends_last_three_months)) },
    ) {
        TallRows {
            changes.forEach { shift ->
                val change = shift.change
                val name = shift.category?.name?.value ?: stringResource(R.string.unspecified)
                val figure = shiftFigure(shift, current, title = name)
                InfoRow(
                    dot = categoryColor(shift.category),
                    title = name,
                    wrapsTitle = true,
                    note = if (shift.before > 0) {
                        stringResource(R.string.trends_from, shift.before.format(currency, shift.kind), currency)
                    } else {
                        stringResource(R.string.trends_a_month_plain)
                    },
                    value = amountAndCode(shift.average, currency, shift.kind),
                    trailing = when {
                        change == null -> stringResource(R.string.month_new)
                        abs(change) < SameChange -> stringResource(R.string.month_same)
                        else -> signedPercent(change)
                    },
                    // Spending more or less is a finding, in the text's color: not over anything.
                    trailingColor = when {
                        change == null || abs(change) < SameChange -> Gray
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    onOpen = { onOpen(figure) }.takeIf { shift.average > 0 },
                    tall = true,
                )
            }
        }
    }
}

/**
 * The categories whose spending shifted over the range's full months: to a new level from a
 * month on, or steadily, each over its months, the level it moved from and the one it's at.
 * [whole], as an answer's panel is, it never cuts a name or a note, nor parts an amount and its code.
 * The amounts hide by their [kind]: an answer's are of every one, as it hides them all once any is, and how
 * much each category moved by with them.
 */
@Composable
internal fun ShiftsPanel(
    shifts: List<ShiftRow>,
    currency: String,
    whole: Boolean = false,
    kind: AmountKind = AmountKind.Mixed,
) {
    ChartPanel(
        modifier = Modifier.testTag("trends_habit_shifts"),
        title = stringResource(R.string.trends_habit_shifts),
        legend = { LegendText(stringResource(R.string.trends_full_months)) },
    ) {
        Column {
            shifts.forEachIndexed { index, item ->
                if (index > 0) Spacer(Modifier.height(20.dp))
                val shift = item.shift()
                val up = shift.after > shift.before
                val color = item.category?.mark() ?: Gray
                val note = when (shift) {
                    is Shift.Step -> stringResource(
                        if (up) R.string.trends_up_since else R.string.trends_down_since,
                        monthName(item.from.plusMonths(shift.at.toLong()).period()),
                        approxAmount(shift.before, kind),
                        approxAmount(shift.after, kind),
                        currency,
                    )
                    is Shift.Drift -> stringResource(
                        if (up) R.string.trends_rising else R.string.trends_falling,
                        approxAmount(abs(shift.perMonth), kind),
                        currency,
                    )
                }
                InfoRow(
                    dot = color,
                    title = item.category?.name ?: stringResource(R.string.unspecified),
                    wrapsTitle = whole,
                    noteLines = if (whole) Int.MAX_VALUE else 2,
                    note = if (whole) note.amountsUnbroken(currency) else note,
                    value = "${approxAmount(shift.after, kind)} $currency",
                    trailing = signedPercent((shift.after - shift.before) / shift.before)
                        .takeUnless { AmountPrivacy.hidesSign(kind) },
                    // Up or down, a finding in the text's color.
                    trailingColor = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                ShiftChart(item.values, shift, color)
            }
        }
    }
}

/**
 * A shift's months as small bars in the category's color, and over them the levels it held: the
 * one before and the one after a step, or the line a steady drift follows.
 */
@Composable
private fun ShiftChart(values: List<Double>, shift: Shift, color: Color) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 28.dp, end = 8.dp)
            .height(ShiftChartHeight)
    ) {
        if (values.isEmpty()) return@Canvas
        val max = maxOf(values.max(), shift.before, shift.after).takeIf { it > 0 }?.times(ShiftHeadroom) ?: 1.0
        val slot = size.width / values.size
        val bar = slot * ShiftBarFraction
        fun y(value: Double) = size.height - (value / max).toFloat() * size.height
        values.forEachIndexed { index, value ->
            val top = y(value)
            drawRoundRect(
                color.copy(alpha = ShiftBarAlpha),
                topLeft = Offset(index * slot + (slot - bar) / 2, top),
                size = Size(bar, size.height - top),
                cornerRadius = CornerRadius(ShiftBarRadius.toPx()),
            )
        }
        val stroke = ShiftLineWidth.toPx()
        when (shift) {
            is Shift.Step -> {
                val before = Offset(shift.at * slot, y(shift.before))
                val after = before.copy(y = y(shift.after))
                drawLine(color, before.copy(x = 0f), before, stroke, StrokeCap.Round)
                dashedLine(color, before, after, ShiftLineWidth / 2, ShiftDash)
                drawLine(color, after, after.copy(x = size.width), stroke, StrokeCap.Round)
            }
            is Shift.Drift -> drawLine(
                color,
                Offset(slot / 2, y(shift.before)),
                Offset(size.width - slot / 2, y(shift.after)),
                stroke,
                StrokeCap.Round,
            )
        }
    }
}

@Composable
internal fun FixedFlexiblePanel(
    months: List<MonthTrend>,
    axis: List<Pair<Float, String>>,
    selected: Int,
    phrase: String,
    onSelect: (Int) -> Unit,
) {
    // Not accounts nor categories: in minimal colors, grays by their place. Otherwise as Budgets
    // has them: fixed is Bills' shade of the accent, flexible Spending money's.
    val fixedColor = if (ColorMode.minimal) minimalTone(0) else BucketShade.Bills.tone
    val flexibleColor = if (ColorMode.minimal) minimalTone(1) else BucketShade.SpendingMoney.tone
    ChartPanel(
        title = stringResource(R.string.month_fixed_and_flexible),
        legend = {
            LegendDot(color = fixedColor, label = stringResource(R.string.month_fixed))
            Spacer(Modifier.width(12.dp))
            LegendDot(color = flexibleColor, label = stringResource(R.string.month_flexible))
        },
    ) {
        StackedBars(
            series = listOf(months.map { it.fixed }, months.map { it.flexible }),
            colors = listOf(fixedColor, flexibleColor),
            selected = selected,
            tag = "trends_fixed_chart",
            onSelect = onSelect,
        )
        MonthLabels(axis, months.size, selected)
        trendChange(months.filter { it.full }.map { it.fixed })?.let { change ->
            Spacer(Modifier.height(12.dp))
            PanelNote(
                text = when {
                    abs(change) < SameChange -> stringResource(R.string.trends_fixed_steady, phrase)
                    change > 0 -> stringResource(R.string.trends_fixed_grew, percent(change), phrase)
                    else -> stringResource(R.string.trends_fixed_fell, percent(-change), phrase)
                },
            )
        }
    }
}

private const val ShiftHeadroom = 1.15
private const val ShiftBarFraction = 0.55f
private const val ShiftBarAlpha = 0.3f
private val ShiftChartHeight = 40.dp
private val ShiftBarRadius = 3.dp
private val ShiftLineWidth = 2.dp
private val ShiftDash = 3.dp

// A change smaller than this is "same".
private const val SameChange = 0.005
private val CategoryBarsHeight = 150.dp
