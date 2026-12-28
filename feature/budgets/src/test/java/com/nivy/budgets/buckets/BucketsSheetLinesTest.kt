package com.nivy.budgets.buckets

import androidx.compose.ui.unit.dp
import com.nivy.budgets.SampleBudgetState
import com.nivy.budgets.SampleSplit
import com.nivy.budgets.SampleToday
import com.nivy.ui.testing.LaidOutTest
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.wallet.NivyPreview
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.util.UUID
import kotlin.math.abs

/** The buckets' sheet's lines, on a narrow phone and in larger text: what's beside a name is level with it. */
class BucketsSheetLinesTest : LaidOutTest() {
    @Test
    fun `each name is level with its amount, and what it counts with its share, whichever is a field`() {
        listOf(411 to 1f, 360 to 1f, 360 to 1.3f).forEach { (width, textSize) ->
            // given: a share, or an amount, set aside is the field
            listOf(0.2 to "20%", null to "20.0%").forEach { (setAsideShare, share) ->
                // when
                sheet(width, textSize, setAsideShare)

                // then
                withClue("$width dp wide, text $textSize times as large, set aside as $share") {
                    listOf(
                        "Salary" to "2,000.00 EUR",
                        "Bills" to "560.00 EUR",
                        "From planned payments" to "28.0%",
                        "Investments" to "300.00 EUR",
                        "Transfers to investments" to "15.0%",
                        "Set aside" to "400.00 EUR",
                        "Kept locked, as EUR or %" to share,
                        "Spending money" to "740.00 EUR",
                        "The rest, free to spend" to "37.0%",
                        "Carry over" to "Off",
                    ).filter { (words, beside) -> abs(level(words) - level(beside)) > Pixel }.shouldBeEmpty()
                    cut().shouldBeEmpty()
                }
            }
        }
    }

    @Test
    fun `the salary is level with its amount as each month's income too, its note whole`() {
        // when
        sheet(width = 360, fromIncome = true)

        // then
        level("Salary") shouldBe level("2,000.00 EUR")
        cut().shouldBeEmpty()
    }

    private fun sheet(width: Int, textSize: Float = 1f, setAsideShare: Double? = 0.2, fromIncome: Boolean = false) =
        draw(width, textSize) {
            WithNavigationBar(height = 24.dp) {
                NivyPreview(timeProvider = SampleToday) {
                    BucketsSheet(
                        id = UUID(0, 1),
                        split = SampleSplit.copy(income = SampleSplit.salary),
                        setAsideShare = setAsideShare,
                        salary = SampleSplit.salary,
                        fromIncome = fromIncome,
                        carrySince = null,
                        firstMonth = SampleBudgetState.firstMonth,
                        currency = "EUR",
                        dismiss = {},
                        onSave = {},
                    )
                }
            }
        }

    private companion object {
        // At 2 pixels a dp.
        const val Pixel = 0.5f
    }
}
