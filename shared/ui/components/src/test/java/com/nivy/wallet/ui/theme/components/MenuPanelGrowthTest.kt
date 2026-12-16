package com.nivy.wallet.ui.theme.components

import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.LayoutDirection
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * A menu's panel grows out of the corner of the screen it's in, mirrored right to left: the add
 * menu out of its bottom end, by the +, and Home's out of its top start, by its button.
 */
class MenuPanelGrowthTest {
    @Test
    fun `at the bottom end, it grows from its bottom right, or its bottom left right to left`() {
        // when
        val leftToRight = growthOrigin(Alignment.BottomEnd, LayoutDirection.Ltr)
        val rightToLeft = growthOrigin(Alignment.BottomEnd, LayoutDirection.Rtl)

        // then
        leftToRight shouldBe TransformOrigin(1f, 1f)
        rightToLeft shouldBe TransformOrigin(0f, 1f)
    }

    @Test
    fun `at the top start, it grows from its top left, or its top right right to left`() {
        // when
        val leftToRight = growthOrigin(Alignment.TopStart, LayoutDirection.Ltr)
        val rightToLeft = growthOrigin(Alignment.TopStart, LayoutDirection.Rtl)

        // then
        leftToRight shouldBe TransformOrigin(0f, 0f)
        rightToLeft shouldBe TransformOrigin(1f, 0f)
    }
}
