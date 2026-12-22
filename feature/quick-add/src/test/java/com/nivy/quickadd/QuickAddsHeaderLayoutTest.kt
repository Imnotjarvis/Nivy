package com.nivy.quickadd

import com.nivy.quickadd.list.QuickAddsState
import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import com.nivy.quickadd.list.UI as QuickAddList

/** Quick adds' arrow and title sit where every page's do. */
class QuickAddsHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `the header is where every page has it`() = assertHeader {
        val baseData = AppBaseData(
            baseCurrency = "EUR",
            accounts = persistentListOf(),
            categories = persistentListOf(),
        )
        NivyPreview {
            QuickAddList(state = QuickAddsState(persistentListOf(), baseData, reorderVisible = false), onEvent = {})
        }
    }
}
