package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nivy.base.model.IntervalType
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.outline
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.design.utils.selectEndTextFieldValue
import com.nivy.wallet.forDisplay
import com.nivy.wallet.utils.capitalizeLocal

private const val RepeatIntervalCharLimit = 5

/**
 * How often, or how long, across a dialog: a number to type, beside the words it completes, its
 * [label] ("Repeats every"), and under them what it counts, days, weeks, months or years, all in
 * sight. While [intervalType] is null, as when a period picked another way is what's chosen, none of
 * them is filled.
 */
@Composable
fun IntervalPicker(
    intervalN: Int,
    intervalType: IntervalType?,
    onSetIntervalN: (Int) -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onSetIntervalType: (IntervalType) -> Unit,
) {
    Column(modifier) {
        var interNTextFieldValue by remember(intervalN) {
            mutableStateOf(selectEndTextFieldValue(intervalN.toString()))
        }

        // A field, not a choice: grey, outlined in the accent only while it's typed in.
        var typing by remember { mutableStateOf(false) }

        Row(
            modifier = Modifier.padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) { label() }

            NivyTextField(
                modifier = Modifier
                    .onFocusChanged { typing = it.hasFocus }
                    .background(MaterialTheme.colorScheme.surfaceVariant, PillShape)
                    .then(if (typing) Modifier.outline(2.dp, Nivy, PillShape) else Modifier)
                    .padding(vertical = 12.dp),
                value = interNTextFieldValue,
                hint = "0",
                style = MaterialTheme.typography.numberBodyLarge
                    .copy(fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center),
                hintColor = Color.Gray,
                contentAlignment = Alignment.Center,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
            ) {
                val digits = it.text.filter(Char::isDigit).take(RepeatIntervalCharLimit)
                // Emptied it's 0, which no dialog takes: the number before would count out of sight.
                val number = digits.toIntOrNull() ?: 0
                if (number != intervalN) onSetIntervalN(number)
                interNTextFieldValue = it.copy(text = digits)
            }
        }

        Spacer(Modifier.height(12.dp))

        val types = IntervalType.entries
        ChoiceGrid(
            labels = types.map { it.forDisplay(intervalN).capitalizeLocal() },
            selected = intervalType?.let(types::indexOf),
            inRow = types.size,
        ) {
            onSetIntervalType(types[it])
        }
    }
}
