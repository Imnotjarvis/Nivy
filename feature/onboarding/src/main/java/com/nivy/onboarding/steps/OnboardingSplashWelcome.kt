package com.nivy.onboarding.steps

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.util.lerp
import com.nivy.design.utils.LocalScreenSize
import com.nivy.wallet.utils.springBounceSlow
import com.nivy.design.utils.toDensityDp
import com.nivy.design.utils.toDensityPx
import com.nivy.onboarding.OnboardingState
import com.nivy.ui.R
import com.nivy.design.system.colors.Gray
import com.nivy.wallet.ui.theme.components.NivyIcon
import kotlin.math.roundToInt
import androidx.compose.material3.MaterialTheme

@Composable
internal fun BoxWithConstraintsScope.OnboardingSplashWelcome(
    onboardingState: OnboardingState,
    onStart: () -> Unit,
) {
    val transition = updateTransition(
        targetState = onboardingState,
        label = "Splash"
    )

    // The mark is square: 96 dp as the app starts (the splash's size, splash_mark), then 64 dp.
    val logoSize by transition.animateSize("logoSize", splash = 96.dp, welcome = 64.dp)

    val screenSize = LocalScreenSize.current

    val spacerTop by transition.animateSize(
        label = "spacerTop",
        splash = (screenSize.height / 2f - logoSize.toDensityPx() / 2f).toDensityDp(),
        welcome = 56.dp,
    )

    val percentTransition by transition.animateFloat({ springBounceSlow() }, label = "percentTransition") {
        if (it == OnboardingState.SPLASH) 0f else 1f
    }

    val marginTextTop by transition.animateSize("marginTextTop", splash = 64.dp, welcome = 40.dp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .systemBarsPadding()
            .navigationBarsPadding()
    ) {
        Spacer(Modifier.height(spacerTop))

        Image(
            modifier = Modifier
                .size(logoSize)
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)

                    val xSplash = screenSize.width / 2f - placeable.width / 2
                    val xWelcome = PageEdge.toPx()

                    layout(placeable.width, placeable.height) {
                        placeable.placeRelative(
                            x = lerp(xSplash, xWelcome, percentTransition).roundToInt(),
                            y = 0,
                        )
                    }
                },
            painter = painterResource(id = R.drawable.nivy_logo),
            contentScale = ContentScale.FillBounds,
            contentDescription = null
        )

        Spacer(Modifier.height(marginTextTop))

        Text(
            modifier = Modifier.animateXCenterToLeft(
                screenWidth = screenSize.width,
                percentTransition = percentTransition
            ),
            text = "Nivy",
            style = MaterialTheme.typography.headlineMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold
            )
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            modifier = Modifier.animateXCenterToLeft(
                screenWidth = screenSize.width,
                percentTransition = percentTransition
            ),
            text = stringResource(R.string.your_personal_money_manager),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
        )

        WelcomeSection(
            percentTransition = percentTransition,
            onStart = onStart
        )
    }
}

// A size isn't worked out from percentTransition: that spring stops within 1% of its end, and the mark would jump
// its last 3 dp.
@Composable
private fun Transition<OnboardingState>.animateSize(label: String, splash: Dp, welcome: Dp): State<Dp> =
    animateDp({ springBounceSlow() }, label) { if (it == OnboardingState.SPLASH) splash else welcome }

private fun Modifier.animateXCenterToLeft(
    screenWidth: Int,
    percentTransition: Float
): Modifier {
    return this.layout { measurable, constraints ->
        // Text that needs more than a line ends as far from the screen's edge as it starts.
        val placeable = measurable.measure(constraints.offset(horizontal = -2 * PageEdge.roundToPx()))

        layout(placeable.width, placeable.height) {
            val xSplash = screenWidth / 2f - placeable.width / 2
            val xWelcome = PageEdge.toPx()

            placeable.placeRelative(
                x = lerp(xSplash, xWelcome, percentTransition).roundToInt(),
                y = 0
            )
        }
    }
}

@Composable
private fun WelcomeSection(
    percentTransition: Float,
    onStart: () -> Unit
) {
    if (percentTransition > 0.01f) {
        Column(
            modifier = Modifier
                .alpha(percentTransition),
        ) {
            Spacer(Modifier.height(16.dp))
            Spacer(Modifier.weight(1f))

            KeptOnThisPhone()

            Spacer(Modifier.height(16.dp))

            StartButton(
                icon = R.drawable.ic_arrow_right,
                text = stringResource(R.string.get_started),
                textColor = MaterialTheme.colorScheme.onSurface,
                backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                onStart()
            }

            Spacer(Modifier.weight(3f))
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun KeptOnThisPhone() {
    Text(
        modifier = Modifier.padding(horizontal = PageEdge),
        text = stringResource(R.string.kept_on_this_phone),
        style = MaterialTheme.typography.labelMedium.copy(
            color = Gray,
            fontWeight = FontWeight.ExtraBold
        )
    )

    Spacer(Modifier.height(4.dp))

    Text(
        modifier = Modifier.padding(horizontal = PageEdge),
        text = stringResource(R.string.your_data_stays_on_this_device),
        style = MaterialTheme.typography.labelMedium.copy(
            color = Gray,
            fontWeight = FontWeight.Medium
        )
    )
}

@Composable
private fun StartButton(
    @DrawableRes icon: Int,
    text: String,
    textColor: Color,
    backgroundColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(backgroundColor, MaterialTheme.shapes.medium)
            .clickable {
                onClick()
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(20.dp))

        NivyIcon(
            icon = icon,
            tint = textColor
        )

        Spacer(Modifier.width(16.dp))

        Text(
            modifier = Modifier.padding(vertical = 20.dp),
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = textColor,
                fontWeight = FontWeight.ExtraBold
            )
        )

        Spacer(Modifier.width(20.dp))
    }
}

private val PageEdge = 24.dp
