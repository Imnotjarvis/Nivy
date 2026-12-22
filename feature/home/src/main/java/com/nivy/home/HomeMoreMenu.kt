package com.nivy.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nivy.design.system.motion.CoveredDimAlpha
import com.nivy.design.system.motion.appearTween
import com.nivy.design.utils.colorLerp
import com.nivy.design.utils.thenIf
import com.nivy.navigation.CategoriesScreen
import com.nivy.navigation.InsightsScreen
import com.nivy.navigation.LoansScreen
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.navigation.PlannedPaymentsScreen
import com.nivy.navigation.SearchScreen
import com.nivy.navigation.SettingsScreen
import com.nivy.navigation.navigation
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.MenuPanel
import com.nivy.wallet.ui.theme.components.MenuRow
import com.nivy.wallet.ui.theme.components.PageHeaderHeight
import com.nivy.wallet.ui.theme.components.PageHeaderTop
import com.nivy.wallet.ui.theme.modal.AddModalBackHandling
import java.util.UUID

/**
 * Home's quick access, opened by the round button at the start of its header: the screens it
 * reaches, a row each, in the add menu's panel, over Home, which dims. Like a dialog, it comes and
 * goes in 200 ms: the panel grows down out of the button's corner, as the add menu grows up out of
 * the +'s, and the button turns a quarter turn, as the + turns into an x. The button stays where it
 * is, over the panel, and closes the menu from where it opened it, as the dim and Back do.
 * The button and panel follow the header as Home scrolls.
 *
 * The button is drawn beside Home's content, not in it, to stay over the menu: [buttonModifier] is
 * the content's own, so that the button fades and grows with it as the main screen changes tabs.
 * [modifier] is the panel's. Insights has a row only once an OpenRouter key has been added:
 * [insights] says whether one has.
 */
@Composable
fun BoxWithConstraintsScope.MoreMenu(
    expanded: Boolean,
    setExpanded: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    buttonModifier: Modifier = Modifier,
    insights: Boolean = false,
) {
    val progress = animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = appearTween(),
        label = "more_menu",
    )
    val shown by remember { derivedStateOf { progress.value > 0f } }

    if (shown) {
        val modalId = remember { UUID.randomUUID() }
        AddModalBackHandling(modalId = modalId, visible = expanded) {
            setExpanded(false)
        }

        // The dim and the panel read the animated value while drawing, not in composition.
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind { drawRect(Color.Black, alpha = CoveredDimAlpha * progress.value) }
                // No ripple: on the dim it would wash over the whole screen as the menu closes.
                .clickable(interactionSource = null, indication = null, enabled = expanded) {
                    setExpanded(false)
                }
                .zIndex(DimZIndex)
        )

        QuickAccess(shown = { progress.value }, insights = insights, modifier = modifier)
    }

    MenuButton(
        progress = progress,
        expanded = expanded,
        menuShown = shown,
        setExpanded = setExpanded,
        modifier = buttonModifier,
    )
}

// The screens quick access reaches, a row each: its start the button's, 24 dp from the screen's
// start edge, and its top 8 dp under the button. As wide as its widest row, it stops 24 dp from the
// end edge, where a long name wraps, and 16 dp above the navigation bar, past which its rows
// scroll. It grows out of its top start corner, by the button. Budget and Trends are the main
// screen's tabs; the theme is in Settings, Reports on Trends. Insights comes last, and only with
// [insights]: without a key it could send nothing.
@Composable
private fun BoxWithConstraintsScope.QuickAccess(
    shown: () -> Float,
    insights: Boolean,
    modifier: Modifier = Modifier,
) {
    val nav = navigation()
    val text = MaterialTheme.colorScheme.onSurface
    MenuPanel(
        shown = shown,
        corner = Alignment.TopStart,
        modifier = Modifier
            .zIndex(PanelZIndex)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(
                start = PageMargin,
                top = PageHeaderTop + PageHeaderHeight + PanelGap,
                end = PageMargin,
                bottom = PanelBottomMargin,
            )
            .then(modifier),
    ) {
        MenuRow(R.drawable.home_more_menu_settings, stringResource(R.string.settings), text) {
            nav.navigateTo(SettingsScreen)
        }
        MenuRow(R.drawable.home_more_menu_categories, stringResource(R.string.categories), text) {
            nav.navigateTo(CategoriesScreen)
        }
        MenuRow(R.drawable.home_more_menu_planned_payments, stringResource(R.string.planned_payments_inline), text) {
            nav.navigateTo(PlannedPaymentsScreen)
        }
        MenuRow(R.drawable.home_more_menu_loans, stringResource(R.string.loans), text) {
            nav.navigateTo(LoansScreen)
        }
        if (insights) {
            MenuRow(R.drawable.home_more_menu_reports, stringResource(R.string.insights), text) {
                nav.navigateTo(InsightsScreen)
            }
        }
    }
}

/**
 * The menu's button, at the start of Home's header row: 24 dp from the screen's start edge, as the
 * page's text is, as wide as the row is tall, and centered on it, as the tabs' buttons are on
 * theirs. Its three lines turn a quarter turn as the menu opens, clockwise, toward where the menu
 * grows, or counterclockwise right to left, and back as it closes. On the page it's in the cards'
 * color; over the menu, in the menu's. TalkBack reads it as what a tap does: open quick access, or
 * close it.
 */
@Composable
private fun MenuButton(
    progress: State<Float>,
    expanded: Boolean,
    menuShown: Boolean,
    setExpanded: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val nav = navigation()
    val name = stringResource(if (expanded) R.string.close else R.string.quick_access)
    val searchLabel = stringResource(R.string.search_transactions)
    val turn = when (LocalLayoutDirection.current) {
        LayoutDirection.Ltr -> QuarterTurn
        LayoutDirection.Rtl -> -QuarterTurn
    }

    // In a box as big as the page, which is what grows about the screen's middle.
    Box(
        modifier = modifier
            .fillMaxSize()
            // Over the dim and the panel, also while they leave.
            .thenIf(menuShown) {
                zIndex(ButtonZIndex)
            }
    ) {
        CircleButtonFilled(
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = PageMargin, top = PageHeaderTop)
                // What TalkBack reads, on the button as it stands: not on the turning lines, so that
                // its bounds stay the button's.
                .semantics(mergeDescendants = true) {
                    contentDescription = name
                    role = Role.Button
                    // Search is on Home, pulled down from the list's top: screen readers also reach
                    // it here.
                    customActions = listOf(
                        CustomAccessibilityAction(searchLabel) {
                            nav.navigateTo(SearchScreen)
                            true
                        }
                    )
                }
                .testTag("home_more_menu_button")
                .size(PageHeaderHeight)
                // Read as it's drawn, so that turning doesn't recompose the button. The circle turns
                // too, which shows only in its lines.
                .graphicsLayer { rotationZ = turn * progress.value },
            backgroundColor = colorLerp(
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.surface,
                progress.value
            ),
            icon = R.drawable.ic_menu,
            // The lines at their own 24 dp.
            clickAreaPadding = 12.dp,
        ) {
            setExpanded(!expanded)
        }
    }
}

// The page's room from the screen's sides, which the button and the panel keep; the panel's room
// under the button, and above the navigation bar.
private val PageMargin = 24.dp
private val PanelGap = 8.dp
private val PanelBottomMargin = 16.dp

// How far the button turns as the menu opens, clockwise, in degrees.
private const val QuarterTurn = 90f

// Over Home's content and the main screen's bar: the dim, the panel on it, the button on both.
private const val DimZIndex = 500f
private const val PanelZIndex = 510f
private const val ButtonZIndex = 520f

@Preview
@Composable
private fun BoxWithConstraintsScope.Preview_Expanded() {
    NivyMaterial3Preview {
        MoreMenu(
            expanded = true,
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
            setExpanded = {
                expanded = it
            },
        )
    }
}
