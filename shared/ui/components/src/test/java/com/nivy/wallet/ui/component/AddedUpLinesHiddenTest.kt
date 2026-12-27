package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nivy.base.model.AmountGroup
import com.nivy.design.system.colors.Black
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * A chart whose ends have their amounts keeps its lines where they are while amounts are hidden, without them,
 * but for a line that could be measured against one that shows.
 */
class AddedUpLinesHiddenTest {
    private lateinit var frame: BufferedImage

    @get:Rule
    val paparazzi = measuringPaparazzi(screenHeight = 800) { frame = it }

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
    }

    @Test
    fun `hidden, the lines stay where they are and their ends' amounts are left out`() {
        // when
        val shown = draw(hidden = false)
        val hidden = draw(hidden = true)

        // then
        listOf(Color.Blue, Color.Red).forEach { line -> hidden.box(line) shouldBe shown.box(line) }
        shown.count(Black) shouldBeGreaterThan 0
        hidden.count(Black) shouldBe 0
    }

    @Test
    fun `a line hidden beside one that shows is left out, and the other is drawn as if it were alone`() {
        // given
        val alone = draw(hidden = false, lines = listOf(expenses))

        // when
        val drawn = draw(hidden = true, groups = setOf(AmountGroup.INCOME))

        // then
        drawn.count(Color.Blue) shouldBe 0
        drawn.box(Color.Red) shouldBe alone.box(Color.Red)
        // With what it came to, which shows.
        drawn.count(Black) shouldBe alone.count(Black)
    }

    @Test
    fun `with neither of them hidden, both lines stay with their amounts`() {
        // when
        val shown = draw(hidden = false)
        val drawn = draw(hidden = true, groups = setOf(AmountGroup.BALANCES))

        // then
        listOf(Color.Blue, Color.Red, Black).forEach { drawn.count(it) shouldBe shown.count(it) }
    }

    @Test
    fun `lines hidden with any amount, as an answer's are, both stay where they are, without their amounts`() {
        // given
        val lines = listOf(income, expenses).map { it.copy(kind = AmountKind.Mixed) }

        // when
        val shown = draw(hidden = false, lines = lines)
        val drawn = draw(hidden = true, groups = setOf(AmountGroup.INCOME), lines = lines)

        // then
        listOf(Color.Blue, Color.Red).forEach { line -> drawn.box(line) shouldBe shown.box(line) }
        drawn.count(Black) shouldBe 0
    }

    private fun draw(
        hidden: Boolean,
        groups: Set<AmountGroup> = AmountGroup.All,
        lines: List<AddedUpLine> = listOf(income, expenses),
    ): BufferedImage {
        AmountPrivacy.groups = groups
        AmountPrivacy.hidden = hidden
        paparazzi.snapshot {
            NivyPreview {
                Box(Modifier.padding(16.dp)) {
                    AddedUpLines(count = 30, lines = lines, currency = "EUR")
                }
            }
        }
        return frame
    }

    private companion object {
        val income = AddedUpLine(List(20) { it * 100.0 }, Color.Blue, AmountKind.Income)
        val expenses = AddedUpLine(List(20) { it * 40.0 }, Color.Red, AmountKind.Spending)
    }
}
