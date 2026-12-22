package com.nivy.budgets.buckets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.motion.closeInPlace
import com.nivy.design.system.motion.openInPlace
import com.nivy.ui.R
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.ui.theme.components.ChoicePill
import com.nivy.wallet.ui.theme.components.MonthPicker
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
        MonthPicker(
            year = year,
            picked = picked,
            onYear = onYear,
            onPick = onPick,
            years = choices.years,
            canPick = choices::canPick,
        ) {
            val elsewhere = year != choices.openYear(picked)
            AnimatedVisibility(visible = elsewhere, enter = openInPlace(), exit = closeInPlace()) {
                PickerNote(pickedText(picked), top = 8.dp)
            }
        }
        AnimatedVisibility(visible = choices.hasMonthsToCome(year), enter = openInPlace(), exit = closeInPlace()) {
            PickerNote(stringResource(R.string.buckets_carry_months_to_come), top = 12.dp)
        }
        Spacer(Modifier.height(16.dp))
        // As a month is, across their width.
        ChoicePill(
            text = stringResource(R.string.buckets_carry_off),
            selected = picked == null,
            onClick = { onPick(null) },
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .testTag("carry_over_off"),
        )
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
