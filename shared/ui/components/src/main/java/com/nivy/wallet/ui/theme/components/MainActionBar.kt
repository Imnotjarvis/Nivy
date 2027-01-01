package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.utils.bottomFade
import com.nivy.design.utils.bottomFadeHeight

/**
 * A page's main action at its foot, at the end, where a thumb reaches it: floating over the page,
 * which fades out at the screen's edge, as it does at the top ([bottomFade]). What leaves the page is
 * the arrow in its header ([PageHeader]).
 */
@Composable
fun BoxWithConstraintsScope.MainActionBar(
    modifier: Modifier = Modifier,
    bottomInset: Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
    action: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .align(Alignment.BottomCenter)
            .bottomFade(MaterialTheme.colorScheme.background, bottomFadeHeight())
            .padding(bottom = bottomInset)
            .padding(horizontal = 24.dp)
            .padding(bottom = 16.dp)
            .fillMaxWidth(),
        contentAlignment = Alignment.CenterEnd,
    ) {
        action()
    }
}
