package com.nivy.wallet.ui.component.amount

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nivy.design.system.glass.glass
import com.nivy.design.system.typography.numberHeadlineMedium
import com.nivy.domain.di.FeaturesEntryPoint
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.IconSize
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.utils.localDecimalSeparator
import dagger.hilt.android.EntryPointAccessors

/**
 * The keys an amount is typed with, on a sheet or at a page's foot: the digits flat, and the signs of a
 * sum beside them on a panel, as it's typed straight in. Backspace, held, clears everything.
 */
@Composable
fun NumberKeys(
    onKey: (AmountKey) -> Unit,
    modifier: Modifier = Modifier,
    // Not for a whole number, whose separator would do nothing: its place stays empty.
    hasSeparator: Boolean = true,
) {
    // Drawn without the app, which holds the setting, as a screenshot test is, they're the keys the
    // app starts with.
    val rows = if (!LocalInspectionMode.current && standardLayoutSet()) DigitRows.reversed() else DigitRows

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(3f)) {
            rows.forEach { digits ->
                Row {
                    digits.forEach { DigitKey(it, onKey, Modifier.weight(1f)) }
                }
            }
            Row {
                if (hasSeparator) {
                    TextKey(localDecimalSeparator(), onClick = { onKey(AmountKey.Separator) }, Modifier.weight(1f))
                } else {
                    Spacer(Modifier.weight(1f))
                }
                DigitKey(0, onKey, Modifier.weight(1f))
                BackspaceKey(onKey, Modifier.weight(1f))
            }
        }
        Column(
            Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.medium)
                .glass(MaterialTheme.colorScheme.surfaceVariant, rim = MaterialTheme.shapes.medium)
        ) {
            AmountKey.Sign.entries.forEach { sign ->
                TextKey(sign.symbol, onClick = { onKey(sign) }, Modifier.fillMaxWidth(), FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun DigitKey(digit: Int, onKey: (AmountKey) -> Unit, modifier: Modifier = Modifier) =
    TextKey(digit.toString(), onClick = { onKey(AmountKey.Digit(digit)) }, modifier)

@Composable
private fun TextKey(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Bold,
) {
    Box(
        modifier = modifier
            .height(KeyHeight)
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.numberHeadlineMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 26.sp,
                fontWeight = fontWeight,
            ),
        )
    }
}

@Composable
private fun BackspaceKey(onKey: (AmountKey) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(KeyHeight)
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = stringResource(R.string.clear),
                onLongClick = { onKey(AmountKey.Clear) },
                // Silent, as all typing is: the phone would click as for a row picked up.
                hapticFeedbackEnabled = false,
                onClick = { onKey(AmountKey.Backspace) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        NivyIcon(
            icon = R.drawable.ic_backspace,
            size = IconSize.Large,
            contentDescription = stringResource(R.string.backspace),
        )
    }
}

/**
 * Whether the setting puts the digits as a phone's keypad has them, 1 2 3 first. The keys read it by
 * themselves, so that what shows them passes nothing along; it doesn't change while they're shown.
 */
@Composable
private fun standardLayoutSet(): Boolean {
    val context = LocalContext.current
    val features = remember {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            FeaturesEntryPoint::class.java
        ).getFeatures()
    }
    return features.standardKeypadLayout.asEnabledState()
}

// As a calculator has them.
private val DigitRows = listOf(listOf(7, 8, 9), listOf(4, 5, 6), listOf(1, 2, 3))

private val KeyHeight = 52.dp
