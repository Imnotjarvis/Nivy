package com.nivy.wallet.ui.theme.modal.edit

import android.annotation.SuppressLint
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import com.nivy.design.system.shapes.PillShape
import com.nivy.design.system.shapes.SoftOutline
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import com.nivy.domain.di.FeaturesEntryPoint
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.theme.components.IconSize
import com.nivy.wallet.utils.amountToDoubleOrNull
import com.nivy.wallet.utils.formatInputAmount
import com.nivy.wallet.utils.formatInt
import com.nivy.design.utils.hideKeyboard
import com.nivy.wallet.utils.localDecimalSeparator
import com.nivy.ui.R
import com.nivy.design.system.colors.Red
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.ModalPositiveButton
import com.nivy.wallet.ui.theme.modal.ModalPreviewActionRowHeight
import dagger.hilt.android.EntryPointAccessors
import java.util.UUID
import kotlin.math.truncate
import androidx.compose.material3.MaterialTheme
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.typography.numberHeadlineMedium
import androidx.compose.runtime.LaunchedEffect

@Suppress("ParameterNaming")
@Composable
fun BoxWithConstraintsScope.AmountModal(
    id: UUID,
    visible: Boolean,
    currency: String,
    initialAmount: Double?,
    dismiss: () -> Unit,
    modifier: Modifier = Modifier,
    showPlusMinus: Boolean = false,
    decimalCountMax: Int = 2,
    header: (@Composable () -> Unit)? = null,
    amountSpacerTop: Dp = 64.dp,
    // An amount that can be left empty, as a quick add's: shown while nothing's entered, and Enter
    // then gives 0.
    emptyAmount: String? = null,
    // What's written after the amount: a rate has the currency it's in.
    unit: String = currency,
    // How a number that comes from elsewhere is written, the first one or the calculator's: a rate,
    // which isn't an amount of money, with the decimals it has.
    asText: (Double) -> String = { it.formatAmount(currency, decimalCountMax) },
    onAmountChanged: (Double) -> Unit,
) {
    var amount by remember(id) {
        mutableStateOf(initialAmount?.takeIf { it != 0.0 }?.let(asText).orEmpty())
    }

    var calculatorModalVisible by remember(id) {
        mutableStateOf(false)
    }

    NivyModal(
        modifier = modifier,
        id = id,
        visible = visible,
        dismiss = dismiss,
        primaryAction = {
            NivyIcon(
                modifier = circleButtonModifier(
                    size = 52.dp,
                    onClick = {
                        calculatorModalVisible = true
                    }
                )
                    .testTag("btn_calculator")
                    .padding(all = 4.dp),
                icon = R.drawable.ic_calculator,
                size = IconSize.Large,
                tint = MaterialTheme.colorScheme.onSurface,
                contentDescription = stringResource(R.string.calculator),
            )

            Spacer(Modifier.width(16.dp))

            ModalPositiveButton(
                text = stringResource(R.string.enter),
                iconStart = R.drawable.ic_check
            ) {
                // An amount that isn't a number yet ("." alone, say) keeps the dialog open.
                (amount.amountToDoubleOrNull() ?: 0.0.takeIf { emptyAmount != null && amount.isEmpty() })?.let {
                    onAmountChanged(it)
                    dismiss()
                }
            }
        },
        secondaryActions = {
            if (showPlusMinus) {
                Row {
                    Spacer(modifier = Modifier.width(24.dp))
                    KeypadCircleButton(
                        text = "+/-",
                        testTag = "plus_minus",
                        fontSize = 22.sp,
                        btnSize = 52.dp,
                        onClick = {
                            when {
                                amount.firstOrNull() == '-' -> {
                                    amount = amount.drop(1)
                                }

                                amount.isNotEmpty() -> {
                                    amount = "-$amount"
                                }
                            }
                        }
                    )
                }
            }
        }
    ) {
        header?.invoke()

        Spacer(Modifier.height(amountSpacerTop))

        val rootView = LocalView.current
        LaunchedEffect(Unit) {
            hideKeyboard(rootView)
        }

        if (emptyAmount != null && amount.isEmpty()) {
            Text(
                modifier = Modifier.fillMaxWidth(),
                text = emptyAmount,
                style = MaterialTheme.typography.numberHeadlineMedium.copy(
                    color = Gray,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
            )
        } else {
            AmountCurrency(
                amount = amount,
                currency = unit
            )
        }

        Spacer(Modifier.height(8.dp))

        // By id, as the amount is: on a new one, while the dialog stays open too, the first key
        // replaces what's shown again.
        key(id) {
            AmountInput(
                currency = currency,
                decimalCountMax = decimalCountMax,
                amount = amount
            ) {
                amount = it
            }
        }

        Spacer(Modifier.height(24.dp))
    }

    CalculatorModal(
        visible = calculatorModalVisible,
        initialAmount = amount.amountToDoubleOrNull(),
        currency = currency,
        dismiss = {
            calculatorModalVisible = false
        },
        asText = asText,
        onCalculation = {
            amount = asText(it)
        }
    )
}

@Composable
private fun AmountCurrency(
    amount: String,
    currency: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.weight(1f))

        Text(
            text = amount.ifBlank { "0" },
            style = MaterialTheme.typography.numberHeadlineMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = currency,
            style = MaterialTheme.typography.numberHeadlineMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Normal
            )
        )

        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun AmountInput(
    currency: String,
    amount: String,
    decimalCountMax: Int = 2,
    setAmount: (String) -> Unit,
) {
    var firstInput by remember { mutableStateOf(true) }

    AmountKeyboard(
        horizontalPadding = 40.dp,
        forCalculator = false,
        onNumberPressed = {
            if (firstInput) {
                setAmount(it)
                firstInput = false
            } else {
                val formattedAmount = formatInputAmount(
                    currency = currency,
                    amount = amount,
                    newSymbol = it,
                    decimalCountMax = decimalCountMax
                )
                if (formattedAmount != null) {
                    setAmount(formattedAmount)
                }
            }
        },
        onDecimalPoint = {
            if (firstInput) {
                setAmount("0${localDecimalSeparator()}")
                firstInput = false
            } else {
                val newlyEnteredString = if (amount.isEmpty()) {
                    "0${localDecimalSeparator()}"
                } else {
                    "$amount${localDecimalSeparator()}"
                }
                if (newlyEnteredString.amountToDoubleOrNull() != null) {
                    setAmount(newlyEnteredString)
                }
            }
        },
        onBackspace = {
            if (firstInput) {
                setAmount("")
                firstInput = false
            } else {
                if (amount.isNotEmpty()) {
                    val formattedNumber = formatNumber(amount.dropLast(1))
                    setAmount(formattedNumber ?: "")
                }
            }
        }
    )
}

// After a backspace: removing a digit never adds decimals, so any count is fine.
private fun formatNumber(number: String): String? {
    val decimalPartString = number
        .split(localDecimalSeparator())
        .getOrNull(1)

    val amountDouble = number.amountToDoubleOrNull()

    if (amountDouble != null) {
        val intPart = truncate(amountDouble).toLong()
        val decimalFormatted = if (decimalPartString != null) {
            "${localDecimalSeparator()}$decimalPartString"
        } else {
            ""
        }

        return formatInt(intPart) + decimalFormatted
    }

    return null
}

/**
 * Whether the setting puts the keypad's numbers as a phone's, 1 2 3 first. The keypad reads it by
 * itself, so that what shows it passes nothing along; it doesn't change while the keypad is shown.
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

@Suppress("ParameterNaming")
@Composable
internal fun AmountKeyboard(
    forCalculator: Boolean,
    onNumberPressed: (String) -> Unit,
    onDecimalPoint: () -> Unit,
    horizontalPadding: Dp = 0.dp,
    zeroRow: (@Composable RowScope.() -> Unit)? = null,
    firstRowExtra: (@Composable RowScope.() -> Unit)? = null,
    secondRowExtra: (@Composable RowScope.() -> Unit)? = null,
    thirdRowExtra: (@Composable RowScope.() -> Unit)? = null,
    fourthRowExtra: (@Composable RowScope.() -> Unit)? = null,
    onBackspace: () -> Unit,
) {
    // Drawn without the app, which holds the setting, as a preview is, it's the keypad the app starts with.
    val isStandardLayout = !LocalInspectionMode.current && standardLayoutSet()

    // Decide the order of the numbers based on the keypad layout
    val countButtonValues = if (isStandardLayout) {
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
        )
    } else { // Calculator like numeric keypad layout
        listOf(
            listOf("7", "8", "9"),
            listOf("4", "5", "6"),
            listOf("1", "2", "3"),
        )
    }

    if (zeroRow != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            zeroRow.invoke(this)
        }

        Spacer(Modifier.height(8.dp))
    }

    // Loop through the rows to create CircleNumberButtons
    countButtonValues.forEachIndexed { rowIndex, rowNumbers ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            rowNumbers.forEach { num ->
                CircleNumberButton(
                    forCalculator = forCalculator,
                    value = num,
                    onNumberPressed = onNumberPressed
                )
            }

            when (rowIndex) {
                0 -> firstRowExtra?.invoke(this)
                1 -> secondRowExtra?.invoke(this)
                2 -> thirdRowExtra?.invoke(this)
            }
        }

        Spacer(Modifier.height(8.dp))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        KeypadCircleButton(
            text = localDecimalSeparator(),
            testTag = if (forCalculator) {
                "calc_key_decimal_separator"
            } else {
                "key_decimal_separator"
            }
        ) {
            onDecimalPoint()
        }

        CircleNumberButton(
            forCalculator = forCalculator,
            value = "0",
            onNumberPressed = onNumberPressed
        )

        NivyIcon(
            modifier = circleButtonModifier(onClick = onBackspace)
                .padding(all = 24.dp)
                .testTag("key_del"),
            icon = R.drawable.ic_backspace,
            size = IconSize.Large,
            tint = Red,
            contentDescription = stringResource(R.string.backspace),
        )

        fourthRowExtra?.invoke(this)
    }
}

@Composable
@Suppress("ParameterNaming")
private fun CircleNumberButton(
    forCalculator: Boolean,
    value: String,
    onNumberPressed: (String) -> Unit,
) {
    KeypadCircleButton(
        text = value,
        testTag = if (forCalculator) {
            "calc_key_$value"
        } else {
            "key_$value"
        },
        onClick = {
            onNumberPressed(value)
        }
    )
}

@Composable
internal fun KeypadCircleButton(
    text: String,
    testTag: String,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    fontSize: TextUnit = 32.sp,
    btnSize: Dp = 80.dp,
    onClick: () -> Unit,
) {
    Text(
        modifier = circleButtonModifier(size = btnSize, onClick = onClick)
            .testTag(testTag),
        text = text,
        fontSize = fontSize,
        style = MaterialTheme.typography.numberHeadlineMedium.copy(
            color = textColor,
            fontWeight = FontWeight.Bold
        ).copy(
            textAlign = TextAlign.Center
        )
    )
}

@SuppressLint("ModifierFactoryExtensionFunction")
@Composable
@ReadOnlyComposable
private fun circleButtonModifier(
    size: Dp = 80.dp,
    onClick: () -> Unit,
): Modifier {
    return Modifier
        .size(size)
        .clip(PillShape)
        .clickable(
            role = Role.Button,
            onClick = onClick
        )
        .background(MaterialTheme.colorScheme.surface, PillShape)
        .border(SoftOutline, PillShape)
        .wrapContentHeight()
}

@Preview
@Composable
private fun Preview() {
    NivyPreview {
        BoxWithConstraints(
            modifier = Modifier.padding(bottom = ModalPreviewActionRowHeight)
        ) {
            AmountModal(
                id = UUID.randomUUID(),
                visible = true,
                currency = "BGN",
                initialAmount = null,
                dismiss = { }
            ) {
            }
        }
    }
}
