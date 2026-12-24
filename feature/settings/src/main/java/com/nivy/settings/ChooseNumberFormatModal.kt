package com.nivy.settings

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.ui.R
import com.nivy.wallet.utils.formatAlways

/** The format as Settings names it: "Like my phone", or, for the others, what they look like. */
@Composable
@ReadOnlyComposable
internal fun NumberDisplayFormat.label(): String =
    if (this == NumberDisplayFormat.PHONE) stringResource(R.string.like_my_phone) else example()

// An amount written in this format, with both its separators: by the function that writes the app's
// amounts, so it never says one thing and they another.
private fun NumberDisplayFormat.example(): String = ExampleAmount.formatAlways(currency = null, format = this)

/**
 * Picks what sets a number's decimals and its thousands apart: a tap applies it and closes the dialog.
 * What the phone's format looks like is beside its name, in grey; the others' names say it.
 */
@Composable
internal fun BoxWithConstraintsScope.ChooseNumberFormatModal(
    visible: Boolean,
    selected: NumberDisplayFormat,
    dismiss: () -> Unit,
    onSelect: (NumberDisplayFormat) -> Unit,
) = ChooseOptionModal(
    visible = visible,
    title = stringResource(R.string.number_format),
    options = NumberDisplayFormat.entries,
    selected = selected,
    label = { it.label() },
    style = MaterialTheme.typography.numberBodyLarge,
    tag = { "number_format_${it.name}" },
    dismiss = dismiss,
    onSelect = onSelect,
    sample = { if (it == NumberDisplayFormat.PHONE) it.example() else null },
)

private const val ExampleAmount = 1_234.56
