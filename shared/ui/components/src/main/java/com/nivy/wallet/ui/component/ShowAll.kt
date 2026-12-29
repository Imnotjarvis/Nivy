package com.nivy.wallet.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nivy.ui.R
import com.nivy.wallet.ui.edit.core.EditorChip
import com.nivy.wallet.utils.formatInt

/**
 * What's shown of a list that can be long: all of it when it's [whole] or has five at most, else its
 * first four, over the chip that shows the rest ([ShowAllChip]).
 */
fun <T> shownOf(items: List<T>, whole: Boolean): List<T> =
    if (whole || items.size <= MaxShown) items else items.take(MaxShown - 1)

private const val MaxShown = 5

/** Shows a list of [count] whole: outlined on the page, or [onPanel] in the page's color. */
@Composable
fun ShowAllChip(
    count: Int,
    modifier: Modifier = Modifier,
    onPanel: Boolean = false,
    onClick: () -> Unit,
) {
    EditorChip(
        modifier = modifier,
        text = stringResource(R.string.import_show_all, formatInt(count.toLong())),
        icon = R.drawable.ic_expandarrow,
        onPanel = onPanel,
        onClick = onClick,
    )
}
