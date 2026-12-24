package com.nivy.wallet.ui.theme.modal.edit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.SoftOutline
import com.nivy.design.system.shapes.outline
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.design.utils.hideKeyboard
import com.nivy.ui.R
import com.nivy.wallet.ui.component.amount.AmountFigure
import com.nivy.wallet.ui.component.amount.AmountKey
import com.nivy.wallet.ui.component.amount.AmountRules
import com.nivy.wallet.ui.component.amount.NumberKeys
import com.nivy.wallet.ui.component.amount.TypedAmount
import com.nivy.wallet.ui.component.amount.formatAmount
import com.nivy.wallet.ui.theme.modal.ModalPositiveButton
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogOpening
import com.nivy.wallet.utils.AppNumberFormat
import java.util.UUID

/**
 * A sheet an amount is typed on, or a sum that comes to it: [title] says what the amount is. Enter takes
 * it, and × leaves the one there was.
 */
@Suppress("ParameterNaming")
@Composable
fun BoxWithConstraintsScope.AmountModal(
    id: UUID,
    visible: Boolean,
    title: String,
    currency: String,
    initialAmount: Double?,
    dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    // As an account's balance can: a button turns its sign. Any other isn't entered below zero.
    canBeBelowZero: Boolean = false,
    decimalCountMax: Int = 2,
    // What comes under the title, with its own room above it.
    header: (@Composable () -> Unit)? = null,
    // An amount that can be left empty: shown while nothing's entered, and Enter then gives 0.
    emptyAmount: String? = null,
    // What's written after the amount: a rate has the currency it's in.
    unit: String = currency,
    // How a number that isn't typed is written, the first one or what a sum comes to: a rate, which
    // isn't an amount of money, with the decimals it has.
    asText: (Double) -> String = { it.formatAmount(currency, decimalCountMax) },
    onAmountChanged: (Double) -> Unit,
) {
    val rules = AmountRules(currency, decimalCountMax, canBeBelowZero, asText)
    // Each time it opens, and on a new id while it's open, it starts from the amount it's given. On another
    // number format too: what's typed is text, and 1234.5 read with a decimal comma would be entered as 1.2345.
    var typed by remember(dialogOpening(visible, id), AppNumberFormat.chosen) {
        mutableStateOf(TypedAmount.of(initialAmount, rules))
    }

    AmountSheet(
        visible = visible,
        title = title,
        // Its currency can change while it's open, as when an account is picked over it.
        typed = typed.withRules(rules),
        unit = unit,
        onKey = { typed = typed.withRules(rules).press(it) },
        onEnter = {
            // Something that isn't an amount, as a sum divided by zero, keeps the sheet open.
            val entered = typed.withRules(rules).entered ?: 0.0.takeIf { emptyAmount != null && typed.isEmpty }
            if (entered != null) {
                onAmountChanged(entered)
                dismiss()
            }
        },
        dismiss = dismiss,
        modifier = modifier,
        canBeBelowZero = canBeBelowZero,
        header = header,
        emptyAmount = emptyAmount,
    )
}

/** The sheet as it looks with [typed] on it. */
@Composable
internal fun BoxScope.AmountSheet(
    visible: Boolean,
    title: String,
    typed: TypedAmount,
    unit: String,
    onKey: (AmountKey) -> Unit,
    onEnter: () -> Unit,
    dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    canBeBelowZero: Boolean = false,
    header: (@Composable () -> Unit)? = null,
    emptyAmount: String? = null,
) {
    NivyModal(
        modifier = modifier,
        visible = visible,
        dismiss = dismiss,
        primaryAction = {
            ModalPositiveButton(
                text = stringResource(R.string.enter),
                iconStart = R.drawable.ic_check,
                onClick = onEnter,
            )
        },
        secondaryActions = {
            if (canBeBelowZero) {
                Spacer(Modifier.width(12.dp))
                PlusMinusButton(onClick = { onKey(AmountKey.PlusMinus) })
            }
        },
        // It scrolls by itself, from its end: see below.
        scrollState = null,
    ) {
        val rootView = LocalView.current
        LaunchedEffect(Unit) {
            hideKeyboard(rootView)
        }

        Column(
            Modifier
                .weight(1f, fill = false)
                // The first lines of a sum too long for the screen go up out of it, so that the keys stay
                // where they are, under the finger.
                .verticalScroll(rememberScrollState(), reverseScrolling = true)
        ) {
            Spacer(Modifier.height(32.dp))

            ModalTitle(text = title)

            header?.invoke()

            Spacer(Modifier.height(16.dp))

            AmountFigure(
                modifier = Modifier.padding(horizontal = 24.dp),
                typed = typed,
                unit = unit,
                emptyAmount = emptyAmount,
                keepsSumLine = true,
            )

            Spacer(Modifier.height(12.dp))

            NumberKeys(onKey = onKey, hasSeparator = typed.takesDecimals)

            Spacer(Modifier.height(4.dp))
        }
    }
}

// As big as the × beside it, and wider where larger text needs it.
@Composable
private fun PlusMinusButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
            .clip(PillShape)
            .outline(SoftOutline, PillShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "+/-",
            style = MaterialTheme.typography.numberBodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}
