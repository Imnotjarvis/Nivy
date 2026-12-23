package com.nivy.planned

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.design.system.colors.Palette
import com.nivy.navigation.EditPlannedScreen
import com.nivy.planned.edit.EditPlannedScreenEvent
import com.nivy.planned.edit.EditPlannedScreenState
import com.nivy.planned.list.PlannedPaymentsScreenState
import com.nivy.planned.list.listed
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewPlannedPaymentRule
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID
import com.nivy.planned.edit.UI as PlanEditor
import com.nivy.planned.list.UI as PlannedPayments

/**
 * While the app hides its amounts, none reads on the planned payments' page or in a saved one's editor,
 * except the one typed in it.
 */
class PlannedPaymentsHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `the page hides its totals, each payment's amount, its sign kept, and what it comes to a month`() {
        amountsLeftOn { Page { PlannedPayments(state = Planned) } } shouldBe emptySet()

        words shouldContainAll listOf("Car insurance", "Rent", "Salary", "-**** EUR", "+**** EUR")
        words.map { it.replace('\u00A0', ' ') } shouldContainAll listOf(
            "**** EUR out",
            "**** EUR out, **** EUR in each month",
            "**** EUR a month",
        )
    }

    @Test
    fun `a planned payment's editor hides its saved amount`() {
        amountsLeftOn { Page { RentEditor() } } shouldBe emptySet()

        said shouldContain "Hidden"
    }

    @Test
    fun `another amount typed in the editor shows`() {
        AmountPrivacy.hidden = true

        tapThrough(tapNamed("Hidden"), tap("7"), tap("7"), tap("Enter")) { Page { RentEditor() } }

        words shouldContain "77.00 EUR"
    }

    // The editor of the saved rent, which takes another amount typed in it.
    @Composable
    private fun BoxWithConstraintsScope.RentEditor() {
        var amount by remember { mutableDoubleStateOf(RentEdited.amount) }
        PlanEditor(
            screen = EditPlannedScreen(plannedPaymentRuleId = UUID(0, 1), type = TransactionType.EXPENSE),
            state = RentEdited.copy(amount = amount),
            onEvent = { if (it is EditPlannedScreenEvent.OnAmountChanged) amount = it.newAmount },
        )
    }

    @Composable
    private fun Page(content: @Composable BoxWithConstraintsScope.() -> Unit) =
        NivyPreview(timeProvider = FixedTime) {
            // The keypad asks the app for a setting of its own, which a preview doesn't have.
            CompositionLocalProvider(LocalInspectionMode provides true) { content() }
        }

    private companion object {
        /** November 16, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 16, 12, 0))

        val Bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR", id = UUID(0, 10))
        val Savings =
            previewAccount("Savings", color = Palette.Green, icon = "safe", currency = "EUR", id = UUID(0, 11))
        val Housing = previewCategory("Housing", Palette.Orange, id = UUID(0, 20))

        // One paid once, then each kind that repeats.
        val Planned = PlannedPaymentsScreenState(
            currency = "EUR",
            categories = persistentListOf(Housing),
            accounts = persistentListOf(Bank, Savings),
            oneTimePlannedPayment = persistentListOf(
                listed(plan("Car insurance", 486.2, TransactionType.EXPENSE, interval = null)),
            ),
            oneTimeIncome = 0.0,
            oneTimeExpenses = 486.2,
            recurringPlannedPayment = persistentListOf(
                listed(
                    plan("Rent", 750.0, TransactionType.EXPENSE),
                    overdueSince = Instant.parse("2026-11-01T12:00:00Z"),
                ),
                listed(plan("Cloud storage", 30.0, TransactionType.EXPENSE, interval = 1 to IntervalType.YEAR)),
                listed(plan("To savings", 200.0, TransactionType.TRANSFER)),
                listed(plan("Salary", 2_100.0, TransactionType.INCOME)),
            ),
            recurringIncome = 2_100.0,
            recurringExpenses = 752.5,
            isOneTimePaymentsExpanded = true,
            isRecurringPaymentsExpanded = true,
        )

        val RentEdited = EditPlannedScreenState(
            oneTime = false,
            endDate = null,
            startDate = LocalDateTime.of(2026, 12, 1, 12, 0),
            intervalN = 1,
            intervalType = IntervalType.MONTH,
            initialTitle = "Rent",
            currency = "EUR",
            description = null,
            category = Housing,
            account = Bank,
            toAccount = null,
            creditCards = persistentListOf(),
            creditCard = null,
            amount = 750.0,
            transactionType = TransactionType.EXPENSE,
            categories = persistentListOf(Housing),
            mostUsedCategories = persistentListOf(),
            accounts = persistentListOf(Bank, Savings),
        )

        fun plan(
            title: String,
            amount: Double,
            type: TransactionType,
            interval: Pair<Int, IntervalType>? = 1 to IntervalType.MONTH,
        ): PlannedPaymentRule = previewPlannedPaymentRule(
            account = Bank.id,
            title = title,
            category = Housing.id.takeUnless { type == TransactionType.TRANSFER },
            amount = amount,
            startDate = Instant.parse("2026-12-01T12:00:00Z"),
            type = type,
            interval = interval,
            toAccount = Savings.id.takeIf { type == TransactionType.TRANSFER },
        )
    }
}
