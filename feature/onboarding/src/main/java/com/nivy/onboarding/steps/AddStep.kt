package com.nivy.onboarding.steps

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.navigation.rememberOnBack
import com.nivy.onboarding.components.OnboardingProgressSlider
import com.nivy.onboarding.components.OnboardingToolbar
import com.nivy.onboarding.components.Suggestions
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.GradientCutBottom
import com.nivy.wallet.ui.theme.components.OnboardingButton

/**
 * A step that adds the person's own accounts or categories: its [title], the [rows] of those
 * [added], by name, and [suggestions] of more, by name too, each with what adds it. While none is
 * added it shows a [picture] and which [step] it is, and can be skipped; with one, a button goes on,
 * or finishes from the [last] step.
 */
@ExperimentalFoundationApi
@Composable
internal fun BoxWithConstraintsScope.AddStep(
    title: String,
    picture: Painter,
    step: Int,
    stepColor: Color,
    last: Boolean,
    added: List<String>,
    suggestions: Map<String, () -> Unit>,
    onAddNew: () -> Unit,
    onSkip: () -> Unit,
    onNext: () -> Unit,
    rows: @Composable () -> Unit,
) {
    val onBack = rememberOnBack()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = WindowInsets.navigationBars.asPaddingValues(),
    ) {
        stickyHeader {
            OnboardingToolbar(
                modifier = Modifier.statusBarsPadding(),
                hasSkip = added.isEmpty(),
                onBack = { onBack() },
                onSkip = onSkip
            )
        }

        item {
            Column {
                Spacer(Modifier.height(8.dp))

                Text(
                    modifier = Modifier.padding(horizontal = 32.dp),
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.ExtraBold
                    )
                )

                if (added.isEmpty()) {
                    Spacer(Modifier.height(16.dp))

                    Image(
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        painter = picture,
                        contentDescription = null
                    )

                    OnboardingProgressSlider(
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        selectedStep = step,
                        stepsCount = 4,
                        selectedColor = stepColor
                    )

                    Spacer(Modifier.height(48.dp))
                } else {
                    Spacer(Modifier.height(24.dp))
                    rows()
                    Spacer(Modifier.height(20.dp))
                }

                Text(
                    modifier = Modifier.padding(horizontal = 32.dp),
                    text = stringResource(R.string.suggestions),
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.ExtraBold
                    )
                )

                Spacer(Modifier.height(16.dp))

                val names = added.map { it.lowercase() }
                Suggestions(
                    suggestions = suggestions.filterKeys { it.lowercase() !in names },
                    onAddNew = onAddNew,
                )

                Spacer(Modifier.height(96.dp))
            }
        }
    }

    GradientCutBottom(
        height = 96.dp
    )

    if (added.isNotEmpty()) {
        OnboardingButton(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),

            text = stringResource(if (last) R.string.finish else R.string.next),
            textColor = White,
            backgroundColor = Nivy,
            hasNext = !last,
            enabled = true,
            onClick = onNext,
        )
    }
}
