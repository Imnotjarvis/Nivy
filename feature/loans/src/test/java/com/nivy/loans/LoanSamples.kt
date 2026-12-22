package com.nivy.loans

import androidx.compose.ui.graphics.Color
import com.nivy.base.model.LoanRecordType
import com.nivy.base.model.LoanType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanId
import com.nivy.data.model.LoanRecord
import com.nivy.data.model.LoanRecordId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.design.system.colors.Palette
import com.nivy.loans.loan.LoanScreenState
import com.nivy.loans.loan.data.DisplayLoan
import com.nivy.loans.loan.data.DisplayLoanRecord
import com.nivy.loans.loandetails.LoanDetailsScreenState
import com.nivy.wallet.domain.pure.loan.progress
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewLoan
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

/**
 * The loans the screenshot tests show, in euros: three open, a car borrowed and part paid back, a
 * laptop lent and part got back, and money from Mum with nothing paid yet; two paid back, a flat's
 * deposit lent and a bike borrowed. On a stopped clock, November 7, 2026, noon, in UTC.
 */
internal object LoanSamples {
    /** November 7, 2026, noon, in UTC. */
    val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))

    val Bank = previewAccount("Bank", color = Palette.Blue3, icon = "bank", currency = "EUR", id = UUID(0, 10))
    val Dollars = previewAccount("Dollars", color = Palette.Green, icon = "cash", currency = "USD", id = UUID(0, 11))
    val Accounts = persistentListOf(Bank, Dollars)

    val Car = loan(1, "Car", 12_000.0, LoanType.BORROW, Palette.Blue, "vehicle", date(2026, 3, 3))
    val Laptop = loan(2, "Sam's laptop", 900.0, LoanType.LEND, Palette.Green, "programming", date(2026, 6, 14))
    val Mum = loan(3, "Mum", 500.0, LoanType.BORROW, Palette.Orange, "family", date(2026, 10, 1))
    val Deposit = loan(4, "Flat deposit", 1_500.0, LoanType.LEND, Palette.Purple1, "house", date(2025, 9, 1))
    val Bike = loan(5, "Bike", 600.0, LoanType.BORROW, Palette.Red, "transport", date(2025, 4, 12))

    /** For the narrow phone: the laptop's loan under a name too long for its line. */
    val LongName = Laptop.copy(name = NotBlankTrimmedString.unsafe("Deposit for the flat in Lisbon"))

    // On the list: what each one's records come to.
    val CarShown = shown(Car, total = 12_000.0, paid = 4_800.0)
    val LaptopShown = shown(Laptop, total = 900.0, paid = 300.0)
    val MumShown = shown(Mum, total = 500.0, paid = 0.0)
    val DepositShown = shown(Deposit, total = 1_500.0, paid = 1_500.0)
    val BikeShown = shown(Bike, total = 600.0, paid = 600.0)

    val Open = listOf(CarShown, LaptopShown, MumShown)
    val PaidBack = listOf(DepositShown, BikeShown)

    /**
     * The loans list with [open] and [paidBack] loans, its totals of the open ones as the view model
     * sums them: what's left of each, by its type, and how many there are.
     */
    fun listState(
        open: List<DisplayLoan> = Open,
        paidBack: List<DisplayLoan> = PaidBack,
    ): LoanScreenState {
        val (borrowed, lent) = open.partition { it.loan.type == LoanType.BORROW }
        return LoanScreenState(
            baseCurrency = "EUR",
            completedLoans = paidBack.toImmutableList(),
            pendingLoans = open.toImmutableList(),
            accounts = Accounts,
            loanModalData = null,
            reorderModalVisible = false,
            totalOwe = borrowed.sumOf { it.loanTotalAmount - it.amountPaid },
            totalOwed = lent.sumOf { it.loanTotalAmount - it.amountPaid },
            oweCount = borrowed.size,
            owedCount = lent.size,
            dateTime = FixedTime.utcNow(),
        )
    }

    // The car's payments, newest first, as the page lists them: paid back from the bank, the
    // interest, more borrowed for the insurance, and paid back in dollars, counting as 184.20 EUR.
    val CarPayment = record(Car, 400.0, date(2026, 11, 7), LoanRecordType.DECREASE, Bank)
    val CarInterest = record(Car, 35.0, date(2026, 10, 7), LoanRecordType.DECREASE, Bank, "October's interest")
        .copy(interest = true)
    val CarMore = record(Car, 1_000.0, date(2026, 9, 7), LoanRecordType.INCREASE, Bank, "For the insurance")
    val CarInDollars = record(Car, 200.0, date(2026, 8, 7), LoanRecordType.DECREASE, Dollars)
        .copy(convertedAmount = PositiveDouble.unsafe(184.20))
    val CarRecords = listOf(CarPayment, CarInterest, CarMore, CarInDollars)

    // The laptop's money got back into the bank.
    val LaptopGotBack = record(Laptop, 300.0, date(2026, 10, 20), LoanRecordType.DECREASE, Bank)

    /** A loan's page with its [records], newest first, its progress what they come to. */
    fun pageState(
        loan: Loan,
        records: List<LoanRecord>,
        waiting: Boolean = false,
    ) = LoanDetailsScreenState(
        baseCurrency = "EUR",
        loan = loan,
        displayLoanRecords = records.map { record ->
            val account = Accounts.first { it.id == record.account }
            DisplayLoanRecord(
                loanRecord = record,
                account = account,
                loanRecordCurrencyCode = account.asset.code,
                loanCurrencyCode = "EUR",
            )
        }.toImmutableList(),
        progress = loan.progress(records),
        accounts = Accounts,
        selectedLoanAccount = Bank,
        createLoanTransaction = false,
        loanModalData = null,
        loanRecordModalData = null,
        waitModalVisible = waiting,
        isDeleteModalVisible = false,
        dateTime = FixedTime.utcNow(),
    )

    private fun loan(
        id: Long,
        name: String,
        amount: Double,
        type: LoanType,
        color: Color,
        icon: String,
        dateTime: LocalDateTime,
    ): Loan = previewLoan(name, amount = amount, color = color, type = type, dateTime = dateTime, icon = icon)
        .copy(id = LoanId(UUID(1, id)), account = Bank.id, orderNum = id.toDouble())

    // As the view model shows a loan on the list: what's paid of its total, in its account's currency.
    private fun shown(loan: Loan, total: Double, paid: Double) = DisplayLoan(
        loan = loan,
        loanTotalAmount = total,
        amountPaid = paid,
        currencyCode = "EUR",
        percentPaid = paid / total,
        paidOff = paid >= total,
    )

    private fun record(
        loan: Loan,
        amount: Double,
        dateTime: LocalDateTime,
        type: LoanRecordType,
        account: Account,
        note: String? = null,
    ) = LoanRecord(
        id = LoanRecordId(UUID.nameUUIDFromBytes("${loan.name.value} $dateTime".toByteArray())),
        loan = loan.id,
        amount = PositiveDouble.unsafe(amount),
        note = note?.let(NotBlankTrimmedString::unsafe),
        dateTime = dateTime.toInstant(ZoneOffset.UTC),
        interest = false,
        account = account.id,
        convertedAmount = null,
        type = type,
    )

    // Noon on the day, in UTC.
    private fun date(year: Int, month: Int, day: Int) = LocalDateTime.of(year, month, day, 12, 0)
}
