package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewQuickAdd
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/** What the main screen draws over its tabs with an amount in it, with the amounts hidden. */
class MainHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `the add menu's quick adds hide their amounts`() {
        // when
        val left = amountsLeftOn { AddMenu() }

        // then
        left shouldBe emptySet()
        said shouldContainAll listOf("Metro", "-**** EUR", "Lunch", "Any amount", "Tips", "+**** EUR")
    }

    @Test
    fun `a quick add hides its amount with the income or the spending, as it's one or the other`() {
        mapOf(
            setOf(AmountGroup.BALANCES) to setOf("-2.20 EUR", "+20.00 EUR"),
            setOf(AmountGroup.INCOME) to setOf("-2.20 EUR"),
            setOf(AmountGroup.SPENDING) to setOf("+20.00 EUR"),
        ).forEach { (hidden, shown) ->
            amountsLeftOn(hiding = hidden) { AddMenu() } shouldBe shown
        }
    }

    @Composable
    private fun AddMenu() = Screen {
        SampleBottomBar(expanded = true, quickAdds = persistentListOf(Metro, Lunch, Tips), baseData = Data)
    }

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
