package com.nivy.wallet.ui.component.transaction

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Orange
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.design.system.colors.shown
import com.nivy.design.system.typography.numberLabelMedium
import com.nivy.design.utils.clickableNoIndication
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.ui.R
import com.nivy.wallet.NivyComponentPreview
import com.nivy.wallet.ui.theme.components.NivyDividerDot
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.springBounce

@Composable
fun SectionDivider(
    expanded: Boolean,
    title: String,
    titleColor: Color,
    baseCurrency: String,
    income: Double,
    expenses: Double,
    modifier: Modifier = Modifier,

    showIncomeExpenseRow: Boolean = true,

    setExpanded: (Boolean) -> Unit
) {
    Spacer(Modifier.height(24.dp))

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickableNoIndication(rememberInteractionSource()) {
                setExpanded(!expanded)
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        val expandIconRotation by animateFloatAsState(
            targetValue = if (expanded) -180f else 0f,
            animationSpec = springBounce()
        )

        Spacer(Modifier.width(24.dp))

        Column {
            Text(
                modifier = Modifier.testTag("upcoming_title"),
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = titleColor,
                    fontWeight = FontWeight.ExtraBold
                )
            )

            if (showIncomeExpenseRow) {
                Spacer(Modifier.height(4.dp))

                SectionDividerIncomeExpenseRow(
                    income = income,
                    expenses = expenses,
                    baseCurrency = baseCurrency,
                    background = MaterialTheme.colorScheme.background
                )
            } else {
                Spacer(Modifier.height(8.dp))
            }
        }

        Spacer(Modifier.weight(1f))

        NivyIcon(
            modifier = Modifier.rotate(expandIconRotation),
            icon = R.drawable.ic_expandarrow
        )

        Spacer(Modifier.width(32.dp))
    }
}

/**
 * The header of a section that folds, as Upcoming, Overdue and the planned payments' sections do:
 * the first piece of the section's panel, its [title] in [titleColor], as read on the panel, its
 * totals under it, and at the end the fold's arrow, turned up while it's [expanded]. The whole row
 * folds and unfolds the section; folded, it's the panel alone.
 */
@Composable
fun DueSectionHeader(
    expanded: Boolean,
    title: String,
    titleColor: Color,
    baseCurrency: String,
    income: Double,
    expenses: Double,
    setExpanded: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    FoldingSectionHeader(
        expanded = expanded,
        title = title,
        titleColor = titleColor,
        setExpanded = setExpanded,
        modifier = modifier,
    ) {
        if (income > 0 || expenses > 0) {
            Spacer(Modifier.height(4.dp))

            SectionDividerIncomeExpenseRow(
                income = income,
                expenses = expenses,
                baseCurrency = baseCurrency,
                background = panel
            )
        }
    }
}

/**
 * The header of a section that folds: the first piece of the section's panel, its [title] in
 * [titleColor], as read on the panel, what [under] draws beneath the title, and at the end the
 * fold's arrow, turned up while it's [expanded]. The whole row folds and unfolds the section;
 * folded, it's the panel alone.
 */
@Composable
fun FoldingSectionHeader(
    expanded: Boolean,
    title: String,
    titleColor: Color,
    setExpanded: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    under: @Composable ColumnScope.() -> Unit = {},
) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    val interactionSource = rememberInteractionSource()
    val expandIconRotation by animateFloatAsState(
        targetValue = if (expanded) -180f else 0f,
        animationSpec = springBounce()
    )
    Row(
        modifier = modifier
            .panelPiece(PanelPiece(first = true, last = !expanded), panel)
            .clickable(interactionSource, indication = null, role = Role.Button) {
                setExpanded(!expanded)
            }
            .padding(RowSide),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    color = titleColor,
                    fontWeight = FontWeight.ExtraBold
                )
            )

            under()
        }

        Spacer(Modifier.width(8.dp))

        NivyIcon(
            modifier = Modifier.rotate(expandIconRotation),
            icon = R.drawable.ic_expandarrow
        )
    }
}

/*
 * The section's totals, its income green on [background], what the line is drawn on: on one line,
 * a dot between them, or, where the two don't fit side by side, the income under the expenses and
 * no dot, so neither amount is cut.
 */
@Composable
private fun SectionDividerIncomeExpenseRow(
    income: Double,
    expenses: Double,
    baseCurrency: String,
    background: Color
) {
    Layout(
        content = {
            if (expenses > 0) {
                SectionTotal(
                    amount = amountAndCode(expenses, baseCurrency),
                    amountColor = MaterialTheme.colorScheme.onSurface,
                    label = stringResource(R.string.expenses_lowercase),
                    tag = "upcoming_expense"
                )
            }
            if (income > 0 && expenses > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(8.dp))
                    NivyDividerDot()
                    Spacer(Modifier.width(8.dp))
                }
            }
            if (income > 0) {
                SectionTotal(
                    amount = amountAndCode(income, baseCurrency),
                    // Readable on light pages; the text color in minimal colors.
                    amountColor = incomeGreen(background).shown(),
                    label = stringResource(R.string.income_lowercase),
                    tag = "upcoming_income"
                )
            }
        }
    ) { measurables, constraints ->
        val parts = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val lineWidth = parts.sumOf { it.width }
        if (parts.size < 3 || lineWidth <= constraints.maxWidth) {
            val height = parts.maxOfOrNull { it.height } ?: 0
            layout(minOf(lineWidth, constraints.maxWidth), height) {
                var x = 0
                parts.forEach {
                    it.placeRelative(x, (height - it.height) / 2)
                    x += it.width
                }
            }
        } else {
            val (expensesTotal, _, incomeTotal) = parts
            val incomeTop = expensesTotal.height + TotalsApart.roundToPx()
            layout(maxOf(expensesTotal.width, incomeTotal.width), incomeTop + incomeTotal.height) {
                expensesTotal.placeRelative(0, 0)
                incomeTotal.placeRelative(0, incomeTop)
            }
        }
    }
}

// One of a section's totals: the [amount] in [amountColor], then what it is.
@Composable
private fun SectionTotal(amount: String, amountColor: Color, label: String, tag: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            modifier = Modifier.testTag(tag),
            text = amount,
            style = MaterialTheme.typography.numberLabelMedium.copy(
                color = amountColor,
                fontWeight = FontWeight.ExtraBold
            )
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Normal
            )
        )
    }
}

// Between the expenses and the income when one goes under the other: lines of one note.
private val TotalsApart = 4.dp

@Preview
@Composable
private fun Preview_Income_Expenses() {
    NivyComponentPreview {
        SectionDivider(
            expanded = true,
            title = "Upcoming",
            titleColor = Orange,
            baseCurrency = "BGN",
            income = 8043.23,
            expenses = 923.87
        ) {
        }
    }
}

@Preview
@Composable
private fun Preview_Expenses() {
    NivyComponentPreview {
        SectionDivider(
            expanded = true,
            title = "Overdue",
            titleColor = expenseRed(MaterialTheme.colorScheme.background),
            baseCurrency = "BGN",
            income = 0.0,
            expenses = 923.87
        ) {
        }
    }
}

@Preview
@Composable
private fun Preview_Income() {
    NivyComponentPreview {
        SectionDivider(
            expanded = true,
            title = "Upcoming",
            titleColor = Orange,
            baseCurrency = "BGN",
            income = 8043.23,
            expenses = 0.0
        ) {
        }
    }
}
