package com.nivy.home

import com.nivy.wallet.ui.theme.components.TabHeaderTop
import com.nivy.wallet.ui.theme.components.TabHeaderHeight
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nivy.design.utils.LocalScreenSize
import com.nivy.design.utils.thenIf
import com.nivy.design.utils.clickableNoIndication
import com.nivy.design.utils.colorLerp
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.design.utils.statusBarInset
import com.nivy.design.utils.toDensityPx
import com.nivy.navigation.CategoriesScreen
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.navigation.LoansScreen
import com.nivy.navigation.PlannedPaymentsScreen
import com.nivy.navigation.SearchScreen
import com.nivy.navigation.SettingsScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.modal.AddModalBackHandling
import java.util.UUID
import kotlin.math.roundToInt
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import com.nivy.design.system.glass.glassOverlay
import com.nivy.design.system.glass.glassPane
import com.nivy.design.system.motion.AppearRiseFraction
import com.nivy.design.system.motion.CoveredDimAlpha
import com.nivy.design.system.motion.PanelSolidAt
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.design.utils.consumeClicks
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics

/**
 * Home's menu under the arrow at its top end: a panel from the top, as tall as its content, over
 * Home, which dims. Like a dialog, it comes and goes in 200 ms, dropping a little as it
 * comes in: solid first, then its content fades in on it, so that Home never shows through it. The
 * arrow stays where it is and turns to point up: the menu closes from where it opened, as from the
 * dim and Back.
 *
 * The arrow is drawn beside Home's content, not in it, to stay over the panel: [arrowModifier] is
 * the content's own, so that the arrow fades and grows with it as the main screen changes tabs.
 */
@Composable
fun BoxWithConstraintsScope.MoreMenu(
    expanded: Boolean,
    // Whether Home's header is expanded, at the list's top: the button collapses with it.
    headerExpanded: Boolean,

    setExpanded: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    arrowModifier: Modifier = Modifier,
) {
    val screenSize = LocalScreenSize.current

    val progress = animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = appearTween(),
        label = "more_menu",
    )
    val shown by remember { derivedStateOf { progress.value > 0f } }

    val nav = navigation()
    val searchLabel = stringResource(R.string.search_transactions)

    // 24 dp from the edge, as the page's text is from the other one; the button is as wide as the
    // header's row is tall, and centered on it, as the tabs' buttons are on theirs.
    val xButtonEnd = screenSize.width - 24.dp.toDensityPx()
    val yButtonMiddle = TabHeaderTop.toDensityPx() + statusBarInset() + (TabHeaderHeight / 2).toDensityPx()

    // As the list scrolls the button shrinks and fades with the header, as the pie chart's add
    // button does, keeping its right edge and middle; then it goes, and the month takes its room.
    val headerShown = animateFloatAsState(
        targetValue = if (headerExpanded) 1f else 0f,
        animationSpec = headerSpring(),
        label = "more_menu_button",
    )
    val buttonShown by remember { derivedStateOf { headerShown.value > 0f } }

    if (shown) {
        // The dim and the panel read the animated value while drawing, not in composition.
        // Under glass the dim, the panel and the arrow are the screen's overlays, stacked as they are
        // here: the panel blurs Home as it is under the dim.
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .glassOverlay(DimZIndex)
                .drawBehind { drawRect(Color.Black, alpha = CoveredDimAlpha * progress.value) }
                // No ripple: on the dim it would wash over the whole screen as the menu closes.
                .clickable(interactionSource = null, indication = null, enabled = expanded) {
                    setExpanded(false)
                }
                .zIndex(DimZIndex)
        )

        val panelColor = MaterialTheme.colorScheme.surfaceVariant
        Column(
            modifier = modifier
                .fillMaxWidth()
                .glassOverlay(PanelZIndex)
                // Drops a little as it comes in, as dialogs rise. The panel turns solid in its first
                // frames and only then does its content fade in on it: fading in together, Home's
                // colors showed through both, as a flash.
                .graphicsLayer {
                    translationY = -(1f - progress.value) * AppearRiseFraction * screenSize.height
                }
                .glassPane(
                    color = panelColor,
                    shape = ShapeBottom,
                    alpha = { (progress.value / PanelSolidAt).coerceIn(0f, 1f) },
                    moving = { progress.value },
                )
                .consumeClicks(rememberInteractionSource())
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .graphicsLayer { alpha = ((progress.value - PanelSolidAt) / (1f - PanelSolidAt)).coerceIn(0f, 1f) }
                .zIndex(PanelZIndex)
        ) {
            val modalId = remember {
                UUID.randomUUID()
            }

            AddModalBackHandling(
                modalId = modalId,
                visible = expanded
            ) {
                setExpanded(false)
            }

            Content()
        }
    }

    if (buttonShown) {
        // In a box as big as the page, which is what grows about the screen's middle.
        Box(
            modifier = arrowModifier
                .fillMaxSize()
                // Over the panel also while it leaves.
                .thenIf(shown) {
                    zIndex(ArrowZIndex).glassOverlay(ArrowZIndex)
                }
        ) {
            CircleButtonFilled(
                modifier = Modifier
                    // Read while laying out and drawing, so that the collapse doesn't recompose Home.
                    .layout { measurable, _ ->
                        val size = (TabHeaderHeight.toPx() * headerShown.value.coerceAtLeast(0f)).roundToInt()
                        val placeable = measurable.measure(Constraints.fixed(size, size))

                        layout(placeable.width, placeable.height) {
                            placeable.place(
                                x = (xButtonEnd - size).roundToInt(),
                                y = (yButtonMiddle - size / 2f).roundToInt(),
                            )
                        }
                    }
                    .graphicsLayer {
                        alpha = headerShown.value.coerceIn(0f, 1f)
                        rotationZ = -180f * progress.value
                    }
                    // Search is on Home, pulled down from the list's top: screen readers also reach it here.
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(searchLabel) {
                                nav.navigateTo(SearchScreen)
                                true
                            }
                        )
                    }
                    .testTag("home_more_menu_arrow"),
                backgroundColor = colorLerp(
                    MaterialTheme.colorScheme.surfaceVariant,
                    MaterialTheme.colorScheme.surface,
                    progress.value
                ),
                icon = R.drawable.ic_expandarrow
            ) {
                setExpanded(!expanded)
            }
        }
    }
}

// The menu over Home, and over the main screen's bar: its dim, its panel on it, the arrow over both.
private const val DimZIndex = 500f
private const val PanelZIndex = 510f
private const val ArrowZIndex = 520f

/** A panel from the top rounds only its bottom corners, on the app's radius. */
private val ShapeBottom: Shape
    get() = RoundedCornerShape(bottomStart = AppCornerRadius.value, bottomEnd = AppCornerRadius.value)

@Composable
private fun ColumnScope.Content() {
    // The title beside the arrow, where Home's header row is: as tall as the arrow, so that both
    // center alike.
    Box(
        modifier = Modifier
            .padding(top = TabHeaderTop, start = 24.dp)
            .height(TabHeaderHeight),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = stringResource(R.string.quick_access),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        )
    }

    Spacer(Modifier.height(8.dp))

    QuickAccess()

    Spacer(Modifier.height(24.dp))
}

// One row of buttons, the outer ones 24 dp from the sides, as the title and the arrow are, the
// others evenly between them. Budget and Trends are the main screen's tabs; the theme is in
// Settings, Reports on Trends.
@Composable
private fun QuickAccess() {
    val nav = navigation()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        MoreMenuButton(
            icon = R.drawable.home_more_menu_settings,
            label = stringResource(R.string.settings)
        ) {
            nav.navigateTo(SettingsScreen)
        }

        MoreMenuButton(
            icon = R.drawable.home_more_menu_categories,
            label = stringResource(R.string.categories)
        ) {
            nav.navigateTo(CategoriesScreen)
        }

        MoreMenuButton(
            icon = R.drawable.home_more_menu_planned_payments,
            label = stringResource(R.string.planned_payments)
        ) {
            nav.navigateTo(PlannedPaymentsScreen)
        }

        MoreMenuButton(
            icon = R.drawable.home_more_menu_loans,
            label = stringResource(R.string.loans),
        ) {
            nav.navigateTo(LoansScreen)
        }
    }
}

@Composable
private fun MoreMenuButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit
) {
    // As wide as its circle, so that a row spaces the circles evenly; the label spreads past it,
    // centered under it.
    Column(
        modifier = Modifier.width(ButtonSize),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircleButtonFilled(
            modifier = Modifier.size(ButtonSize),
            icon = icon,
            backgroundColor = MaterialTheme.colorScheme.surface,
            tint = MaterialTheme.colorScheme.onSurface,
            clickAreaPadding = 14.dp,
            onClick = onClick
        )

        Spacer(Modifier.height(8.dp))

        Text(
            modifier = Modifier
                .wrapContentWidth(unbounded = true)
                .defaultMinSize(minWidth = 92.dp)
                .clickableNoIndication(rememberInteractionSource()) {
                    onClick()
                },
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
        )
    }
}

// A button's circle: its 24 dp icon with 14 dp around it.
private val ButtonSize = 52.dp

@Preview
@Composable
private fun BoxWithConstraintsScope.Preview_Expanded() {
    NivyMaterial3Preview {
        MoreMenu(
            expanded = true,
            headerExpanded = true,
            setExpanded = {
            },
        )
    }
}

@Preview
@Composable
private fun BoxWithConstraintsScope.Preview() {
    NivyMaterial3Preview {
        var expanded by remember { mutableStateOf(false) }

        MoreMenu(
            expanded = expanded,
            headerExpanded = true,
            setExpanded = {
                expanded = it
            },
        )
    }
}
