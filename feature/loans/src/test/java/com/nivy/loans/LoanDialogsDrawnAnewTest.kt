package com.nivy.loans

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.retain.LocalRetainedValuesStoreProvider
import androidx.compose.runtime.retain.retainManagedRetainedValuesStore
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.LoanRecordType
import com.nivy.base.model.LoanType
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanRecord
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.loans.loandetails.LoanRecordModal
import com.nivy.loans.loandetails.LoanRecordModalData
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.TestDateTimePicker
import com.nivy.ui.time.LocalDateTimePicker
import com.nivy.ui.time.impl.DateTimePicker
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID

/**
 * The dialogs of a loan and of a loan's payment drawn anew while they're open, as once the app is unlocked or as
 * Android recreates the page: they have what was filled in, as they had it.
 */
class LoanDialogsDrawnAnewTest : PageTapTest() {
    private var locked by mutableStateOf(false)

    // What's open is the view model's, which stays while the app is locked.
    private var loan by mutableStateOf<LoanModalData?>(null)
    private var payment by mutableStateOf<LoanRecordModalData?>(null)

    /** What the dialogs saved, whether each is to have a transaction, and for a payment, whether at today's rate. */
    private val loans = mutableListOf<Loan>()
    private val payments = mutableListOf<LoanRecord>()
    private val withTransaction = mutableListOf<Boolean>()
    private val atTodaysRate = mutableListOf<Boolean>()

    private var picker: DateTimePicker = TestDateTimePicker(time = LocalTime.of(9, 30)) { October1.toLocalDate() }

    /** What the dialog read as the test took a [look]. */
    private var seen = emptyList<String>()
    private val look = { seen = words }

    @Test
    fun `a new loan has all that was filled in, and is added with it`() {
        // given
        loan = NewLoan

        // when
        on(
            { LoanDialog() },
            *keys("5000"), tap("Enter"),
            type("Van", field = 0),
            tap("Lend money"),
            tap("Dollars"),
            tap("Also add it to Dollars's transactions"),
            tap("Today"), tap("12:00 PM"),
            tap("Color"), type("1E88E5", field = 1),
            type("For Sam", field = 2),
            *lockAndUnlock, look,
            tap("Add"),
        )

        // then
        seen shouldContainAll listOf("5,000.00 USD", "Van", "Thu, Oct\u00A01", "9:30 AM", "For Sam")
        loans shouldBe listOf(
            Loan(
                id = loans.first().id,
                name = NotBlankTrimmedString.unsafe("Van"),
                amount = PositiveDouble.unsafe(5_000.0),
                type = LoanType.LEND,
                color = ColorInt(0xFF1E88E5.toInt()),
                icon = null,
                account = LoanSamples.Dollars.id,
                note = NotBlankTrimmedString.unsafe("For Sam"),
                dateTime = October1,
                orderNum = 0.0,
            )
        )
        withTransaction shouldBe listOf(true)
    }

    @Test
    fun `a new payment has all that was filled in, and is added with it`() {
        // given
        payment = NewPayment

        // when
        on(
            { PaymentDialog() },
            *keys("50"), tap("Enter"),
            tap("This is interest"),
            tap("Dollars"),
            tap("Also add it to Dollars's transactions"),
            tap("Today"), tap("12:00 PM"),
            type("In cash", field = 0),
            *lockAndUnlock, look,
            tap("Add"),
        )

        // then
        seen shouldContainAll listOf("50.00 USD", "Thu, Oct\u00A01", "9:30 AM", "In cash")
        payments shouldBe listOf(
            LoanRecord(
                id = payments.first().id,
                loan = payments.first().loan,
                amount = PositiveDouble.unsafe(50.0),
                note = NotBlankTrimmedString.unsafe("In cash"),
                dateTime = October1.toInstant(ZoneOffset.UTC),
                interest = true,
                account = LoanSamples.Dollars.id,
                convertedAmount = null,
                type = LoanRecordType.DECREASE,
            )
        )
        withTransaction shouldBe listOf(true)
    }

    @Test
    fun `a day picked once the app is unlocked, in the picker left open over them, is theirs`() {
        // given: a picker that waits
        var pick: (LocalDate) -> Unit = {}
        picker = mockk { every { pickDate(any(), any(), any(), any()) } answers { pick = arg(3) } }
        loan = NewLoan
        payment = NewPayment

        listOf<@Composable BoxWithConstraintsScope.() -> Unit>({ LoanDialog() }, { PaymentDialog() }).forEach {
            // when
            on(it, closeSheet(), tap("Today"), *lockAndUnlock, { pick(October1.toLocalDate()) })

            // then
            words shouldContain "Thu, Oct\u00A01"
        }
    }

    @Test
    fun `a loan being edited has its changes, and can still go back to the account it had`() {
        // given
        loan = LoanModalData(loan = LoanSamples.Car, baseCurrency = "EUR", selectedAccount = LoanSamples.Bank)
        val changes = arrayOf(
            tap("12,000.00 EUR"),
            *keys("75"),
            tap("Enter"),
            type("Van", field = 0),
            tap("Dollars"),
            tap("Save"),
        )

        // when: the question about the other currency is open as the app locks
        on({ LoanDialog() }, *changes, *lockAndUnlock)

        // then
        words shouldContainAll listOf("75.00 USD", "Van", "Also add it to Dollars's transactions")
        words shouldNotContain Question
        loans.shouldBeEmpty()

        // when
        on({ LoanDialog() }, *changes, *lockAndUnlock, tap("Save"), closeSheet(), tap("Save"))

        // then
        loans shouldBe listOf(
            LoanSamples.Car.copy(name = NotBlankTrimmedString.unsafe("Van"), amount = PositiveDouble.unsafe(75.0))
        )
    }

    @Test
    fun `so does a payment being edited, at today's rate as ticked before`() {
        // given: it's in dollars, on a loan in euros
        payment = LoanRecordModalData(
            loanRecord = LoanSamples.CarInDollars,
            loanType = LoanType.BORROW,
            baseCurrency = "USD",
            loanAccountCurrencyCode = "EUR",
            selectedAccount = LoanSamples.Dollars,
        )
        val changes = arrayOf(tap("Borrowed more"), tap(TodaysRate), tap("Bank"))

        // when
        on({ PaymentDialog() }, *changes, *lockAndUnlock)

        // then
        words shouldContainAll listOf("200.00 EUR", "Also add it to Bank's transactions")
        words shouldNotContain TodaysRate

        // when
        on({ PaymentDialog() }, *changes, *lockAndUnlock, tap("Save"), closeSheet(), tap("Save"))

        // then
        payments shouldBe listOf(LoanSamples.CarInDollars.copy(type = LoanRecordType.INCREASE))
        atTodaysRate shouldBe listOf(true)
    }

    @Test
    fun `the number keys they start on don't come up again, closed by then or not`() {
        listOf(arrayOf(closeSheet()), keys("7")).forEach { steps ->
            // given
            loan = NewLoan
            payment = NewPayment

            // when: locked twice
            on({ LoanDialog() }, *steps, *lockAndUnlock, *lockAndUnlock)

            // then
            words shouldContainAll listOf("New loan", "0.00 EUR")
            words shouldNotContain "Enter"

            // when
            on({ PaymentDialog() }, *steps, *lockAndUnlock, *lockAndUnlock)

            // then
            words shouldContainAll listOf("New payment", "0.00 EUR")
            words shouldNotContain "Enter"
        }
    }

    @Test
    fun `closed, and another opened, they start empty, on the number keys`() {
        // given
        loan = NewLoan
        payment = NewPayment

        // when
        on(
            { LoanDialog() },
            *keys("50"), tap("Enter"), type("Van", field = 0), *lockAndUnlock,
            closeSheet(), { loan = NewLoan.copy(id = UUID.randomUUID()) }, look, closeSheet(),
        )

        // then
        seen shouldContainAll listOf("New loan", "Enter")
        seen shouldNotContain "Van"
        words shouldContainAll listOf("0.00 EUR", "Loan name")

        // when
        on(
            { PaymentDialog() },
            *keys("50"), tap("Enter"), type("In cash", field = 0), *lockAndUnlock,
            closeSheet(), { payment = NewPayment.copy(id = UUID.randomUUID()) }, look, closeSheet(),
        )

        // then
        seen shouldContainAll listOf("New payment", "Enter")
        seen shouldNotContain "In cash"
        words shouldContainAll listOf("0.00 EUR", "Note")
    }

    // Locked, the dialog is off the screen.
    private val lockAndUnlock = arrayOf(
        { locked = true },
        {
            words.shouldBeEmpty()
            locked = false
        },
    )

    @Composable
    private fun BoxWithConstraintsScope.LoanDialog() = LoanModal(
        modal = loan,
        onSave = { loan, createTransaction ->
            loans += loan
            withTransaction += createTransaction
        },
        accounts = LoanSamples.Accounts,
        dismiss = { loan = null },
    )

    @Composable
    private fun BoxWithConstraintsScope.PaymentDialog() = LoanRecordModal(
        modal = payment,
        onSave = { payment, createTransaction, recalculate ->
            payments += payment
            withTransaction += createTransaction
            atTodaysRate += recalculate
        },
        onDelete = {},
        dismiss = { payment = null },
        accounts = LoanSamples.Accounts,
    )

    // The dialog as the app has its pages: not there while it's locked, what they retain kept.
    private fun on(dialog: @Composable BoxWithConstraintsScope.() -> Unit, vararg steps: () -> Unit) =
        tapThrough(*steps) {
            NivyPreview(timeProvider = LoanSamples.FixedTime) {
                val kept = retainManagedRetainedValuesStore()
                if (!locked) {
                    // The keypad asks the app for a setting of its own, which a preview doesn't have.
                    CompositionLocalProvider(
                        LocalInspectionMode provides true,
                        LocalDateTimePicker provides picker,
                    ) {
                        LocalRetainedValuesStoreProvider(kept) { dialog() }
                    }
                }
            }
        }

    private companion object {
        const val Question = "Change the account?"
        const val TodaysRate = "Update the amount using today's exchange rates"

        val NewLoan = LoanModalData(
            loan = null,
            baseCurrency = "EUR",
            selectedAccount = LoanSamples.Bank,
            autoOpenAmountModal = true,
        )
        val NewPayment = LoanRecordModalData(
            loanRecord = null,
            loanType = LoanType.BORROW,
            baseCurrency = "EUR",
            selectedAccount = LoanSamples.Bank,
        )

        /** The day and the time picked. */
        val October1: LocalDateTime = LocalDateTime.of(2026, 10, 1, 9, 30)
    }
}
