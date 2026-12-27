package com.nivy.wallet.ui.component

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The parts of a whole written in percent to a tenth: they add up to 100.0%, each within a tenth of
 * what it is, whatever each would round to on its own.
 */
class PercentTenthsTest {
    private val locale = Locale.getDefault()

    @Before
    fun english() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun restore() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
        Locale.setDefault(locale)
    }

    @Test
    fun `three equal thirds come to 100_0, the first taking the tenth the others lose`() {
        tenthsOfWhole(List(3) { 1.0 / 3 }) shouldBe listOf(334, 333, 333)
    }

    @Test
    fun `parts that are whole tenths already stay as they are`() {
        tenthsOfWhole(listOf(0.28, 0.15, 0.2, 0.37)) shouldBe listOf(280, 150, 200, 370)
        tenthsOfWhole(listOf(1.0)) shouldBe listOf(1000)
        tenthsOfWhole(listOf(0.0, 1.0)) shouldBe listOf(0, 1000)
    }

    @Test
    fun `the tenths left over go to the parts that lost the most by rounding down`() {
        // 54.01, 28.42, 10.95 and 6.62 percent: rounded down they come to 99.8
        val shares = listOf(118.40, 62.30, 24.00, 14.50).map { it / 219.20 }

        tenthsOfWhole(shares) shouldBe listOf(540, 284, 110, 66)
    }

    @Test
    fun `each part stays within a tenth of what it is, and they come to 100_0`() {
        val amounts = listOf(1412.6, 742.3, 612.8, 498.4, 356.2, 142.7, 111.4, 13.07, 0.01)
        val shares = amounts.map { it / amounts.sum() }

        val tenths = tenthsOfWhole(shares)

        tenths.sum() shouldBe 1000
        tenths.zip(shares).forEach { (written, share) ->
            abs(written - (share * 1000).roundToInt()) shouldBeLessThanOrEqual 1
        }
    }

    @Test
    fun `a part below zero, as what went over, is counted as it is`() {
        // 60, 30 and 20 percent taken of a whole, which leaves 10 percent less than nothing
        tenthsOfWhole(listOf(0.6, 0.3, 0.2, -0.1)) shouldBe listOf(600, 300, 200, -100)
        // the buckets come to 100.0% and what went over: 45.67 + 32.19 + 28.96 - 6.82
        tenthsOfWhole(listOf(0.4567, 0.3219, 0.2896, -0.0682)).sum() shouldBe 1000
    }

    @Test
    fun `parts of more or less than a whole add up to what they make, not to 100_0`() {
        tenthsOfWhole(listOf(0.5, 0.7)) shouldBe listOf(500, 700)
        tenthsOfWhole(listOf(0.2)) shouldBe listOf(200)
        tenthsOfWhole(emptyList()) shouldBe emptyList()
    }

    @Test
    fun `a share on its own is written to a tenth of a percent`() {
        shareTenths(0.2962) shouldBe 296
        shareTenths(0.0) shouldBe 0
        shareTenths(0.00049) shouldBe 0
        shareTenths(0.0005) shouldBe 1
        shareTenths(1.0) shouldBe 1000
    }

    @Test
    fun `tenths are written to their tenth, a whole percent too, so a column of them lines up`() {
        percentTenths(333) shouldBe "33.3%"
        percentTenths(200) shouldBe "20.0%"
        percentTenths(1000) shouldBe "100.0%"
        percentTenths(0) shouldBe "0.0%"
        percentTenths(-68) shouldBe "-6.8%"
    }

    @Test
    fun `the decimal mark is the phone's, as in amounts`() {
        Locale.setDefault(Locale.ITALY)

        percentTenths(333) shouldBe "33,3%"
    }

    @Test
    fun `the decimal mark is the one chosen, whatever the phone's language`() {
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA
        percentTenths(333) shouldBe "33,3%"

        Locale.setDefault(Locale.ITALY)
        AppNumberFormat.chosen = NumberDisplayFormat.POINT
        percentTenths(333) shouldBe "33.3%"
    }
}
