package com.nivy.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.haptics.stopPassed
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.ChoiceChip
import com.nivy.wallet.ui.theme.components.NivySlider
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.ModalDone
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.dialogOpening
import java.util.UUID
import kotlin.math.roundToInt

/** Picks the corner radius of every block and pill: a value on the slider, or the phone's. */
@Composable
internal fun BoxWithConstraintsScope.ChooseCornerRadiusModal(
    visible: Boolean,
    dismiss: () -> Unit,
    onSet: (Int?) -> Unit,
) {
    val matchPhone = AppCornerRadius.matchPhone.value.roundToInt()
    // The choice shown until it's set: a radius in dp, or null to match the phone.
    var choice by remember(dialogOpening(visible)) { mutableStateOf(AppCornerRadius.setting?.value?.roundToInt()) }
    val radius = choice ?: matchPhone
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

        ModalTitle(text = stringResource(R.string.corner_radius))

        Spacer(Modifier.height(24.dp))

        RadiusPreview(radius.dp)

        Spacer(Modifier.height(16.dp))

        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = stringResource(cornerRadiusWord(radius)),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            ),
        )

        NivySlider(
            modifier = Modifier.padding(horizontal = 24.dp),
            name = stringResource(R.string.corner_radius),
            state = stringResource(cornerRadiusWord(radius)),
            position = radius.toFloat(),
            range = 0f..maxOf(MaxRadius, matchPhone).toFloat(),
            least = stringResource(R.string.corner_radius_square),
            most = stringResource(R.string.corner_radius_fully_round),
            onPosition = {
                val dp = it.roundToInt()
                // At a new word, the only stops it has.
                if (cornerRadiusWord(dp) != cornerRadiusWord(choice ?: matchPhone)) haptics.stopPassed()
                choice = dp
            },
        )

        Spacer(Modifier.height(16.dp))

        ChoiceChip(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = stringResource(R.string.like_my_phone),
            chosen = choice == null,
        ) { choice = null }

        Spacer(Modifier.height(24.dp))
    }
}

/** The corner radius setting in a word: the radius's ([cornerRadiusWord]), or "Like my phone". */
@Composable
@ReadOnlyComposable
internal fun cornerRadiusValue(setting: Dp?): String =
    stringResource(setting?.let { cornerRadiusWord(it.value.roundToInt()) } ?: R.string.like_my_phone)

/** A radius of [dp] in a word: "Square" with none, "Slight" up to 8 dp and "Round" past it. */
@StringRes
internal fun cornerRadiusWord(dp: Int): Int = when {
    dp <= 0 -> R.string.corner_radius_square
    dp <= SlightUpTo -> R.string.corner_radius_slight
    else -> R.string.corner_radius_round
}

// A card with a pill inside, drawn with the radius being picked.
@Composable
private fun RadiusPreview(radius: Dp) {
    Box(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .height(112.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(radius)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 160.dp, height = 48.dp)
                .background(Nivy, RoundedCornerShape(radius))
        )
    }
}

private const val MaxRadius = 48
private const val SlightUpTo = 8
private val ModalId = UUID.randomUUID()
