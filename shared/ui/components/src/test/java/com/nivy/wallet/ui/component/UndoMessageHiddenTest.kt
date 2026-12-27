package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Transaction
import com.nivy.design.system.colors.Palette
import com.nivy.domain.Undoable
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.UndoMessagePaparazziTest.Companion.CarPayment
import com.nivy.wallet.ui.component.UndoMessagePaparazziTest.Companion.Eur
import com.nivy.wallet.ui.component.UndoMessagePaparazziTest.Companion.FundsWorth
import com.nivy.wallet.ui.component.UndoMessagePaparazziTest.Companion.Rent
import com.nivy.wallet.ui.component.UndoMessagePaparazziTest.Companion.Savings
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import com.nivy.wallet.utils.AmountKind
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDateTime

/** What the message over the page says was done, with its amount hidden, also as it shows, and with only others'. */
@RunWith(TestParameterInjector::class)
class UndoMessageHiddenTest(@TestParameter private val case: Case) : HiddenAmountsTest() {
    @Suppress("unused")
    enum class Case(
        internal val done: Undoable,
        internal val says: String,
        // The groups that hide its amount, each on its own.
        internal val hiddenWith: Set<AmountGroup> = setOf(AmountGroup.SPENDING),
    ) {
        Quick(Undoable.QuickAdded(payment("Metro", 2.2)), "Added Metro, **** EUR"),
        Automatic(Undoable.AddedAutomatically(listOf(payment("Rent", 800.0))), "Added automatically: Rent, **** EUR"),
        Paid(Undoable.Paid(payment("Rent", 650.0)), "Paid Rent, **** EUR"),
        PaidLate(
            Undoable.Paid(payment("Rent", 650.0, at = "2026-11-01T09:00:00Z")),
            "Paid Rent, **** EUR, on Nov 1",
        ),
        Nameless(Undoable.Paid(payment(title = null, 25.0)), "Paid **** EUR"),
        Received(
            Undoable.Paid(payment("Salary", 2_400.0, type = TransactionType.INCOME)),
            "Received Salary, **** EUR",
            hiddenWith = setOf(AmountGroup.INCOME),
        ),
        Moved(
            Undoable.Paid(payment("Savings", 200.0, type = TransactionType.TRANSFER)),
            "Transferred Savings, **** EUR",
        ),
        Skipped(Undoable.Skipped(listOf(payment("Phone bill", 25.0))), "Skipped Phone bill, **** EUR"),
        Deleted(Undoable.DeletedTransaction(payment("Lunch", 12.5)), "Deleted Lunch, **** EUR"),

        // It says a balance too.
        AdjustmentDeleted(
            Undoable.DeletedTransaction(payment("Adjust balance", 1_200.0, type = TransactionType.INCOME)),
            "Deleted Adjust balance, **** EUR",
            hiddenWith = AmountGroup.All,
        ),
        PlanDeleted(Undoable.DeletedPlannedPayment(Rent, Eur), "Deleted the planned payment: Rent, **** EUR"),
        LoanPaymentDeleted(
            Undoable.DeletedLoanPayment(CarPayment, Eur, AmountKind.Spending),
            "Deleted the payment of Oct 7, **** EUR",
        ),

        // Of a loan that was lent, what's paid back comes in.
        RepaymentDeleted(
            Undoable.DeletedLoanPayment(CarPayment, Eur, AmountKind.Income),
            "Deleted the payment of Oct 7, **** EUR",
            hiddenWith = setOf(AmountGroup.INCOME),
        ),

        // Worth that on another day, so with any of them.
        ValueDeleted(
            Undoable.DeletedAccountValue(FundsWorth, Eur),
            "Deleted the value of Nov 1, **** EUR",
            hiddenWith = AmountGroup.All,
        ),
    }

    @Test
    fun `the message hides its amount`() {
        // when
        val left = amountsLeftOn { Message() }

        // then
        left shouldBe emptySet()
        said.map { it.replace('\u00A0', ' ') } shouldContain case.says
    }

    @Test
    fun `with one group hidden, the message hides its amount when it's worked out from that one`() {
        AmountGroup.entries.forEach { group ->
            // when
            val left = amountsLeftOn(hiding = setOf(group)) { Message() }

            // then
            withClue(group) { left.isEmpty() shouldBe (group in case.hiddenWith) }
        }
    }

    @Composable
    private fun Message() = NivyPreview(timeProvider = FixedTime) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            UndoMessage(done = case.done, categories = persistentListOf(), onUndo = {})
        }
    }

    private companion object {
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 6, 12, 0))

        fun payment(
            title: String?,
            amount: Double,
            at: String = "2026-11-06T09:00:00Z",
            type: TransactionType = TransactionType.EXPENSE,
        ): Transaction = previewTransaction(
            type = type,
            account = previewAccount("Bank", Palette.Blue3, currency = "EUR"),
            amount = amount,
            time = Instant.parse(at),
            title = title,
            toAccount = Savings.takeIf { type == TransactionType.TRANSFER },
        )
    }
}
