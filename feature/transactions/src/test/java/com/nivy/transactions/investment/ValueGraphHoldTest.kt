package com.nivy.transactions.investment

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import com.nivy.transactions.SamplePage
import com.nivy.transactions.TransactionsEvent
import com.nivy.transactions.TransactionsState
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
    fun `held still it reads the update it's on, in the legend's place until it's lifted`() {
        // given: August 30's, the last of those apart from the others, near the names of the amounts
        val onIt = GraphSample.GainingPage.content.investment!!.history!!.run { graph(updates.first().time, now, null) }
            .place(HistorySample.at("2026-08-30"))
        val read = mutableListOf(false)

        // when
        touch({
            page()
            LaunchedEffect(Unit) {
                while (true) withFrameNanos { reads(August30).let { if (it != read.last()) read += it } }
            }
        }) { List(2) { part(Plot).at(onIt) } }

        // then: 2,240 more than the 10,400 put in
        read shouldBe listOf(false, true, false)
    }

    @Test
    fun `along a graph with nothing in it, the month stays too`() {
        touch({ Page(GraphSample.GainingPage.copy(valueRange = GraphSample.TooEarly)) }) {
            listOf(0.8f, 0.2f).map { part(Plot).at(it) }
        }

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

    private fun reads(text: String): Boolean = runCatching { part(text) }.isSuccess

    private val page: @Composable () -> Unit = { Page(GraphSample.GainingPage) }

    @Composable
    private fun Page(state: TransactionsState) =
        NivyPreview(timeProvider = Now) { SamplePage(state) { events += it } }

    private companion object {
        const val Plot = "value_graph"
        const val Panel = "account_value_chart"
        const val August30 = "Aug\u00A030 · 12,640.00\u00A0EUR · +21.5%"
    }
}
