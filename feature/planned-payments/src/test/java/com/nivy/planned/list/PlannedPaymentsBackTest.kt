package com.nivy.planned.list

import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Palette
import com.nivy.navigation.PlannedPaymentsScreen
import com.nivy.ui.testing.BackToPageTest
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewPlannedPaymentRule
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.Instant

/** Where the planned payments are, once one's editor is gone back from and as they're opened anew. */
class PlannedPaymentsBackTest : BackToPageTest() {
    private val bank = previewAccount("Bank", Palette.Blue3, icon = "bank", currency = "EUR")
    private val state = PlannedPaymentsScreenState(
        currency = "EUR",
        categories = persistentListOf(),
        accounts = persistentListOf(bank),
        oneTimePlannedPayment = persistentListOf(),
        oneTimeIncome = 0.0,
        oneTimeExpenses = 0.0,
        recurringPlannedPayment = (1..8).map {
            listed(
                previewPlannedPaymentRule(
                    account = bank.id,
                    title = "Rent $it",
                    category = null,
                    amount = 750.0,
                    type = TransactionType.EXPENSE,
                    startDate = Instant.parse("2026-12-01T12:00:00Z"),
                )
            )
        }.toImmutableList(),
        recurringIncome = 0.0,
        recurringExpenses = 6_000.0,
        isOneTimePaymentsExpanded = true,
        isRecurringPaymentsExpanded = true,
    )

    @Test
    fun `back from one's editor, the list is where it was left`() {
        foundWhereItWasLeft(PlannedPaymentsScreen, open = tap("Rent 3")) { UI(state = state) }
    }

    @Test
    fun `opened anew, the list is at its top`() {
        startsAtItsTop(PlannedPaymentsScreen) { UI(state = state) }
    }
}
