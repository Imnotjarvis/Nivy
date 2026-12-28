package com.nivy.onboarding.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.gradientCutBackgroundBottom
import com.nivy.wallet.ui.theme.components.BackArrow
import com.nivy.wallet.ui.theme.components.PageHeaderTop
import com.nivy.wallet.ui.theme.components.SkipButton

/**
 * An onboarding step's bar, where every page has its header: back at the start and, where the step can
 * be skipped, Skip at the end. It's as tall without Skip, so nothing moves from one step to the next.
 */
@Composable
internal fun OnboardingToolbar(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSkip: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .gradientCutBackgroundBottom(MaterialTheme.colorScheme.background, paddingBottom = 16.dp)
            .padding(start = 24.dp, top = PageHeaderTop, end = 24.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackArrow(onBack)

        if (onSkip != null) SkipButton(onSkip)
    }
}
