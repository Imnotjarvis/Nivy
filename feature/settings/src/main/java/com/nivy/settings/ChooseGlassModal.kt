package com.nivy.settings

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.glass.AppGlass
import com.nivy.design.system.typography.numberBodyLarge
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.modal.ModalSet
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Picks how clear the glass look is, from off to the clearest, on a slider. The app takes the look
 * as the slider moves, the dialog and the screen behind it too, so the choice is seen where it
 * applies; closed without setting it, the app goes back to the look it had.
 */
@Composable
internal fun BoxWithConstraintsScope.ChooseGlassModal(
    visible: Boolean,
    dismiss: () -> Unit,
    onSet: (Int) -> Unit,
) {
    // The look the app had as the dialog opened, to go back to.
    val opened = remember(visible) { AppGlass.level }
    // The choice shown until it's set, in percent.
    var choice by remember(visible) { mutableIntStateOf(glassPercent(opened)) }
    // Back, the close button, a tap outside and a swipe down all close it this way.
    val cancel = {
        AppGlass.level = opened
        dismiss()
    }

    NivyModal(
        id = ModalId,
        visible = visible,
        dismiss = cancel,
        primaryAction = {
            ModalSet {
                // The look stays as previewed; the root view model keeps it from what's saved.
                onSet(choice)
                dismiss()
            }
        },
    ) {
        Spacer(Modifier.height(32.dp))

        ModalTitle(text = stringResource(R.string.glass))

        Spacer(Modifier.height(4.dp))

        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = stringResource(R.string.glass_description),
            style = MaterialTheme.typography.bodySmall.copy(color = Gray),
        )

        Spacer(Modifier.height(24.dp))

        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = glassValue(choice),
            style = MaterialTheme.typography.numberBodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            ),
        )

        Spacer(Modifier.height(8.dp))

        Slider(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .testTag("glass_slider"),
            value = choice.toFloat(),
            onValueChange = {
                choice = it.roundToInt()
                AppGlass.level = choice / PercentPerWhole
            },
            valueRange = 0f..MaxPercent.toFloat(),
            // The unfilled part neutral, not Material's secondary green.
            colors = SliderDefaults.colors(
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )

        Row(Modifier.padding(horizontal = 24.dp)) {
            SliderEnd(stringResource(R.string.glass_off))
            Spacer(Modifier.weight(1f))
            SliderEnd(stringResource(R.string.glass_clear))
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SliderEnd(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(color = Gray),
    )
}

/** The glass setting as the settings show it: off, or how clear in percent. */
@Composable
@ReadOnlyComposable
internal fun glassValue(percent: Int): String =
    if (percent == 0) stringResource(R.string.glass_off) else stringResource(R.string.glass_value, percent)

/** The glass's level as the whole percent the setting keeps. */
internal fun glassPercent(level: Float): Int = (level * PercentPerWhole).roundToInt()

private const val MaxPercent = 100
private const val PercentPerWhole = 100f
private val ModalId = UUID.randomUUID()
