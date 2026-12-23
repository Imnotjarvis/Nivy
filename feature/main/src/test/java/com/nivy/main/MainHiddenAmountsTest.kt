package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
