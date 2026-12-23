package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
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
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDateTime

/** What the message over the page says was done, with its amount hidden, also as it shows. */
@RunWith(TestParameterInjector::class)
class UndoMessageHiddenTest(@TestParameter private val case: Case) : HiddenAmountsTest() {
    @Suppress("unused")
    enum class Case(internal val done: Undoable, internal val says: String) {
        Quick(Undoable.QuickAdded(payment("Metro", 2.2)), "Added Metro, **** EUR"),
        Automatic(Undoable.AddedAutomatically(listOf(payment("Rent", 800.0))), "Added automatically: Rent, **** EUR"),
        Paid(Undoable.Paid(payment("Rent", 650.0)), "Paid Rent, **** EUR"),
        PaidLate(
            Undoable.Paid(payment("Rent", 650.0, at = "2026-11-01T09:00:00Z")),
            "Paid Rent, **** EUR, on Nov 1",
        ),
        Nameless(Undoable.Paid(payment(title = null, 25.0)), "Paid **** EUR"),
        Skipped(Undoable.Skipped(listOf(payment("Phone bill", 25.0))), "Skipped Phone bill, **** EUR"),
        Deleted(Undoable.DeletedTransaction(payment("Lunch", 12.5)), "Deleted Lunch, **** EUR"),
        PlanDeleted(Undoable.DeletedPlannedPayment(Rent, Eur), "Deleted the planned payment: Rent, **** EUR"),
        LoanPaymentDeleted(Undoable.DeletedLoanPayment(CarPayment, Eur), "Deleted the payment of Oct 7, **** EUR"),
        ValueDeleted(Undoable.DeletedAccountValue(FundsWorth, Eur), "Deleted the value of Nov 1, **** EUR"),
    }

    @Test
    fun `the message hides its amount`() {
        // when
        val left = amountsLeftOn {
            NivyPreview(timeProvider = FixedTime) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    UndoMessage(done = case.done, categories = persistentListOf(), onUndo = {})
                }
            }
        }

        // then
        left shouldBe emptySet()
        said.map { it.replace('\u00A0', ' ') } shouldContain case.says
    }

    private companion object {
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 6, 12, 0))

        fun payment(title: String?, amount: Double, at: String = "2026-11-06T09:00:00Z"): Transaction =
            previewTransaction(
                type = TransactionType.EXPENSE,
                account = previewAccount("Bank", Palette.Blue3, currency = "EUR"),
                amount = amount,
                time = Instant.parse(at),
                title = title,
            )
    }
}
