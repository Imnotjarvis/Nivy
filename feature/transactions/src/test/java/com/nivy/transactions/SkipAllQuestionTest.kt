package com.nivy.transactions

import androidx.compose.foundation.layout.BoxWithConstraints
import com.nivy.navigation.TransactionsScreen
import com.nivy.ui.testing.PageTapTest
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

    @Test
    fun `its button says Skip all, not Delete, and skips them`() {
        // when
        tapThrough(
            {
                words shouldContain "Confirm skipping all"
                words shouldContain "Are you sure you want to skip the overdue payment listed?"
                words shouldNotContain "Delete"
                tap("Skip all")()
            },
        ) {
            NivyPreview {
                BoxWithConstraints {
                    DeleteModals(
                        TransactionsScreen(),
                        PageSample.State.copy(overdue = overdue, skipAllModalVisible = true),
                        onEvent = { sent += it },
                    )
                }
            }
        }

        // then
        sent shouldBe listOf(
            TransactionsEvent.SkipTransactions(overdue),
            TransactionsEvent.SetSkipAllModalVisible(false),
        )
    }
}
