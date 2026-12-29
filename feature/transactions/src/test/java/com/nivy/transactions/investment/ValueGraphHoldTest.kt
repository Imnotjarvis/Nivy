package com.nivy.transactions.investment

import androidx.compose.runtime.Composable
import com.nivy.transactions.SamplePage
import com.nivy.transactions.TransactionsEvent
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.Test

/** A finger on an investment's page, along the graph of its value and beside it. */
class ValueGraphHoldTest : FingerTest() {
    private val events = mutableListOf<TransactionsEvent>()

    @Test
    fun `along the graph a finger reads its updates, and the month stays`() {
        // when: to the left and back
        touch(page) { listOf(0.8f, 0.2f, 0.8f).map { part(Plot).at(it) } }

        // then
        felt.shouldNotBeEmpty()
        events.shouldBeEmpty()
    }

    @Test
    fun `beside the graph it goes to the next month, and the one before`() {
        // when: over it, along the panel's title
        touches(page) {
            touch(listOf(0.8f, 0.2f).map { part(Panel).at(it, down = 0.02f) })
            touch(listOf(0.2f, 0.8f).map { part(Panel).at(it, down = 0.02f) })
        }

        // then
        felt.shouldBeEmpty()
        events shouldBe listOf(TransactionsEvent.NextMonth, TransactionsEvent.PreviousMonth)
    }

    @Test
    fun `up the graph it scrolls the page`() {
        touches(page) {
            // given
            val before = part(Plot).top

            // when
            touch(listOf(0.9f, -1f).map { part(Plot).at(across = 0.5f, down = it) })

            // then
            part(Plot).top shouldBeLessThan before - 100f
        }
        events.shouldBeEmpty()
    }

    private val page: @Composable () -> Unit = {
        NivyPreview(timeProvider = Now) { SamplePage(GraphSample.GainingPage) { events += it } }
    }

    private companion object {
        const val Plot = "value_graph"
        const val Panel = "account_value_chart"
    }
}
