package com.nivy.transaction

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID

/** While the app hides its amounts, a saved transaction's doesn't read in its editor, and a transfer's rate does. */
class EditTransactionHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `a saved expense's amount is hidden`() {
        amountsLeftOn { Editor(SampleExpense) } shouldBe emptySet()

        said shouldContain "Hidden"
        words shouldContain "Groceries at Lidl"
    }

    @Test
    fun `a saved transfer's two amounts are hidden, and its rate stays`() {
        AmountPrivacy.hidden = true

        // when
        tapThrough { Editor(SampleTransfer) }

        // then
        said shouldContain "Hidden"
        words shouldContain "1 EUR = 1.08 USD"
        said.filter { "42.5" in it || "45.9" in it }.shouldBeEmpty()
    }

    @Composable
    private fun Editor(state: EditTransactionViewState) = NivyPreview(timeProvider = FixedTime) {
        // The keypad asks the app for a setting of its own, which a preview doesn't have.
        CompositionLocalProvider(LocalInspectionMode provides true) {
            UI(
                screen = EditTransactionScreen(initialTransactionId = UUID(0, 1), type = state.transactionType),
                state = state,
                onEvent = {},
            )
        }
    }

    private companion object {
        /** November 7, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))
    }
}
