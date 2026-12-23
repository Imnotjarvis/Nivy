package com.nivy.reports.trends

import androidx.compose.foundation.layout.Column
import com.nivy.reports.insights.LentSample
import com.nivy.reports.insights.lent
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * Trends with its amounts hidden: none can be read on the page, nor over a month ahead picked, nor in the
 * panels it lends an answer. The size that small purchases are counted by stays.
 */
class TrendsHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `no amount can be read on Trends`() {
        // when
        val left = amountsLeftOn(mayStay = setOf("under 15 EUR"), phone = WholePage) {
            NivyPreview(timeProvider = TrendsSample.November9) { TrendsUi(state = TrendsSample.State, onEvent = {}) }
        }

        // then: the signs, the codes and the shares stay, and the axis has no row of asterisks
        left shouldBe emptySet()
        said shouldContainAll listOf(
            "Hidden",
            "Owned\u00A0****\u00A0· Owed\u00A0****\u00A0· Net\u00A0****\u00A0EUR",
            "Heading for **** EUR by February",
            // The last of the page: all of it was looked at.
            "Busiest day",
        )
        said shouldNotContain "****"
    }

    @Test
    fun `nor over a month ahead picked, whose axis keeps its words`() {
        repeat(ForecastMonths) { month ->
            // when
            val left = amountsLeftOn {
                NivyPreview(timeProvider = TrendsSample.November9) { AheadSample(picked = month) }
            }

            // then
            left shouldBe emptySet()
            said shouldContainAll listOf("Low", "Middle", "High")
        }
    }

    @Test
    fun `nor in the panels lent to an answer`() {
        // given
        val panels = runBlocking {
            TrendsSample.Detail.lent() + LentSample.ThreeMonths.lent() + LentSample.NothingOwed.lent() +
                LentSample.OneRise.lent()
        }

        // when
        val left = amountsLeftOn {
            NivyPreview(timeProvider = TrendsSample.November9) { Column { panels.forEach { it() } } }
        }

        // then
        left shouldBe emptySet()
        said shouldContain "2,000 simulations"
        said shouldNotContain "****"
    }
}
