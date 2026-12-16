package com.nivy.wallet.ui.component.transaction

import androidx.compose.foundation.lazy.LazyColumn
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.data.model.TransactionId
import com.nivy.data.model.AccountId
import com.nivy.data.model.Transfer
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

/** A transaction list's due sections and its days' panels, in light and dark, in both color modes. */
@RunWith(TestParameterInjector::class)
class TransactionsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot payments to come and a paid one with a tag`() {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = FixedTime) {
                LazyColumn {
                    transactions(
                        baseData = AppBaseData("EUR", persistentListOf(Bank), persistentListOf()),
                        upcoming = DueSection(
                            trns = persistentListOf(salary, gym),
                            expanded = true,
                            stats = IncomeExpensePair(income = BigDecimal("1800"), expense = BigDecimal("45")),
                        ),
                        overdue = null,
                        history = persistentListOf(
                            TransactionHistoryDateDivider(
                                date = LocalDate.of(2026, 11, 5),
                                income = 0.0,
                                expenses = 32.5,
                            ),
                            TransactionHistoryEntry(transaction = dinner, tags = persistentListOf(Holiday)),
                        ),
                        emptyStateTitle = "",
                        emptyStateText = "",
                        shouldShowAccountSpecificColorInTransactions = false,
                        onPayOrGet = {},
                        setUpcomingExpanded = {},
                        setOverdueExpanded = {},
                    )
                }
            }
        }
    }

    @Test
    fun `snapshot a planned transfer to come`() {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = FixedTime) {
                LazyColumn {
                    transactions(
                        baseData = AppBaseData("EUR", persistentListOf(Bank, Savings), persistentListOf()),
                        upcoming = DueSection(
                            trns = persistentListOf(savings),
                            expanded = true,
                            stats = IncomeExpensePair(income = BigDecimal.ZERO, expense = BigDecimal.ZERO),
                        ),
                        overdue = null,
                        history = persistentListOf(),
                        emptyStateTitle = "",
                        emptyStateText = "",
                        shouldShowAccountSpecificColorInTransactions = false,
                        onPayOrGet = {},
                        setUpcomingExpanded = {},
                        setOverdueExpanded = {},
                    )
                }
            }
        }
    }

    @Test
    fun `snapshot a transfer to another currency, to an account deleted since`() {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = FixedTime) {
                LazyColumn {
                    transactions(
                        baseData = AppBaseData("EUR", persistentListOf(Bank), persistentListOf()),
                        upcoming = null,
                        overdue = null,
                        history = persistentListOf(
                            TransactionHistoryDateDivider(
                                date = LocalDate.of(2026, 11, 6),
                                income = 0.0,
                                expenses = 0.0,
                            ),
                            TransactionHistoryEntry(transaction = toDeletedAccount, tags = persistentListOf()),
                        ),
                        emptyStateTitle = "",
                        emptyStateText = "",
                        shouldShowAccountSpecificColorInTransactions = false,
                        onPayOrGet = {},
                        setUpcomingExpanded = {},
                        setOverdueExpanded = {},
                    )
                }
            }
        }
    }

    @Test
    fun `snapshot a paid expense and a transfer left out of the statistics`() {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = FixedTime) {
                LazyColumn {
                    transactions(
                        baseData = AppBaseData("EUR", persistentListOf(Bank, Savings), persistentListOf(Housing)),
                        upcoming = null,
                        overdue = null,
                        history = persistentListOf(
                            // The day's totals leave them out.
                            TransactionHistoryDateDivider(
                                date = LocalDate.of(2026, 11, 3),
                                income = 0.0,
                                expenses = 0.0,
                            ),
                            TransactionHistoryEntry(transaction = deposit, tags = persistentListOf()),
                            TransactionHistoryEntry(transaction = toSavings, tags = persistentListOf()),
                        ),
                        emptyStateTitle = "",
                        emptyStateText = "",
                        shouldShowAccountSpecificColorInTransactions = false,
                        onPayOrGet = {},
                        setUpcomingExpanded = {},
                        setOverdueExpanded = {},
                    )
                }
            }
        }
    }

    @Test
    fun `snapshot a payment to come and overdue ones under Skip all, one with its notes`() {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = FixedTime) {
                LazyColumn {
                    transactions(
                        baseData = AppBaseData("EUR", persistentListOf(Bank), persistentListOf(Shopping)),
                        upcoming = DueSection(
                            trns = persistentListOf(phone),
                            expanded = true,
                            stats = IncomeExpensePair(income = BigDecimal.ZERO, expense = BigDecimal("25")),
                        ),
                        overdue = DueSection(
                            trns = persistentListOf(rent, laptop),
                            expanded = true,
                            stats = IncomeExpensePair(income = BigDecimal.ZERO, expense = BigDecimal("1949")),
                        ),
                        history = persistentListOf(),
                        emptyStateTitle = "",
                        emptyStateText = "",
                        shouldShowAccountSpecificColorInTransactions = false,
                        onPayOrGet = {},
                        setUpcomingExpanded = {},
                        setOverdueExpanded = {},
                    )
                }
            }
        }
    }

    @Test
    fun `snapshot a day's rows as one panel, with a transfer and a row without a title, then the next day`() {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = FixedTime) {
                LazyColumn {
                    transactions(
                        baseData = AppBaseData(
                            "EUR",
                            persistentListOf(Bank, Savings),
                            persistentListOf(Restaurants, Transport, Work),
                        ),
                        upcoming = null,
                        overdue = null,
                        history = persistentListOf(
                            TransactionHistoryDateDivider(
                                date = LocalDate.of(2026, 11, 6),
                                income = 1_800.0,
                                expenses = 12.4,
                            ),
                            TransactionHistoryEntry(transaction = lunch),
                            TransactionHistoryEntry(transaction = monthlySavings),
                            TransactionHistoryEntry(transaction = busTicket),
                            TransactionHistoryEntry(transaction = payday),
                            TransactionHistoryDateDivider(
                                date = LocalDate.of(2026, 11, 5),
                                income = 0.0,
                                expenses = 32.5,
                            ),
                            TransactionHistoryEntry(transaction = dinner),
                        ),
                        emptyStateTitle = "",
                        emptyStateText = "",
                        shouldShowAccountSpecificColorInTransactions = false,
                        onPayOrGet = {},
                        setUpcomingExpanded = {},
                        setOverdueExpanded = {},
                    )
                }
            }
        }
    }

    // Due ahead: its due date and amount in orange.
    private val phone = Expense(
        id = TransactionId(UUID(0, 40)),
        title = NotBlankTrimmedString.unsafe("Phone bill"),
        description = null,
        category = null,
        time = Instant.parse("2026-11-20T09:00:00Z"),
        settled = false,
        metadata = NoMetadata,
        value = eur(25.0),
        account = Bank.id,
    )

    private val rent = Expense(
        id = TransactionId(UUID(0, 41)),
        title = NotBlankTrimmedString.unsafe("Rent"),
        description = null,
        category = null,
        time = Instant.parse("2026-11-01T09:00:00Z"),
        settled = false,
        metadata = NoMetadata,
        value = eur(650.0),
        account = Bank.id,
    )

    // Bought on a card in October and charged on November 5, unpaid since: its purchase date, then its
    // description, cut after its second line.
    private val laptop = Expense(
        id = TransactionId(UUID(0, 42)),
        title = NotBlankTrimmedString.unsafe("Laptop"),
        description = NotBlankTrimmedString.unsafe(
            "Paid in three parts with no interest: the second is charged on the card in December, " +
                "the third in January, each on the 5th"
        ),
        category = Shopping.id,
        time = Instant.parse("2026-11-05T09:00:00Z"),
        settled = false,
        metadata = NoMetadata.copy(purchaseDateTime = Instant.parse("2026-10-12T15:00:00Z")),
        value = eur(1_299.0),
        account = Bank.id,
    )

    private val lunch = previewTransaction(
        type = TransactionType.EXPENSE,
        account = Bank,
        amount = 8.9,
        time = Instant.parse("2026-11-06T12:00:00Z"),
        title = "Lunch",
        category = Restaurants.id,
        id = UUID(0, 43),
    )

    private val monthlySavings = previewTransaction(
        type = TransactionType.TRANSFER,
        account = Bank,
        amount = 200.0,
        time = Instant.parse("2026-11-06T10:00:00Z"),
        title = "Monthly savings",
        toAccount = Savings,
        id = UUID(0, 44),
    )

    // Without a title: its chips take the title's place.
    private val busTicket = previewTransaction(
        type = TransactionType.EXPENSE,
        account = Bank,
        amount = 3.5,
        time = Instant.parse("2026-11-06T08:00:00Z"),
        category = Transport.id,
        id = UUID(0, 45),
    )

    private val payday = previewTransaction(
        type = TransactionType.INCOME,
        account = Bank,
        amount = 1_800.0,
        time = Instant.parse("2026-11-06T07:00:00Z"),
        title = "Salary",
        category = Work.id,
        id = UUID(0, 46),
    )

    private val deposit = Expense(
        id = TransactionId(UUID(0, 5)),
        title = NotBlankTrimmedString.unsafe("Deposit for the flat"),
        description = null,
        category = Housing.id,
        time = Instant.parse("2026-11-03T17:30:00Z"),
        settled = true,
        metadata = NoMetadata.copy(leftOut = true),
        value = eur(10_000.0),
        account = Bank.id,
    )

    private val toSavings = Transfer(
        id = TransactionId(UUID(0, 6)),
        title = NotBlankTrimmedString.unsafe("Savings"),
        description = null,
        category = null,
        time = Instant.parse("2026-11-03T09:00:00Z"),
        settled = true,
        metadata = NoMetadata.copy(leftOut = true),
        fromAccount = Bank.id,
        fromValue = eur(500.0),
        toAccount = Savings.id,
        toValue = eur(500.0),
    )

    // To a dollar account deleted since, so the list has no account by its id.
    private val toDeletedAccount = Transfer(
        id = TransactionId(UUID(0, 4)),
        title = NotBlankTrimmedString.unsafe("Savings abroad"),
        description = null,
        category = null,
        time = Instant.parse("2026-11-06T10:00:00Z"),
        settled = true,
        metadata = NoMetadata,
        fromAccount = Bank.id,
        fromValue = eur(1_234.5),
        toAccount = AccountId(UUID(0, 11)),
        toValue = PositiveValue(PositiveDouble.unsafe(1_345.6), AssetCode.unsafe("USD")),
    )

    private val salary = Income(
        id = TransactionId(UUID(0, 1)),
        title = NotBlankTrimmedString.unsafe("Salary"),
        description = null,
        category = null,
        time = Instant.parse("2026-11-27T09:00:00Z"),
        settled = false,
        metadata = NoMetadata,
        value = eur(1_800.0),
        account = Bank.id,
    )

    private val gym = Expense(
        id = TransactionId(UUID(0, 2)),
        title = NotBlankTrimmedString.unsafe("Gym"),
        description = null,
        category = null,
        time = Instant.parse("2026-11-20T09:00:00Z"),
        settled = false,
        metadata = NoMetadata,
        value = eur(45.0),
        account = Bank.id,
    )

    private val savings = Transfer(
        id = TransactionId(UUID(0, 4)),
        title = NotBlankTrimmedString.unsafe("Savings"),
        description = null,
        category = null,
        time = Instant.parse("2026-12-01T09:00:00Z"),
        settled = false,
        metadata = NoMetadata,
        fromAccount = Bank.id,
        fromValue = eur(200.0),
        toAccount = Savings.id,
        toValue = eur(200.0),
    )

    private val dinner = Expense(
        id = TransactionId(UUID(0, 3)),
        title = NotBlankTrimmedString.unsafe("Dinner out"),
        description = null,
        category = null,
        time = Instant.parse("2026-11-05T20:00:00Z"),
        settled = true,
        metadata = NoMetadata,
        value = eur(32.5),
        account = Bank.id,
    )

    private fun eur(amount: Double) = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.unsafe("EUR"))

    private companion object {
        // Stored colors are the palette's own: minimal colors turn them grey where they're drawn.
        val Bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR", id = UUID(0, 10))
        val Savings =
            previewAccount("Savings", color = Palette.Green, icon = "safe", currency = "EUR", id = UUID(0, 12))

        val Housing = previewCategory("Housing", Palette.Orange, "house", id = UUID(0, 30))
        val Shopping = previewCategory("Shopping", Palette.Purple1, "shopping", id = UUID(0, 31))
        val Restaurants = previewCategory("Restaurants", Palette.Orange2, "restaurant", id = UUID(0, 32))
        val Transport = previewCategory("Transport", Palette.Blue3, "transport", id = UUID(0, 33))
        val Work = previewCategory("Work", Palette.Green, "work", id = UUID(0, 34))

        val Holiday = Tag(
            id = TagId(UUID(0, 20)),
            name = NotBlankTrimmedString.unsafe("Holiday"),
            creationTimestamp = Instant.EPOCH,
        )

        val NoMetadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )

        /** November 7, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))
    }
}
