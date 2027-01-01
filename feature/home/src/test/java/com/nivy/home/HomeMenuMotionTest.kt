package com.nivy.home

import androidx.compose.ui.unit.LayoutDirection
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.ui.testing.MenuButtonTurnTest
import org.junit.Test
import org.junit.runner.RunWith

/**
 * As Home's quick access opens, in 200 ms, its button turns a quarter turn, clockwise, or counterclockwise
 * right to left, and back as it closes, in 150. Where the menu is on the page is HomeMenuLayoutTest's, and how
 * its panel grows MenuPanelMotionTest's.
 */
@RunWith(TestParameterInjector::class)
class HomeMenuMotionTest : MenuButtonTurnTest(button = "home_more_menu_button", sameEach = 180.0) {
    @Test
    fun `the button turns a quarter turn with the menu`(@TestParameter direction: LayoutDirection) {
        // given
        val quarter = when (direction) {
            LayoutDirection.Ltr -> 90f
            LayoutDirection.Rtl -> -90f
        }

        // when, then
        assertTurns(quarter, direction) { expanded -> MoreMenu(expanded, setExpanded = {}) }
    }
}
