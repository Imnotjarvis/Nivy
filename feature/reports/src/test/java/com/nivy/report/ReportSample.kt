package com.nivy.report

import androidx.compose.ui.graphics.Color
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.Transaction
import com.nivy.design.system.colors.Palette
import com.nivy.reports.ReportFilter
import com.nivy.reports.ReportScreenState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

/**
 * Reports on December 14, 2026, for the screenshots: a quarter on two of four accounts whose
 * figures add up, the same filter narrowed by amount and keywords, the quarter on DSK alone with a
 * transfer out of it, a month that matched nothing, and the page before any filter.
 */
internal object ReportSample {
    /** December 14, 2026, noon, in UTC. */
    val December14 = FixedTimeProvider(LocalDateTime.of(2026, 12, 14, 12, 0))

    private val Cash = previewAccount("Cash", color = Palette.Green, icon = "cash", currency = "EUR", id = UUID(0, 1))
    private val Dsk = previewAccount("DSK", color = Palette.Blue3, icon = "bank", currency = "EUR", id = UUID(0, 2))
    private val Phyre = previewAccount("phyre", color = Palette.Orange, currency = "EUR", id = UUID(0, 3))
    private val Revolut =
        previewAccount("Revolut", color = Palette.Nivy, icon = "revolut", currency = "EUR", id = UUID(0, 4))
    private val Accounts = persistentListOf(Cash, Dsk, Phyre, Revolut)

    // As the report's own list: "Unspecified" first, for transactions without a category.
    private val Unspecified = previewCategory("Unspecified", color = Color(0xFF939199), id = UUID(0, 10))
    private val Salary = previewCategory("Salary", color = Palette.Green, icon = "work", id = UUID(0, 11))
    private val Groceries = previewCategory("Groceries", color = Palette.Orange, icon = "groceries", id = UUID(0, 12))
    private val Home = previewCategory("Home", color = Palette.Blue, icon = "house", id = UUID(0, 13))
    private val Pets = previewCategory("Pets", color = Palette.Red3, icon = "pet", id = UUID(0, 14))
    private val Categories = persistentListOf(Unspecified, Salary, Groceries, Home, Pets)

    private val Lidl = paid(TransactionType.EXPENSE, Cash, 86.4, "2026-12-10T10:00:00Z", "Lidl", Groceries, 21)
    private val Rent = paid(TransactionType.EXPENSE, Dsk, 1_200.0, "2026-12-01T09:00:00Z", "Rent", Home, 22)
    private val Pay = paid(TransactionType.INCOME, Dsk, 2_500.0, "2026-11-28T09:00:00Z", "Salary", Salary, 23)
    private val Vet = paid(TransactionType.EXPENSE, Dsk, 145.26, "2026-10-15T16:00:00Z", "Vet", Pets, 24)

    // From the bank account into Cash, untitled: the row shows the two accounts.
    private val ToCash = previewTransaction(
        type = TransactionType.TRANSFER,
        account = Dsk,
        toAccount = Cash,
        amount = 300.0,
        time = Instant.parse("2026-12-05T18:00:00Z"),
        id = UUID(0, 25),
    )

    /** Oct 1 to Dec 31, Cash and DSK (2 of 4 accounts), all categories, income and expenses. */
    private val Quarter = ReportFilter.emptyFilter().copy(
        id = UUID(0, 30),
        trnTypes = listOf(TransactionType.INCOME, TransactionType.EXPENSE),
        period = TimePeriod(
            fromToRange = FromToTimeRange(
                from = Instant.parse("2026-10-01T00:00:00Z"),
                to = Instant.parse("2026-12-31T23:59:59Z"),
            ),
        ),
        accounts = listOf(Cash, Dsk),
        categories = Categories,
    )

    /** The quarter's four transactions, adding up: 2,500.00 in, 86.40 + 1,200.00 + 145.26 = 1,431.66 out. */
    val Results = ReportScreenState(
        baseCurrency = "EUR",
        balance = 1_068.34,
        income = 2_500.0,
        expenses = 1_431.66,
        history = persistentListOf(
            TransactionHistoryDateDivider(LocalDate.of(2026, 12, 10), income = 0.0, expenses = 86.4),
            TransactionHistoryEntry(Lidl),
            TransactionHistoryDateDivider(LocalDate.of(2026, 12, 1), income = 0.0, expenses = 1_200.0),
            TransactionHistoryEntry(Rent),
            TransactionHistoryDateDivider(LocalDate.of(2026, 11, 28), income = 2_500.0, expenses = 0.0),
            TransactionHistoryEntry(Pay),
            TransactionHistoryDateDivider(LocalDate.of(2026, 10, 15), income = 0.0, expenses = 145.26),
            TransactionHistoryEntry(Vet),
        ),
        categories = Categories,
        accounts = Accounts,
        filter = Quarter,
        accountIdFilters = persistentListOf(Cash.id.value, Dsk.id.value),
        transactions = persistentListOf(Lidl, Rent, Pay, Vet),
    )

    /**
     * The quarter from 50.00 to 2,000.00 EUR, with "rent" and without "deposit": the rent alone, a
     * scope long enough to wrap.
     */
    val Narrowed = ReportScreenState(
        baseCurrency = "EUR",
        balance = -1_200.0,
        income = 0.0,
        expenses = 1_200.0,
        history = persistentListOf(
            TransactionHistoryDateDivider(LocalDate.of(2026, 12, 1), income = 0.0, expenses = 1_200.0),
            TransactionHistoryEntry(Rent),
        ),
        categories = Categories,
        accounts = Accounts,
        filter = Quarter.copy(
            id = UUID(0, 31),
            minAmount = 50.0,
            maxAmount = 2_000.0,
            includeKeywords = listOf("rent"),
            excludeKeywords = listOf("deposit"),
        ),
        accountIdFilters = persistentListOf(Cash.id.value, Dsk.id.value),
        transactions = persistentListOf(Rent),
    )

    /**
     * The quarter on DSK, the bank account, alone, transfers among its types: its three
     * transactions and a 300.00 EUR transfer to Cash, which leaves the report's one account. Left
     * apart, 2,500.00 in and 145.26 + 1,200.00 = 1,345.26 out; the cash flow counts the transfer out
     * either way, as the report does, 2,500.00 - 1,345.26 - 300.00 = 854.74.
     */
    val WithTransfer = ReportScreenState(
        baseCurrency = "EUR",
        balance = 854.74,
        income = 2_500.0,
        expenses = 1_345.26,
        transfersOut = 300.0,
        history = persistentListOf(
            // A day of transfers alone has no total.
            TransactionHistoryDateDivider(LocalDate.of(2026, 12, 5), income = 0.0, expenses = 0.0),
            TransactionHistoryEntry(ToCash),
            TransactionHistoryDateDivider(LocalDate.of(2026, 12, 1), income = 0.0, expenses = 1_200.0),
            TransactionHistoryEntry(Rent),
            TransactionHistoryDateDivider(LocalDate.of(2026, 11, 28), income = 2_500.0, expenses = 0.0),
            TransactionHistoryEntry(Pay),
            TransactionHistoryDateDivider(LocalDate.of(2026, 10, 15), income = 0.0, expenses = 145.26),
            TransactionHistoryEntry(Vet),
        ),
        categories = Categories,
        accounts = Accounts,
        filter = Quarter.copy(
            id = UUID(0, 33),
            trnTypes = listOf(TransactionType.INCOME, TransactionType.EXPENSE, TransactionType.TRANSFER),
            accounts = listOf(Dsk),
        ),
        accountIdFilters = persistentListOf(Dsk.id.value),
        transactions = persistentListOf(ToCash, Rent, Pay, Vet),
        showTransfersAsIncExpCheckbox = true,
    )

    /** The same with the transfers counted: the one out is one more expense, 1,645.26 out. */
    val TransfersCounted = WithTransfer.copy(
        expenses = 1_645.26,
        treatTransfersAsIncExp = true,
    )

    /** December, Revolut alone, all categories, income and expenses: nothing on Revolut this month. */
    val NoMatches = ReportScreenState(
        baseCurrency = "EUR",
        categories = Categories,
        accounts = Accounts,
        filter = Quarter.copy(
            id = UUID(0, 32),
            period = TimePeriod(month = Month.fromMonthValue(12), year = 2026),
            accounts = listOf(Revolut),
        ),
        accountIdFilters = persistentListOf(Revolut.id.value),
    )

    val NoFilter = ReportScreenState(
        baseCurrency = "EUR",
        categories = Categories,
        accounts = Accounts,
    )

    private fun paid(
        type: TransactionType,
        account: Account,
        amount: Double,
        time: String,
        title: String,
        category: Category,
        id: Long,
    ): Transaction = previewTransaction(
        type = type,
        account = account,
        amount = amount,
        time = Instant.parse(time),
        title = title,
        category = category.id,
        id = UUID(0, id),
    )
}
