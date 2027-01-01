package com.nivy.main

import androidx.compose.ui.unit.LayoutDirection
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.BottomBarStyle
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.testing.MenuButtonTurnTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

/**
 * As the add menu opens, in 200 ms, the + turns into an x, and back as it closes, in 150, on the pill-shaped
 * bar and on the classic one. Where the menu is over the bar is AddMenuLayoutTest's, and how its panel grows
 * MenuPanelMotionTest's.
 */
@RunWith(TestParameterInjector::class)
class AddMenuMotionTest : MenuButtonTurnTest(button = "fab_add", sameEach = 90.0) {
    @After
    fun resetStyle() {
        AppBottomBar.style = BottomBarStyle.PILL
    }

    @Test
    fun `the + turns into an x with the menu`(
        @TestParameter style: BottomBarStyle,
        @TestParameter direction: LayoutDirection,
    ) {
        // given
        AppBottomBar.style = style

        // when, then
        assertTurns(45f, direction) { expanded -> SampleBottomBar(expanded = expanded) }
    }
}
