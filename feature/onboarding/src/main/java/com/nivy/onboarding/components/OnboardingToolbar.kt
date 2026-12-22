package com.nivy.onboarding.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.wallet.NivyComponentPreview
import com.nivy.ui.R
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.gradientCutBackgroundBottom
import com.nivy.wallet.ui.theme.components.BackButton
import com.nivy.design.system.shapes.PillShape
import androidx.compose.material3.MaterialTheme

/** An onboarding step's bar: back at the start and, where the step can be skipped, Skip at the end. */
@Composable
internal fun OnboardingToolbar(
    hasSkip: Boolean,

    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSkip: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .gradientCutBackgroundBottom(MaterialTheme.colorScheme.background, paddingBottom = 16.dp)
            .padding(top = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(24.dp))

        BackButton(modifier = Modifier.testTag("toolbar_back"), onClick = onBack)

        if (hasSkip) {
            Spacer(Modifier.weight(1f))

            Text(
                modifier = Modifier
                    .clip(PillShape)
                    .clickable {
                        onSkip()
                    }
                    .padding(all = 16.dp), // enlarge click area
                text = stringResource(R.string.skip),
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = Gray,
                    fontWeight = FontWeight.Bold
                )
            )

            Spacer(Modifier.width(32.dp))
        }
    }
}

@Preview
@Composable
private fun Preview() {
    NivyComponentPreview {
        OnboardingToolbar(
            hasSkip = true,
            onBack = {}
        ) {
        }
    }
}
