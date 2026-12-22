package com.nivy.home

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.text.TextLayoutResult
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal

/**
 * What Home says of the month under its balance: its two totals' tiles, then a line for the cash flow
 * and one for what's left a day. Which lines there are, what they say, and where a total's code goes
 * when its tile is narrow. Read from the texts as laid out.
 */
@OptIn(ExperimentalAnimationApi::class, ExperimentalFoundationApi::class)
@RunWith(TestParameterInjector::class)
class HomeMonthFiguresTest {
    private lateinit var root: RootForTest

    // Each text's lines, from the top.
    private var texts: List<List<String>> = emptyList()

    @get:Rule
    val paparazzi = measuringPaparazzi { texts = textsLaidOut() }

    enum class Hidden(val balance: Boolean, val income: Boolean) {
        Balance(balance = true, income = false),
        Income(balance = false, income = true),
        Both(balance = true, income = true),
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
    fun `with the balance or the income hidden, neither line shows`(@TestParameter hidden: Hidden) {
        // when
        draw(December.copy(hideBalance = hidden.balance, hideIncome = hidden.income))

        // then
        monthLines().shouldBeEmpty()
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
    private fun monthLines(): List<String> = texts
        .filter { lines -> lines.first().startsWith("Cashflow") || lines.first().startsWith("Left") }
        .map { it.single() }

    private fun textsLaidOut(): List<List<String>> = root.semanticsOwner
        .getAllSemanticsNodes(mergingEnabled = false)
        .filter { SemanticsProperties.Text in it.config }
        .sortedBy { it.positionInRoot.y }
        .map { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            checkNotNull(node.config[SemanticsActions.GetTextLayoutResult].action)(layouts)
            layouts.single().run {
                List(lineCount) { line ->
                    layoutInput.text.substring(getLineStart(line), getLineEnd(line, visibleEnd = true))
                        .replace(NoBreakSpace, ' ')
                }
            }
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
