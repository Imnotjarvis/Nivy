package com.nivy.budgets.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.withCompositionLocals
import app.cash.paparazzi.Paparazzi
import com.nivy.base.resource.TestResourceProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.budgets.SampleRange
import com.nivy.budgets.SampleToday
import com.nivy.budgets.SummerAwayRange
import com.nivy.budgets.range.SalaryLeft
import com.nivy.budgets.range.SoFar
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.time.DateFormatState
import com.nivy.ui.time.DevicePreferences
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.ui.time.impl.NivyTimeFormatter
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.Locale

/**
 * What the Budgets tab's panels say in an answer, in the app's words: the sample's June to November
 * 2026, asked about on November 15th and, where that changes what they say, read later.
 */
class LentBudgetsPanelsTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `what the buckets built up is said since their first month, with its year when it isn't this one`() {
        // 1,800 invested, 2,400 set aside and 816.60 not spent
        words { builtUpText(Held) } shouldBe "5,016.60\u00A0EUR built up since June"
        words { builtUpText(Held.copy(since = YearMonth.of(2025, 6))) } shouldBe
            "5,016.60\u00A0EUR built up since June\u00A02025"
        // The same answer, read the next year.
        words(on = NextYear) { builtUpText(Held) } shouldBe "5,016.60\u00A0EUR built up since June\u00A02026"
    }

    @Test
    fun `a total at or below zero wasn't built up, so nothing is said of it`() {
        words { builtUpText(holding(notSpent = -4_200.0)) }.shouldBeNull()
        words { builtUpText(holding(notSpent = -4_199.996)) }.shouldBeNull()
        words { builtUpText(holding(notSpent = -5_000.0)) }.shouldBeNull()
        words { builtUpText(holding(notSpent = -4_199.99)) } shouldBe "0.01\u00A0EUR built up since June"
    }

    @Test
    fun `what isn't spent of all the salary is said, or how far over it the spending went`() {
        words { notSpentText(Went) } shouldBe "816.60\u00A0EUR of 12,000.00\u00A0EUR not spent so far"
        words { notSpentText(WentOver) } shouldBe "183.40\u00A0EUR over the salary so far"
    }

    @Test
    fun `all the salary spent to the cent, neither is said`() {
        words { notSpentText(leaving(0.0)) }.shouldBeNull()
        words { notSpentText(leaving(0.004)) }.shouldBeNull()
        words { notSpentText(leaving(-0.004)) }.shouldBeNull()
        words { notSpentText(leaving(0.01)) } shouldBe "0.01\u00A0EUR of 12,000.00\u00A0EUR not spent so far"
        words { notSpentText(leaving(-0.01)) } shouldBe "0.01\u00A0EUR over the salary so far"
    }

    // The sample's buckets, 1,800 invested and 2,400 set aside, with this not spent.
    private fun holding(notSpent: Double) =
        Held.copy(soFar = SoFar(Held.soFar.bars, 1_800.0, 300.0, 2_400.0, carried = notSpent, leftNow = null))

    // The sample's salary, 12,000 of it, with [amount] not spent of it.
    private fun leaving(amount: Double) =
        Went.copy(went = Went.went.copy(notSpent = SalaryLeft(amount, notOver = null, tenths = 0)))

    // What [text] says, read in the app's resources and dates [on] a day, the sample's unless given.
    private fun words(on: FixedTimeProvider = SampleToday, text: @Composable () -> String?): String? {
        val formatter = NivyTimeFormatter(
            resourceProvider = TestResourceProvider(),
            timeProvider = on,
            converter = TestTimeConverter(),
            devicePreferences = object : DevicePreferences {
                override fun is24HourFormat() = true
            },
            dateFormatState = DateFormatState(),
        )
        var said: String? = null
        runComposeTest(
            present = {
                withCompositionLocals(LocalTimeProvider provides on, LocalTimeFormatter provides formatter) { text() }
            },
            context = paparazzi.context,
        ) { said = this }
        return said
    }

    private companion object {
        val NextYear = FixedTimeProvider(LocalDateTime.of(2027, 1, 3, 9, 0))

        val Held = bucketsHeldShown(SampleRange, "EUR", startDayOfMonth = 1).shouldNotBeNull()
        val Went = salaryBarsShown(SampleRange, "EUR", startDayOfMonth = 1, salaryFromIncome = false).shouldNotBeNull()
        val WentOver = salaryBarsShown(SummerAwayRange, "EUR", startDayOfMonth = 1, salaryFromIncome = false)
            .shouldNotBeNull()
    }
}
