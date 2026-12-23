package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nivy.base.model.TransactionType
import com.nivy.data.model.TransactionId
import com.nivy.data.model.getFromValue
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.planned.AutoPaid
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewQuickAdd
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import java.util.UUID

/** What the main screen draws over its tabs with an amount in it, with the amounts hidden. */
class MainHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `the add menu's quick adds hide their amounts`() {
        // given
        val quickAdds = persistentListOf(Metro, Lunch, Tips)

        // when
        val left = amountsLeftOn {
            Screen { SampleBottomBar(expanded = true, quickAdds = quickAdds, baseData = Data) }
        }

        // then
        left shouldBe emptySet()
        said shouldContainAll listOf("Metro", "-**** EUR", "Lunch", "Any amount", "Tips", "+**** EUR")
    }

    @Test
    fun `the message over the bar hides what a quick add added`() {
        // given
        val value = previewTransaction(TransactionType.EXPENSE, Bank, amount = 2.2).getFromValue()
        val added = QuickAdded(TransactionId(UUID(0, 1)), Metro, value)

        // when
        val left = amountsLeftOn { Screen { Message(added = added) } }

        // then
        left shouldBe emptySet()
        said shouldContain "Added Metro, **** EUR"
    }

    @Test
    fun `the message over the bar hides what an automatic payment came to`() {
        // given
        val due = previewTransaction(TransactionType.EXPENSE, Bank, amount = 800.0, settled = false, title = "Rent")
        val rent = previewTransaction(TransactionType.EXPENSE, Bank, amount = 800.0, title = "Rent")
        val paid = AutoPaid(due = due, paid = rent, rule = mockk())

        // when
        val left = amountsLeftOn { Screen { Message(autoAdded = persistentListOf(paid)) } }

        // then
        left shouldBe emptySet()
        said shouldContain "Added automatically: Rent, **** EUR"
    }

    @Composable
    private fun BoxWithConstraintsScope.Message(
        added: QuickAdded? = null,
        autoAdded: ImmutableList<AutoPaid>? = null,
    ) = AddedMessage(added = added, autoAdded = autoAdded, baseData = Data, hiddenFraction = { 0f }, onUndo = {})

    @Composable
    private fun Screen(content: @Composable BoxWithConstraintsScope.() -> Unit) = NivyPreview {
        BoxWithConstraints(Modifier.fillMaxSize(), content = content)
    }

    private companion object {
        val Bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR")
        val Data = AppBaseData("EUR", persistentListOf(Bank), persistentListOf())
        val Metro = previewQuickAdd("Metro", TransactionType.EXPENSE, Bank, amount = 2.2, category = null)
        val Lunch = previewQuickAdd("Lunch", TransactionType.EXPENSE, Bank, amount = null, category = null)
        val Tips = previewQuickAdd("Tips", TransactionType.INCOME, Bank, amount = 20.0, category = null)
    }
}
