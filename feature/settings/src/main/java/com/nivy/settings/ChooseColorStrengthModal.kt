package com.nivy.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.base.model.ColorStrength
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Palette
import com.nivy.design.system.colors.asItemColor
import com.nivy.design.system.colors.headerTintOver
import com.nivy.design.system.colors.readableOn
import com.nivy.design.system.colors.tinted
import com.nivy.design.system.haptics.stopPassed
import com.nivy.design.system.shapes.PillShape
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.ItemIconSDefaultIcon
import com.nivy.wallet.ui.theme.components.NivySlider
import com.nivy.wallet.ui.theme.modal.ModalDone
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogOpening
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Picks how much of their color accounts, categories and loans show, from soft tints to the full
 * color, on a slider over a preview of the choice.
 */
@Composable
internal fun BoxWithConstraintsScope.ChooseColorStrengthModal(
    visible: Boolean,
    dismiss: () -> Unit,
    onSet: (ColorStrength) -> Unit,
) {
    // The choice shown until it's set.
    var choice by remember(dialogOpening(visible)) { mutableStateOf(ColorMode.strength) }
    val haptics = LocalHapticFeedback.current

    NivyModal(
        id = ModalId,
        visible = visible,
        dismiss = dismiss,
        primaryAction = {
            ModalDone {
                onSet(choice)
                dismiss()
            }
        },
    ) {
        Spacer(Modifier.height(32.dp))

        ModalTitle(text = stringResource(R.string.color_strength))

        Spacer(Modifier.height(4.dp))

        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = stringResource(R.string.color_strength_description),
            style = MaterialTheme.typography.bodySmall.copy(color = Gray),
        )

        Spacer(Modifier.height(24.dp))

        StrengthPreview(choice)

        Spacer(Modifier.height(24.dp))

        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = choice.label(),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            ),
        )

        NivySlider(
            modifier = Modifier.padding(horizontal = 24.dp),
            name = stringResource(R.string.color_strength),
            state = choice.label(),
            position = choice.ordinal.toFloat(),
            range = 0f..ColorStrength.entries.lastIndex.toFloat(),
            least = ColorStrength.entries.first().label(),
            most = ColorStrength.entries.last().label(),
            onPosition = {
                val stop = ColorStrength.entries[it.roundToInt()]
                if (stop != choice) haptics.stopPassed()
                choice = stop
            },
            // A stop for each strength between the two ends.
            steps = ColorStrength.entries.size - 2,
        )

        Spacer(Modifier.height(24.dp))
    }
}

/** The strength's name, as the settings show it. */
@Composable
@ReadOnlyComposable
internal fun ColorStrength.label(): String = stringResource(
    when (this) {
        ColorStrength.SOFT -> R.string.color_strength_soft
        ColorStrength.MEDIUM -> R.string.color_strength_medium
        ColorStrength.STRONG -> R.string.color_strength_strong
        ColorStrength.FULL -> R.string.color_strength_full
    }
)

// An account's header and two categories' chips as [strength] draws them, in the colors new users
// start with: a deep one and a pale one, which soft tints show the least of on dark and on light
// themes, and the brand's.
@Composable
private fun StrengthPreview(strength: ColorStrength) {
    val header = Palette.NivyDark.asItemColor().headerTintOver(MaterialTheme.colorScheme.surface, strength)
    val headerContent = readableOn(header)
    Column(Modifier.padding(horizontal = 24.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(header, MaterialTheme.shapes.medium)
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ItemIconSDefaultIcon(
                iconName = "bank",
                defaultIcon = R.drawable.ic_custom_account_s,
                tint = headerContent,
            )

            Spacer(Modifier.width(8.dp))

            Text(
                text = stringResource(R.string.bank),
                style = MaterialTheme.typography.titleLarge.copy(
                    color = headerContent,
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
        }

        Spacer(Modifier.height(12.dp))

        Row {
            PreviewChip(R.string.transport, icon = "transport", color = Palette.YellowLight, strength)

            Spacer(Modifier.width(8.dp))

            PreviewChip(R.string.shopping, icon = "shopping", color = Palette.Nivy, strength)
        }
    }
}

// A category's chip, as transactions show it.
@Composable
private fun PreviewChip(@StringRes name: Int, icon: String, color: Color, strength: ColorStrength) {
    val tinted = color.asItemColor().tinted(MaterialTheme.colorScheme.surface, strength)
    Row(
        modifier = Modifier.background(tinted.fill, PillShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(8.dp))

        ItemIconSDefaultIcon(
            iconName = icon,
            defaultIcon = R.drawable.ic_custom_category_s,
            tint = tinted.content,
        )

        Spacer(Modifier.width(4.dp))

        Text(
            text = stringResource(name),
            style = MaterialTheme.typography.labelMedium.copy(
                color = tinted.content,
                fontWeight = FontWeight.ExtraBold,
            ),
        )

        // As much room after the text as before the icon's drawing, which sits a few dp inside
        // its box.
        Spacer(Modifier.width(14.dp))
    }
}

private val ModalId = UUID.randomUUID()
