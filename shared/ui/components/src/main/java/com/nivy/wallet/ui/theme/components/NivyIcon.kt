package com.nivy.wallet.ui.theme.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * One of the app's own icons, drawn [size] big in the middle of its box: the size's own, unless
 * [modifier] gives it another or there's less room. They're one set, drawn alike, so at the same
 * size each looks as big as the others and none needs a size of its own. The icons people pick for
 * their accounts and categories aren't of it: ItemIconS and ItemIconM draw those.
 */
@Composable
fun NivyIcon(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    size: IconSize = IconSize.Medium,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    contentDescription: String? = null,
) {
    Icon(
        modifier = modifier
            .size(size.box)
            .requiredSize(size.drawn),
        painter = painterResource(id = icon),
        contentDescription = contentDescription,
        tint = tint,
    )
}

/** The sizes the app's own icons come in, and each one's box. */
enum class IconSize(internal val drawn: Dp, internal val box: Dp = 32.dp) {
    /** In a small label, as "Left out" on a transaction. */
    Small(drawn = 16.dp, box = 16.dp),

    /** Beside a text, in a button, a chip or a field, and a chosen item's tick: most icons. */
    Medium(drawn = 20.dp),

    /** On its own, in a round button or a tab, and at the start of a menu's or a settings row. */
    Large(drawn = 24.dp),

    /** Over an empty page's text: a drawing of its own, `_l`, its lines thinner on a bigger icon. */
    Page(drawn = 48.dp, box = 48.dp),
}
