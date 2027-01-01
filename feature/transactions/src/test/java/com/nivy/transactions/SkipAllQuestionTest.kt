package com.nivy.transactions

import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.TestLock
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/** What an account's or a category's page asks before it skips every overdue payment. */
class SkipAllQuestionTest : PageTapTest() {
    private val overdue = persistentListOf(PageSample.Coffee)
    private val sent = mutableListOf<TransactionsEvent>()
    private val lock = TestLock()

    @Test
    fun `its button says Skip all, not Delete, and skips them`() {
        // when
        onPage(
            tap("Skip all"),
            {
                words shouldContain "Confirm skipping all"
                words shouldContain "Are you sure you want to skip the overdue payment listed?"
                words shouldNotContain "Delete"
                tap("Skip all")()
            },
        )

        // then
        sent shouldBe listOf(TransactionsEvent.SkipTransactions(overdue))
        words shouldNotContain "Confirm skipping all"
    }

    @Test
    fun `asked as the app locks, it still asks once it's unlocked`() {
        // when
        onPage(tap("Skip all"), *lock.steps, tap("Skip all"))

        // then
        sent shouldBe listOf(TransactionsEvent.SkipTransactions(overdue))
    }

    private fun onPage(vararg steps: () -> Unit) = tapThrough(*steps) {
        lock.Under {
            NivyPreview(timeProvider = PageSample.Today24) {
                SamplePage(
                    PageSample.State.copy(content = PageSample.Content.copy(overdue = Due(overdue, expenses = 3.8))),
                    onEvent = { sent += it },
                )
            }
        }
    }
}
