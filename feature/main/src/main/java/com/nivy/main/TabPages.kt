package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nivy.design.system.glass.glassPage
import com.nivy.design.system.motion.FadeThrough
import com.nivy.wallet.data.model.MainTab

/**
 * The main screen's pages, [tab]'s showing, each drawn by [page]. Changing tabs, the old page fades
 * out first, then the new one fades in, growing to its size from a little smaller: Material's fade
 * through, for pages that don't lie side by side or one above another. A fifth of a second, all
 * told.
 *
 * A page draws straight into the screen's box, not into one of its own: its dialogs and menus
 * stack with the screen's bottom bar, over it. What fades and grows is the page's content, which
 * takes the modifier [page] is given: that content is also what the bar's glass blurs.
 */
@Composable
internal fun BoxWithConstraintsScope.TabPages(
    tab: MainTab,
    page: @Composable BoxWithConstraintsScope.(MainTab, Modifier) -> Unit,
) {
    FadeThrough(target = tab) { shown, content -> page(shown, Modifier.glassPage().then(content)) }
}
