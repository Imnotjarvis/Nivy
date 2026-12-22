package com.nivy.planned.list

import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/** Planned payments' arrow and title sit where every page's do. */
class PlannedPaymentsHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `the header is where every page has it`() = assertHeader {
        NivyPreview {
            UI(
                state = PlannedPaymentsScreenState(
                    currency = "EUR",
                    categories = persistentListOf(),
                    accounts = persistentListOf(),
                    oneTimePlannedPayment = persistentListOf(),
                    oneTimeIncome = 0.0,
                    oneTimeExpenses = 0.0,
                    recurringPlannedPayment = persistentListOf(),
                    recurringIncome = 0.0,
                    recurringExpenses = 0.0,
                    isOneTimePaymentsExpanded = true,
                    isRecurringPaymentsExpanded = true,
                ),
            )
        }
    }
}
