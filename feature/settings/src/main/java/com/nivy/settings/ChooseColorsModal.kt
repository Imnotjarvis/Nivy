package com.nivy.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nivy.base.model.ColorPalette
import com.nivy.design.system.colors.Black
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.colors
import com.nivy.design.system.colors.drawn
import com.nivy.design.system.shapes.SoftOutline
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.ChoiceTick
import com.nivy.wallet.ui.theme.components.choiceColor
import com.nivy.wallet.ui.theme.components.choiceFrame
import com.nivy.wallet.ui.theme.components.chosenShare
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogData

/**
 * The Colors setting's choices, each with the one color it gives the app: the accents, the
 * wallpaper's where Android gives it, and minimal colors, which have no accent. Choosing one closes
 * it.
 */
@Composable
internal fun BoxWithConstraintsScope.ChooseColorsModal(
    visible: Boolean,
    dismiss: () -> Unit,
    onChoosePalette: (ColorPalette) -> Unit,
    onChooseMinimal: () -> Unit,
) {
    // Amber is for whoever has it: it's no longer offered to the others. Another chosen, it stays until
    // the sheet's gone.
    val amberOffered = dialogData(ColorMode.palette == ColorPalette.AMBER, visible)

    NivyModal(visible = visible, dismiss = dismiss, primaryAction = { }) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(text = stringResource(R.string.colors))
        Spacer(Modifier.height(4.dp))
        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = stringResource(R.string.colors_description),
            style = MaterialTheme.typography.bodySmall.copy(color = Gray),
        )
        Spacer(Modifier.height(16.dp))

        val choose = { palette: ColorPalette ->
            onChoosePalette(palette)
            dismiss()
        }
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(OptionGap),
        ) {
            TwoInRow {
                Accents.filter { it != ColorPalette.AMBER || amberOffered }
                    .forEach { PaletteOption(it, onChoose = choose) }
            }
            if (ColorMode.wallpaper != null) {
                PaletteOption(
                    palette = ColorPalette.WALLPAPER,
                    line = stringResource(R.string.colors_from_wallpaper),
                    onChoose = choose,
                )
            }
            Option(
                name = stringResource(R.string.colors_minimal),
                line = stringResource(R.string.colors_minimal_description),
                swatch = if (ColorMode.dark) White else Black,
                selected = ColorMode.minimal,
                tag = "colors_minimal",
            ) {
                onChooseMinimal()
                dismiss()
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** What the Colors setting is on, by name: a palette, or minimal colors. */
@Composable
@ReadOnlyComposable
internal fun colorsValue(): String =
    if (ColorMode.minimal) stringResource(R.string.colors_minimal) else ColorMode.palette.drawn.label()

@Composable
@ReadOnlyComposable
private fun ColorPalette.label(): String = stringResource(
    when (this) {
        ColorPalette.NIVY -> R.string.palette_nivy
        ColorPalette.WALLPAPER -> R.string.palette_wallpaper
        ColorPalette.OCEAN -> R.string.palette_ocean
        ColorPalette.SKY -> R.string.palette_sky
        ColorPalette.AMBER -> R.string.palette_amber
        ColorPalette.PINK -> R.string.palette_pink
        ColorPalette.VIOLET -> R.string.palette_violet
        ColorPalette.GRAPHITE -> R.string.palette_graphite
    }
)

/**
 * [options] two a row, all as wide, an odd last one over both columns; one a row where a name can't
 * stay whole in half of it, as with larger text on a narrow phone.
 */
@Composable
private fun TwoInRow(options: @Composable () -> Unit) {
    Layout(options) { measurables, constraints ->
        val gap = OptionGap.roundToPx()
        val width = constraints.maxWidth
        val half = (width - gap) / 2
        val inRow = if (measurables.all { it.minIntrinsicWidth(Constraints.Infinity) <= half }) 2 else 1
        val rows = measurables.chunked(inRow) { row ->
            row.map { it.measure(Constraints.fixedWidth(if (row.size == 2) half else width)) }
        }
        layout(width, rows.sumOf { it.first().height } + gap * rows.lastIndex) {
            var y = 0
            for (row in rows) {
                row.forEachIndexed { place, option -> option.placeRelative((half + gap) * place, y) }
                y += row.first().height + gap
            }
        }
    }
}

// A palette's option: its accent as the current theme draws it, as it is in minimal colors too.
@Composable
private fun PaletteOption(palette: ColorPalette, line: String? = null, onChoose: (ColorPalette) -> Unit) {
    Option(
        name = palette.label(),
        line = line,
        swatch = palette.colors().accent.tone,
        selected = !ColorMode.minimal && ColorMode.palette.drawn == palette,
        tag = "colors_${palette.name}",
    ) {
        onChoose(palette)
    }
}

// The chosen one is filled with its color, the accent, so the tick takes its swatch's place; what's
// on it reads on it. The others are outlined.
@Composable
private fun Option(
    name: String,
    line: String?,
    swatch: Color,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val share = chosenShare(selected)
    val content = choiceColor(share)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .choiceFrame(share, SoftOutline, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(SwatchSize), contentAlignment = Alignment.Center) {
            Box(Modifier.size(SwatchSize).alpha(1f - share).background(swatch, CircleShape))
            ChoiceTick(share, content)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge.copy(color = content, fontWeight = FontWeight.Bold),
            )
            if (line != null) {
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall.copy(color = choiceColor(share, off = Gray)),
                )
            }
        }
    }
}

private val Accents = listOf(
    ColorPalette.NIVY,
    ColorPalette.OCEAN,
    ColorPalette.SKY,
    ColorPalette.VIOLET,
    ColorPalette.PINK,
    ColorPalette.GRAPHITE,
    ColorPalette.AMBER,
)

private val OptionGap = 8.dp
private val SwatchSize = 24.dp
