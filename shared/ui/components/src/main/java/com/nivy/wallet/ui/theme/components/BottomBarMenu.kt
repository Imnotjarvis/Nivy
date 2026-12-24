package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nivy.base.model.BottomBarStyle
import com.nivy.design.system.shapes.AppBottomBar

// The menu the main screen's + opens over the bottom bar, in a file of its own: TabsBottomBar.kt
// holds the bar, its tabs and its +, and MenuPanel.kt the panel it's in, which Home's menu shares.

/**
 * What the + button ([BottomBarFab]) opens over [TabsBottomBar], [shown] from 0, closed, to 1,
 * open, and [open] until it starts to close: a [MenuPanel] of rows ([MenuRow]) as wide as its widest
 * one, its bottom on the bar's top and its end on the bar's: the pill's end, or the classic +'s. It's
 * never wider than the screen less the bar's side margin each side, where a long name wraps, and its
 * top stays 16 dp below the status bar: past that, its rows scroll inside it. It grows out of its
 * bottom end corner, by the +.
 *
 * [modifier] is the panel's.
 */
@Composable
fun BoxWithConstraintsScope.BottomBarMenu(
    shown: () -> Float,
    open: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val margin = when (AppBottomBar.style) {
        BottomBarStyle.PILL -> pillSideMargin(maxWidth)
        BottomBarStyle.CLASSIC -> FabEndMargin
    }
    MenuPanel(
        shown = shown,
        open = open,
        corner = Alignment.BottomEnd,
        modifier = Modifier
            .zIndex(MenuZIndex)
            .navigationBarsPadding()
            .statusBarsPadding()
            .padding(start = margin, top = MenuTopMargin, end = margin, bottom = AppBottomBar.style.barHeight)
            .then(modifier),
        content = content,
    )
}

// The menu's room under the status bar.
private val MenuTopMargin = 16.dp
