package com.nivy.transactions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.TestLock
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The dialog an account's or a category's page chooses its period in, opened with the month's name. */
class PeriodDialogTest : PageTapTest() {
    private var page by mutableStateOf(PageSample.State)
    private val sent = mutableListOf<TransactionsEvent>()
    private val lock = TestLock()

    @Test
    fun `a month chosen as the app locks is there once it's unlocked, and is the one Done picks`() {
        // when
        onPage(tap("November"), tap("March"), *lock.steps, tap("Done"))

        // then
        sent shouldBe listOf(TransactionsEvent.SetPeriod(month(3)))
    }

    @Test
    fun `it stays open as the phone is turned while another month is on its way`() {
        // when
        onPage(
            tap("November"),
            { page = PageSample.State.copy(period = month(12)) },
            *lock.steps,
            { page = page.copy(content = PageSample.Content.copy(period = month(12))) },
        )

        // then
        words shouldContain "Done"
    }

    private fun month(number: Int) = TimePeriod(month = Month.fromMonthValue(number), year = 2026)

    private fun onPage(vararg steps: () -> Unit) = tapThrough(*steps) {
        lock.Under {
            NivyPreview(timeProvider = PageSample.Today24) { SamplePage(page) { sent += it } }
        }
    }
}
