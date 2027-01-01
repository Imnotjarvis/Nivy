package com.nivy.planned

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.design.system.colors.Palette
import com.nivy.planned.edit.EditPlannedScreenEvent
import com.nivy.planned.edit.Editor
import com.nivy.planned.edit.November16
import com.nivy.planned.edit.OnPhone
import com.nivy.planned.edit.PlanOfTransaction
import com.nivy.planned.edit.SampleRent
import com.nivy.planned.edit.SavedPlan
import com.nivy.planned.edit.withForm
import com.nivy.planned.list.PlannedPaymentsScreenState
import com.nivy.planned.list.listed
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.edit.core.ItemFormEvent
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewPlannedPaymentRule
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import java.time.Instant
import java.util.UUID
import com.nivy.planned.list.UI as PlannedPayments

/**
 * While the app hides its amounts, none reads on the planned payments' page or in a saved one's editor,
 * except the one typed in it. While it hides only some, each payment hides by its type.
 */
class PlannedPaymentsHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `the page hides its totals, each payment's amount, its sign kept, and what it comes to a month`() {
        amountsLeftOn {
            NivyPreview(timeProvider = November16) { PlannedPayments(state = Planned) }
        } shouldBe emptySet()

        words shouldContainAll listOf("Car insurance", "Rent", "Salary", "-**** EUR", "+**** EUR")
        words.map { it.replace('\u00A0', ' ') } shouldContainAll listOf(
            "**** EUR out",
            "**** EUR out, **** EUR in each month",
            "**** EUR a month",
        )
    }

    @Test
    fun `the page hides each payment, and what they come to, by its type`() {
        val moneyIn = "+2,100.00 EUR"
        val moneyOut = setOf(
            "-486.20 EUR",
            "486.20 EUR out",
            "-750.00 EUR",
            "-30.00 EUR",
            "2.50 EUR a month",
            "200.00 EUR",
        )

        pageHiding(BALANCES) shouldBe moneyOut + moneyIn + "752.50 EUR out, 2,100.00 EUR in each month"
        pageHiding(INCOME) shouldBe moneyOut + "752.50 EUR out, **** EUR in each month"
        pageHiding(SPENDING) shouldBe setOf(moneyIn, "**** EUR out, 2,100.00 EUR in each month")
        pageHiding(BALANCES, INCOME) shouldBe pageHiding(INCOME)
    }

    @Test
    fun `a planned payment's editor hides its saved amount, and what each account holds`() {
        amountsLeftOn { OnPhone { Editor(SampleRent) } } shouldBe emptySet()
        words shouldContain "Hidden"

        amountsLeftOn(tap("Pay with")) { OnPhone { Editor(SampleRent) } } shouldBe emptySet()
        words shouldContainAll listOf("Savings", "**** EUR")
    }

    @Test
    fun `the editor's amount hides by the plan's type, and what each account holds with the balances`() {
        val payWith = tap("Pay with")
        val held = setOf("1,284.30 EUR", "5,400.00 EUR")

        amountsLeftOn(payWith, hiding = setOf(BALANCES)) { OnPhone { Editor(SampleRent) } } shouldBe
            setOf("950.00 EUR")
        amountsLeftOn(payWith, hiding = setOf(INCOME)) { OnPhone { Editor(SampleRent) } } shouldBe
            held + "950.00 EUR"
        amountsLeftOn(payWith, hiding = setOf(SPENDING)) { OnPhone { Editor(SampleRent) } } shouldBe held
    }

    @Test
    fun `the editor's amount hides by the type it's changed to`() {
        var plan by mutableStateOf(SampleRent)

        // when
        amountsLeftOn({ plan = plan.withForm { copy(type = TransactionType.INCOME) } }, hiding = setOf(INCOME)) {
            OnPhone { Editor(plan, screen = SavedPlan) }
        }

        // then
        words shouldContain "Hidden"
        words shouldNotContain "950.00 EUR"
    }

    @Test
    fun `another amount typed in the editor shows`() {
        AmountPrivacy.hidden = true

        tapThrough(tap("Hidden"), tap("7"), tap("7"), tap("Enter")) { OnPhone { RentEditor() } }

        words shouldContain "77.00 EUR"
    }

    @Test
    fun `an amount a new plan is filled in with was saved elsewhere, so it's hidden`() {
        amountsLeftOn { OnPhone { Editor(SampleRent, screen = PlanOfTransaction) } } shouldBe emptySet()

        words shouldContain "Hidden"
    }

    // What can still be read on the page with only these groups hidden.
    private fun pageHiding(vararg groups: AmountGroup) = amountsLeftOn(hiding = groups.toSet()) {
        NivyPreview(timeProvider = November16) { PlannedPayments(state = Planned) }
    }

    // The editor of the saved rent, which takes another amount typed in it.
    @Composable
    private fun BoxWithConstraintsScope.RentEditor() {
        var plan by remember { mutableStateOf(SampleRent) }
        Editor(
            state = plan,
            onEvent = {
                val typed = (it as? EditPlannedScreenEvent.OnForm)?.event as? ItemFormEvent.OnAmountChanged
                if (typed != null) plan = plan.withForm { copy(amount = typed.amount) }
            },
        )
    }

    private companion object {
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
