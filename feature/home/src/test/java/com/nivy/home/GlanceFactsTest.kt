package com.nivy.home

import androidx.compose.runtime.Composable
import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.TransactionType
import com.nivy.home.usecase.Glance
import com.nivy.home.usecase.NextPayment
import com.nivy.ui.testing.runComposeTest
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale

class GlanceFactsTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `the glance shows what's overdue first, then today's spending, then the next payment`() {
        // given
        val glance = Glance(overdue = 1, spentToday = BigDecimal("12.40"), baseCurrency = "EUR", nextPayment = Rent)

        // when
        val facts = glance.facts()

        // then
        facts shouldBe listOf(GlanceFact.Overdue, GlanceFact.SpentToday, GlanceFact.NextPayment)
    }

    @Test
    fun `with nothing overdue or due, the glance shows today's spending, even when nothing was spent`() {
        // given
        val glance = Glance(overdue = 0, spentToday = BigDecimal.ZERO, baseCurrency = "EUR", nextPayment = null)

        // when
        val facts = glance.facts()

        // then
        facts shouldBe listOf(GlanceFact.SpentToday)
    }

    // The name is never cut to make room for when it's due: that has a line of its own.
    @Test
    fun `the next payment's name is said alone, and when it's due apart from it`() {
        // given
        val car = Rent.copy(name = "Car insurance and road tax", daysLeft = 0)

        // when
        val rent = words { nextPaymentText(Rent) }
        val tomorrow = words { nextPaymentText(Rent.copy(daysLeft = 1)) }
        val today = words { nextPaymentText(car) }

        // then
        rent shouldBe NextPaymentText(name = "Rent", due = "In 3 days")
        tomorrow shouldBe NextPaymentText(name = "Rent", due = "Tomorrow")
        today shouldBe NextPaymentText(name = "Car insurance and road tax", due = "Today")
    }

    @Test
    fun `a next payment without a name is called by its type`() {
        // when
        val text = words { nextPaymentText(Rent.copy(name = null, daysLeft = 1)) }

        // then
        text shouldBe NextPaymentText(name = "Expense", due = "Tomorrow")
    }

    // What [text] says, read in the app's resources.
    private fun words(text: @Composable () -> NextPaymentText): NextPaymentText {
        var said: NextPaymentText? = null
        runComposeTest(present = text, context = paparazzi.context) { said = this }
        return checkNotNull(said)
    }

    private companion object {
        val Rent = NextPayment(
            name = "Rent",
            type = TransactionType.EXPENSE,
            amount = 850.0,
            currency = "EUR",
            daysLeft = 3,
        )
    }
}
