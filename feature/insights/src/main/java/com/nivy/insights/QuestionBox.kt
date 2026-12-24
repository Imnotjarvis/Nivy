package com.nivy.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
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
import kotlin.math.sqrt

// The box a question is typed in, at the page's foot, and what's in it: the field, the period it's asked
// of and what sends it.

// What's in the box's last row is this far in from its edge, its corners concentric with the box's.
private val Inset = 8.dp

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
 * corners the app's radius: the [question], under it at the start the period it's asked of,
 * [periodWords], with a × back to this month while [onThisMonth] isn't null, and at the end the arrow
 * that sends it, which can't be tapped while an answer is on its way ([underway]), or Try again after
 * one that never came or broke off ([again]). The edge takes the accent while the question is typed.
 * [spent], when there's any, is what the chat has cost so far, two short lines in grey by the arrow.
 */
@Composable
internal fun QuestionBox(
    question: String,
    periodWords: String,
    underway: Boolean,
    again: Boolean,
    onChange: (String) -> Unit,
    onChoosePeriod: () -> Unit,
    onThisMonth: (() -> Unit)?,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String = stringResource(R.string.insights_question_hint),
    spent: String? = null,
) {
    var typing by remember { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.extraLarge
    val inset = insetIn(AppCornerRadius.value)
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .shadow(MessageElevation, shape)
            .background(colors.surface, shape)
            .outline(FloatingBlockEdge, if (typing) Nivy else colors.surfaceVariant, shape),
    ) {
        QuestionField(
            // The first to give way where the keyboard and larger text leave little room: it scrolls.
            modifier = Modifier
                .weight(1f, fill = false)
                .onFocusChanged { typing = it.hasFocus },
            question = question,
            side = inset + 8.dp,
            hint = hint,
            onChange = onChange,
        )
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = inset, end = inset, bottom = inset),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PeriodChip(periodWords, onChoosePeriod, onThisMonth)
            // At the end, also on a line of its own, where larger text leaves it no room beside the period.
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (spent != null) GreyLine(spent)
                if (again) {
                    NivyButton(
                        // Never narrower than its words on one line: it goes on a line of its own first.
                        modifier = Modifier.width(IntrinsicSize.Max),
                        text = stringResource(R.string.insights_try_again),
                        textEdgePadding = 12.dp,
                        shape = nestedShape(Inset),
                        onClick = onSend,
                    )
                } else {
                    // An arrow up, as in any chat: TalkBack reads what it does.
                    NivyCircleButton(
                        icon = R.drawable.ic_arrow_up,
                        backgroundPadding = 8.dp,
                        enabled = !underway,
                        contentDescription = stringResource(R.string.insights_get),
                        shape = nestedShape(Inset),
                        onClick = onSend,
                    )
                }
            }
        }
    }
}

// The field, all of the box over its last row: five lines at most, then it scrolls. Left empty, the
// model gives an overview. A question put in it from outside, as a suggestion is, has the cursor at its end.
// Its words are [side] in from the box's sides.
@Suppress("DEPRECATION")
@Composable
private fun QuestionField(
    question: String,
    side: Dp,
    hint: String,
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
            .background(MaterialTheme.colorScheme.surfaceVariant)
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
