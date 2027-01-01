package com.nivy.quickadd

import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Palette
import com.nivy.navigation.QuickAddsScreen
import com.nivy.quickadd.list.QuickAddsState
import com.nivy.ui.testing.BackToPageTest
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewQuickAdd
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import com.nivy.quickadd.list.UI as QuickAddList

/** Where the quick adds are once one's editor is gone back from. */
class QuickAddsBackTest : BackToPageTest() {
    @Test
    fun `back from a quick add's editor, the list is where it was left`() {
        val bank = previewAccount("Bank", Palette.Blue3, icon = "bank", currency = "EUR")
        val quickAdds = (1..12).map { previewQuickAdd("Bus $it", TransactionType.EXPENSE, bank, 2.0, category = null) }
        val baseData = AppBaseData("EUR", accounts = persistentListOf(bank), categories = persistentListOf())

        foundWhereItWasLeft(QuickAddsScreen, open = tap("Bus 6")) {
            QuickAddList(QuickAddsState(quickAdds.toImmutableList(), baseData, reorderVisible = false), onEvent = {})
        }
    }
}
