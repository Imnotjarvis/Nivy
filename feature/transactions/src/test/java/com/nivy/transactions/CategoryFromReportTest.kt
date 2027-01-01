package com.nivy.transactions

import androidx.compose.foundation.layout.BoxWithConstraints
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/** What a category's page reads opened from a search's or a report's total: nothing of the app's month. */
class CategoryFromReportTest : PageTapTest() {
    private val restaurants = PageSample.State.copy(
        content = PageSample.Content.copy(
            account = null,
            category = previewCategory("Restaurants"),
            initWithTransactions = true,
            chart = null,
        ),
    )

    @Test
    fun `the month's bar is all that goes`() {
        // when
        val ofMonth = wordsOn(restaurants, withoutPeriod = false)
        val ofReport = wordsOn(restaurants, withoutPeriod = true)

        // then
        ofReport shouldBe ofMonth - "November"
    }

    @Test
    fun `with all it was given deleted, it names no month either`() {
        // when
        val deleted = restaurants.content.copy(history = persistentListOf())
        val words = wordsOn(restaurants.copy(content = deleted), withoutPeriod = true)

        // then
        words shouldContain "No transactions"
        words shouldContain "They were changed or deleted"
        words.filter { "November" in it } shouldBe emptyList()
    }

    private fun wordsOn(state: TransactionsState, withoutPeriod: Boolean): List<String> {
        tapThrough {
            NivyPreview(timeProvider = PageSample.Today24) {
                BoxWithConstraints { SamplePage(state, withoutPeriod) }
            }
        }
        return words
    }
}
