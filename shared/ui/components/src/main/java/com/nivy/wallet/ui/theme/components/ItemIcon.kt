package com.nivy.wallet.ui.theme.components

import android.annotation.SuppressLint
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.utils.thenIf
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon

@Composable
fun ItemIconMDefaultIcon(
    iconName: String?,
    @DrawableRes defaultIcon: Int,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface
) = ItemIcon(iconName, defaultIcon, size = "m", side = 48.dp, tint, modifier)

@Composable
fun ItemIconSDefaultIcon(
    iconName: String?,
    @DrawableRes defaultIcon: Int,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface
) = ItemIcon(iconName, defaultIcon, size = "s", side = 32.dp, tint, modifier)

@Composable
fun ItemIconS(
    iconName: String?,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface
) = ItemIcon(iconName, defaultIcon = null, size = "s", side = 32.dp, tint, modifier)

// The custom icon, [side] big, or where there's none the default one, at its own size.
@Composable
private fun ItemIcon(
    iconName: String?,
    @DrawableRes defaultIcon: Int?,
    size: String,
    side: Dp,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // Looked up once per name and size, not on each recomposition of each list row.
    val icon = remember(iconName, size) { iconRes(context, iconName, size) }

    if (icon != null) {
        Image(
            // The newer icons are drawn inside their box, 4 dp from each side.
            modifier = modifier
                .size(side)
                .thenIf(icon.newFormat) { padding(all = 4.dp) },
            painter = painterResource(id = icon.id),
            colorFilter = ColorFilter.tint(tint),
            alignment = Alignment.Center,
            contentScale = if (icon.newFormat) ContentScale.Fit else ContentScale.None,
            contentDescription = iconName ?: "item icon"
        )
    } else if (defaultIcon != null) {
        Icon(
            modifier = modifier,
            painter = painterResource(id = defaultIcon),
            contentDescription = null,
            tint = tint
        )
    }
}

@DrawableRes
@Composable
fun getCustomIconIdS(
    iconName: String?,
    @DrawableRes defaultIcon: Int
): Int {
    val context = LocalContext.current
    return remember(iconName) { iconRes(context, iconName, "s")?.id } ?: defaultIcon
}

/** A custom icon's drawable; [newFormat] for the icons named by their file, not by "ic_custom_". */
private data class IconRes(@DrawableRes val id: Int, val newFormat: Boolean)

// Icons are looked up by name: the names come from data (and keep.xml keeps the files). The old
// format is ic_custom_<name>_<size>; the newer icons go by their own name. getIdentifier gives 0
// for a name it doesn't know.
@SuppressLint("DiscouragedApi")
private fun iconRes(context: Context, iconName: String?, size: String): IconRes? {
    val name = iconName?.replace(" ", "")?.trim()?.lowercase() ?: return null
    val resources = context.resources
    val oldFormat = resources.getIdentifier("ic_custom_${name}_$size", "drawable", context.packageName)
    if (oldFormat != 0) return IconRes(oldFormat, newFormat = false)
    val newFormat = resources.getIdentifier(name, "drawable", context.packageName)
    return if (newFormat != 0) IconRes(newFormat, newFormat = true) else null
}
