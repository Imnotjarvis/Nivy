package com.nivy.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.glass.glass
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.design.system.shapes.nestedShape
import com.nivy.design.system.shapes.outline
import com.nivy.design.utils.selectEndTextFieldValue
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.ClearIcon
import com.nivy.wallet.ui.theme.components.FloatingBlockEdge
import com.nivy.wallet.ui.theme.components.MessageElevation
import com.nivy.wallet.ui.theme.components.NivyButton
import com.nivy.wallet.ui.theme.components.NivyCircleButton
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.utils.costInDollars
import kotlin.math.sqrt

// The box a question is typed in, at the page's foot, and what's in it: the field, the period it's asked
// of and what sends it.

// What's in the box's last row is this far in from its edge, its corners concentric with the box's.
private val Inset = 8.dp

// What the chat cost is this far from the arrow.
private val CostGap = 12.dp

// Half as tall as the arrow and the period: how round their ends can be.
private val RoundEnd = 24.dp

// The corner of a square is as many times farther from its middle than its sides are.
private val Diagonal = sqrt(2f)

// How far in the last row is. Where the box's corners, of [radius], are too round for the row's ends to
// follow, it's further in, so that it's as far from the corners' curve as from the sides.
private fun insetIn(radius: Dp): Dp =
    Inset + (radius - Inset - RoundEnd).coerceAtLeast(0.dp) * (1 - 1 / Diagonal)

/**
 * The box at Insights' foot, under what was asked, with the pill bar's edge and a menu's shadow, its
 * corners the app's radius: the [question], or a [hint] at what to type, under it at the start the period
 * it's asked of, [periodWords], with a × back to this month while [onThisMonth] isn't null, and at the end
 * the arrow that sends it, which can't be tapped while an answer is on its way ([underway]), or Try again
 * after one that never came or broke off ([again]). Before that, what the chat [cost] in US dollars, once some
 * of it is known, and the box has room for it. The edge takes the accent while the question is typed.
 */
@Composable
internal fun QuestionBox(
    question: String,
    hint: String,
    periodWords: String,
    cost: Double?,
    underway: Boolean,
    again: Boolean,
    onChange: (String) -> Unit,
    onChoosePeriod: () -> Unit,
    onThisMonth: (() -> Unit)?,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var typing by remember { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.extraLarge
    val inset = insetIn(AppCornerRadius.value)
    val colors = MaterialTheme.colorScheme
    BoxParts(
        modifier = modifier
            .fillMaxWidth()
            .shadow(MessageElevation, shape)
            .background(colors.surface, shape)
            .outline(FloatingBlockEdge, if (typing) Nivy else colors.surfaceVariant, shape),
        inset = inset,
        field = {
            QuestionField(
                modifier = Modifier.onFocusChanged { typing = it.hasFocus },
                question = question,
                hint = hint,
                side = inset + 8.dp,
                onChange = onChange,
            )
        },
        period = { PeriodChip(periodWords, onChoosePeriod, onThisMonth) },
        // One text on two lines, which TalkBack reads as one.
        cost = {
            if (cost != null) GreyLine("${stringResource(R.string.insights_this_chat)}\n${costInDollars(cost)}")
        },
        send = { SendButton(again, underway, onSend) },
    )
}

// What's in the box: the [field], and under it, [inset] from the box's edge, the [period] at the start, and the
// [cost], where there's one, and what [send]s the question at the end. Where they have no room beside each other,
// as in larger text, the last two go under the period, and then each on a line of its own: nothing in them is cut.
// Where the keyboard leaves no room for those lines under the question's, the cost goes, and what sends it is beside
// the period, whose words wrap, unless that would break a word. What's still missing the field gives: it scrolls.
@Composable
private fun BoxParts(
    inset: Dp,
    field: @Composable () -> Unit,
    period: @Composable () -> Unit,
    cost: @Composable () -> Unit,
    send: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(field, period, cost, send), modifier = modifier) { parts, box ->
        val (fields, periods) = parts
        val (costs, sends) = parts.drop(2)
        val edge = inset.roundToPx()
        val gap = 8.dp.roundToPx()
        val room = Constraints(maxWidth = (box.maxWidth - 2 * edge).coerceAtLeast(0))
        val chip = periods.single()
        val chipWidth = chip.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(room.maxWidth)
        val button = sends.single().measure(room)
        val end = listOfNotNull(costs.singleOrNull()?.measure(room), button)
        val endWidth = end.sumOf { it.width } + CostGap.roundToPx() * end.lastIndex
        val under = when {
            chipWidth + gap + endWidth <= room.maxWidth -> emptyList()
            endWidth <= room.maxWidth -> listOf(end)
            else -> end.map(::listOf)
        }
        val fullHeight = fields.single().minIntrinsicHeight(box.maxWidth) + chip.minIntrinsicHeight(chipWidth) +
            under.sumOf { line -> gap + line.maxOf { it.height } } + edge
        val besideButton = room.offset(horizontal = -gap - button.width)
        val lines = when {
            under.isEmpty() -> listOf(listOf(chip.measure(room)) + end)
            fullHeight <= box.maxHeight -> listOf(listOf(chip.measure(room))) + under
            chip.minIntrinsicWidth(Constraints.Infinity) <= besideButton.maxWidth ->
                listOf(listOf(chip.measure(besideButton), button))
            else -> listOf(listOf(chip.measure(room)), listOf(button))
        }

        val linesHeight = lines.sumOf { line -> line.maxOf { it.height } } + gap * lines.lastIndex + edge
        val over = fields.single().measure(
            Constraints.fixedWidth(box.maxWidth).copy(maxHeight = box.maxHeight).offset(vertical = -linesHeight),
        )
        layout(box.maxWidth, over.height + linesHeight) {
            over.placeRelative(0, 0)
            var top = over.height
            lines.forEachIndexed { index, line ->
                val height = line.maxOf { it.height }
                var right = box.maxWidth - edge
                line.asReversed().forEach { part ->
                    val isChip = index == 0 && part === line.first()
                    part.placeRelative(if (isChip) edge else right - part.width, top + (height - part.height) / 2)
                    right -= part.width + CostGap.roundToPx()
                }
                top += height + gap
            }
        }
    }
}

// What sends the question: an arrow up, as in any chat, or Try again.
@Composable
private fun SendButton(again: Boolean, underway: Boolean, onSend: () -> Unit) {
    if (again) {
        NivyButton(
            modifier = Modifier.width(IntrinsicSize.Max),
            text = stringResource(R.string.insights_try_again),
            textEdgePadding = 12.dp,
            shape = nestedShape(Inset),
            onClick = onSend,
        )
    } else {
        NivyCircleButton(
            icon = R.drawable.ic_arrow_up,
            backgroundPadding = 8.dp,
            enabled = !underway,
            // TalkBack reads what it does.
            contentDescription = stringResource(R.string.insights_get),
            shape = nestedShape(Inset),
            onClick = onSend,
        )
    }
}

// The field, all of the box over its last row: five lines at most, then it scrolls. Left empty, with its [hint],
// the model gives an overview. A question put in it from outside, as a suggestion is, has the cursor at its end.
// Its words are [side] in from the box's sides.
@Suppress("DEPRECATION")
@Composable
private fun QuestionField(
    question: String,
    hint: String,
    side: Dp,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var field by remember { mutableStateOf(selectEndTextFieldValue(question)) }
    if (field.text != question) field = selectEndTextFieldValue(question)
    BasicTextField(
        modifier = modifier.fillMaxWidth(),
        value = field,
        onValueChange = {
            field = it.copy(text = it.text.take(InsightsViewModel.MaxQuestion))
            onChange(field.text)
        },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        maxLines = 5,
        decorationBox = { typed ->
            Box(Modifier.padding(start = side, top = 16.dp, end = side, bottom = 12.dp)) {
                if (question.isEmpty()) {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodyLarge.copy(color = Gray),
                    )
                }
                typed()
            }
        },
    )
}

// The period, a tap that opens the choice of another, and the × back to this month, a tap of its own.
@Composable
private fun PeriodChip(periodWords: String, onChoose: () -> Unit, onThisMonth: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .clip(nestedShape(Inset))
            .glass(MaterialTheme.colorScheme.surfaceVariant, rim = nestedShape(Inset))
            .clickable(role = Role.Button, onClick = onChoose)
            .heightIn(min = 48.dp)
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NivyIcon(icon = R.drawable.ic_calendar)
        Spacer(Modifier.width(8.dp))
        Text(
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(vertical = 8.dp),
            text = periodWords,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        if (onThisMonth != null) {
            ClearIcon(
                onClear = onThisMonth,
                label = stringResource(R.string.month_this_month),
                modifier = Modifier.height(48.dp),
            )
        } else {
            Spacer(Modifier.width(16.dp))
        }
    }
}
