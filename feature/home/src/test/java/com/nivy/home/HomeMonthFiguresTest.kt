package com.nivy.home

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.text.TextLayoutResult
import app.cash.paparazzi.DeviceConfig
import com.nivy.base.model.AmountGroup
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

/**
 * What Home says of the month under its balance: its two totals' tiles, then a line for the cash flow
 * and one for what's left a day. Which lines there are, what they say, and where the balance's code
 * and a total's go when there's no room beside the number. Read from the texts as laid out.
 */
class HomeMonthFiguresTest {
    private lateinit var root: RootForTest

    private var laidOut: List<TextLayoutResult> = emptyList()

    // Each text's lines, from the top.
    private val texts get() = laidOut.map { it.lines() }

    @get:Rule
    val paparazzi = measuringPaparazzi { laidOut = textsLaidOut() }

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
    }

    @Test
    fun `what's left a day stands under the cash flow`() {
        // when
        draw(December)

        // then
        monthLines() shouldBe listOf("Cashflow: +1,212.35 EUR", "Left a day: 34.72 EUR")
    }

    @Test
    fun `the switch in Settings takes what's left a day away, and leaves the cash flow`() {
        // when
        draw(December.copy(showsLeftADay = false))

        // then
        monthLines() shouldBe listOf("Cashflow: +1,212.35 EUR")
    }

    @Test
    fun `a month with nothing to say what's left of says the cash flow alone`() {
        // when
        draw(December.copy(leftADay = null))

        // then
        monthLines() shouldBe listOf("Cashflow: +1,212.35 EUR")
    }

    @Test
    fun `before anything comes in or goes out, what's left a day stands alone`() {
        // when
        draw(December.copy(stats = IncomeExpensePair.zero()))

        // then
        monthLines() shouldBe listOf("Left a day: 34.72 EUR")
    }

    @Test
    fun `with amounts hidden, both lines stay, without their numbers`() {
        // given
        AmountPrivacy.hidden = true

        // when
        draw(December)

        // then
        monthLines() shouldBe listOf("Cashflow: +**** EUR", "Left a day: **** EUR")

        // when
        draw(
            December.copy(
                stats = IncomeExpensePair(income = BigDecimal("2400"), expense = BigDecimal("2587.65")),
                leftADay = LeftADay(-12.5, lastDay = true),
            )
        )

        // then
        monthLines() shouldBe listOf("Cashflow: -**** EUR", "Left today: nothing")
    }

    @Test
    fun `with only the income hidden, a month that ends up, down or even says the same, in one color`() {
        // given
        AmountPrivacy.hidden = true
        AmountPrivacy.groups = setOf(AmountGroup.INCOME)
        val months = listOf("1187.65" to 34.72, "2587.65" to -12.5, "2400" to 0.0)

        // when
        val said = months.map { (expense, left) ->
            draw(
                December.copy(
                    stats = IncomeExpensePair(income = BigDecimal("2400"), expense = BigDecimal(expense)),
                    leftADay = LeftADay(left, lastDay = false),
                )
            )
            monthLines() to monthLineColors()
        }

        // then
        val (lines, colors) = said.distinct().single()
        lines shouldBe listOf("Cashflow: **** EUR", "Left a day: **** EUR")
        colors.distinct().size shouldBe 1
    }

    @Test
    fun `on the month's last day, it's what's left today`() {
        // when
        draw(December.copy(leftADay = LeftADay(84.6, lastDay = true)))

        // then
        monthLines().last() shouldBe "Left today: 84.60 EUR"
    }

    @Test
    fun `below zero nothing is left, and at zero it's still an amount`() {
        // when
        val said = listOf(-0.5 to false, -0.5 to true, 0.0 to false).map { (amount, lastDay) ->
            draw(December.copy(leftADay = LeftADay(amount, lastDay)))
            monthLines().last()
        }

        // then
        said shouldBe listOf("Left a day: nothing", "Left today: nothing", "Left a day: 0.00 EUR")
    }

    @Test
    fun `a total's code is on its line, or whole on the next where the tile is too narrow`() {
        // given
        val big = December.copy(
            stats = IncomeExpensePair(income = BigDecimal("12400"), expense = BigDecimal("11187.65")),
        )

        // when
        draw(big)

        // then
        texts shouldContain listOf("12,400.00 EUR")
        texts shouldContain listOf("11,187.65 EUR")

        // when
        draw(big, screenWidth = NarrowWidth)

        // then
        texts shouldContain listOf("12,400.00", "EUR")
        texts shouldContain listOf("11,187.65", "EUR")
    }

    @Test
    fun `the balance's code is on its line, or whole on the next where there's no room beside the eye`() {
        // given
        val big = December.copy(balance = BigDecimal("123456.78"))

        // when
        draw(big)

        // then
        texts shouldContain listOf("123,456.78 EUR")

        // when
        draw(big, screenWidth = NarrowWidth)

        // then
        texts shouldContain listOf("123,456.78", "EUR")
    }

    private fun draw(state: HomeState, screenWidth: Int = DeviceConfig.PIXEL_6_PRO.screenWidth) {
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = screenWidth))
        paparazzi.snapshot {
            NivyPreview {
                root = LocalView.current as RootForTest
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    HomeUi(uiState = state, onEvent = {})
                }
            }
        }
    }

    // The month's lines, each on one of its own.
    private fun monthLines(): List<String> = monthLayouts().map { it.lines().single() }

    private fun monthLineColors(): List<Color> = monthLayouts().map { it.layoutInput.style.color }

    private fun monthLayouts(): List<TextLayoutResult> = laidOut.filter { layout ->
        layout.lines().first().let { it.startsWith("Cashflow") || it.startsWith("Left") }
    }

    private fun textsLaidOut(): List<TextLayoutResult> = root.semanticsOwner
        .getAllSemanticsNodes(mergingEnabled = false)
        .filter { SemanticsProperties.Text in it.config }
        .sortedBy { it.positionInRoot.y }
        .map { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            checkNotNull(node.config[SemanticsActions.GetTextLayoutResult].action)(layouts)
            layouts.single()
        }

    private fun TextLayoutResult.lines(): List<String> = List(lineCount) { line ->
        layoutInput.text.substring(getLineStart(line), getLineEnd(line, visibleEnd = true)).replace(NoBreakSpace, ' ')
    }

    private companion object {
        val December = SampleHomeState.copy(
            baseData = SampleHomeState.baseData.copy(baseCurrency = "EUR"),
            balance = BigDecimal("4812.35"),
            stats = IncomeExpensePair(income = BigDecimal("2400"), expense = BigDecimal("1187.65")),
            leftADay = LeftADay(34.72, lastDay = false),
        )

        // 360 dp at the Pixel 6 Pro's density, 3.5 pixels a dp.
        const val NarrowWidth = 1_260

        // What keeps an amount and its code on one line.
        const val NoBreakSpace = '\u00A0'
    }
}
