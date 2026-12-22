package com.nivy.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.base.model.ColorPalette
import com.nivy.design.system.colors.Black
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.colors
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.shapes.SoftOutline
import com.nivy.design.utils.thenIf
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import java.util.UUID

/**
 * The Colors setting's choices, each with its colors: Nivy's palette, the wallpaper's where
 * Android gives its colors, the palettes of several colors, the single accents, and minimal
 * colors. Choosing one closes it.
 */
@Composable
internal fun BoxWithConstraintsScope.ChooseColorsModal(
    visible: Boolean,
    dismiss: () -> Unit,
    onChoosePalette: (ColorPalette) -> Unit,
    onChooseMinimal: () -> Unit,
) {
    NivyModal(id = ModalId, visible = visible, dismiss = dismiss, primaryAction = { }) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(text = stringResource(R.string.colors))
        Spacer(Modifier.height(12.dp))

        val choose = { palette: ColorPalette ->
            onChoosePalette(palette)
            dismiss()
        }
        PaletteOption(ColorPalette.NIVY, onChoose = choose)
        if (ColorMode.wallpaper != null) {
            PaletteOption(
                palette = ColorPalette.WALLPAPER,
                subtitle = stringResource(R.string.colors_from_wallpaper),
                onChoose = choose,
            )
        }
        Section(stringResource(R.string.colors_palettes))
        Palettes.forEach { PaletteOption(it, onChoose = choose) }
        Section(stringResource(R.string.colors_accents))
        Accents.forEach { PaletteOption(it, onChoose = choose) }

        Spacer(Modifier.height(8.dp))
        Option(
            name = stringResource(R.string.colors_minimal),
            subtitle = stringResource(R.string.colors_minimal_description),
            swatches = listOf(if (ColorMode.dark) White else Black, Gray),
            selected = ColorMode.minimal,
            tag = "colors_minimal",
        ) {
            onChooseMinimal()
            dismiss()
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** The palette's name, as the settings show it. */
@Composable
@ReadOnlyComposable
internal fun ColorPalette.label(): String = stringResource(
    when (this) {
        ColorPalette.NIVY -> R.string.palette_nivy
        ColorPalette.WALLPAPER -> R.string.palette_wallpaper
        ColorPalette.OCEAN -> R.string.palette_ocean
        ColorPalette.SUNSET -> R.string.palette_sunset
        ColorPalette.SKY -> R.string.palette_sky
        ColorPalette.AMBER -> R.string.palette_amber
        ColorPalette.PINK -> R.string.palette_pink
        ColorPalette.VIOLET -> R.string.palette_violet
        ColorPalette.GRAPHITE -> R.string.palette_graphite
    }
)

// A palette's row: its colors as the current theme draws them, as they are in minimal colors too.
@Composable
private fun PaletteOption(palette: ColorPalette, subtitle: String? = null, onChoose: (ColorPalette) -> Unit) {
    val colors = palette.colors()
    val swatches = when (palette) {
        in Accents -> listOf(colors.accent, colors.third)
        // Its accent is its second color too.
        ColorPalette.WALLPAPER -> listOf(colors.accent, colors.third, colors.fourth)
        else -> listOf(colors.accent, colors.second, colors.third, colors.fourth)
    }
    Option(
        name = palette.label(),
        subtitle = subtitle,
        swatches = swatches.map { it.tone },
        selected = !ColorMode.minimal && ColorMode.palette == palette,
        tag = "colors_${palette.name}",
    ) {
        onChoose(palette)
    }
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(12.dp))
    Text(
        // Over the options' names, past the tick's room.
        modifier = Modifier.padding(horizontal = 60.dp, vertical = 4.dp),
        text = title,
        style = MaterialTheme.typography.bodySmall.copy(color = Gray, fontWeight = FontWeight.Bold),
    )
}

// The chosen one is filled with the accent and has a tick before its name, the tick, the name and the
// line under it readable on it; its colors sit on a patch of the dialog's color, so the accent's own
// swatch still shows. The others are outlined, 8 dp apart. Every option keeps the tick's
// room, so the names line up.
@Composable
private fun Option(
    name: String,
    subtitle: String?,
    swatches: List<Color>,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val content = if (selected) readableTint(Nivy, White) else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .padding(horizontal = 24.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clip(shape)
            .then(if (selected) Modifier.background(Nivy, shape) else Modifier.border(SoftOutline, shape))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(start = 4.dp, top = 12.dp, end = 16.dp, bottom = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The tick's room, of no height: the tick is centered on the name and the rows
                // stay as tall.
                Box(Modifier.width(32.dp).height(0.dp), contentAlignment = Alignment.Center) {
                    if (selected) {
                        NivyIcon(
                            modifier = Modifier.wrapContentHeight(unbounded = true),
                            icon = R.drawable.ic_check,
                            tint = content,
                        )
                    }
                }
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge.copy(color = content, fontWeight = FontWeight.Bold),
                )
            }
            if (subtitle != null) {
                Text(
                    modifier = Modifier.padding(start = 32.dp),
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(color = if (selected) content else Gray),
                )
            }
        }
        // The patch, drawn 6 dp out around the swatches, outside their room: the rows stay as tall.
        val well = MaterialTheme.colorScheme.surface
        Row(
            modifier = Modifier.thenIf(selected) {
                drawBehind {
                    val inset = 6.dp.toPx()
                    val wellSize = Size(size.width + 2 * inset, size.height + 2 * inset)
                    drawRoundRect(
                        color = well,
                        topLeft = Offset(-inset, -inset),
                        size = wellSize,
                        cornerRadius = CornerRadius(wellSize.height / 2),
                    )
                }
            },
        ) {
            swatches.forEachIndexed { index, swatch ->
                if (index > 0) Spacer(Modifier.width(6.dp))
                Box(Modifier.size(SwatchSize).background(swatch, CircleShape))
            }
        }
    }
}

// The palettes of several colors, and the single accents.
private val Palettes = listOf(ColorPalette.OCEAN, ColorPalette.SUNSET)
private val Accents = listOf(
    ColorPalette.SKY,
    ColorPalette.AMBER,
    ColorPalette.PINK,
    ColorPalette.VIOLET,
    ColorPalette.GRAPHITE,
)

private val SwatchSize = 20.dp
private val ModalId = UUID.randomUUID()
