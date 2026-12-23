package com.nivy.transaction

import com.nivy.base.model.TransactionType
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.wallet.data.EditTransactionDisplayLoan
import com.nivy.wallet.domain.data.CustomExchangeRateState
import com.nivy.wallet.ui.edit.core.AccountChoice
import com.nivy.wallet.ui.edit.core.CardCharge
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

// What the editor's tests draw and check: an expense saved and paid, and what else the editor opens.

internal val SampleBank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR")
internal val SampleTravelCard = previewAccount("Travel card", color = Palette.Red3, icon = "travel", currency = "USD")

// Stored colors are the palette's own: minimal colors turn them grey where they're drawn.
internal val SampleGroceries = previewCategory("Groceries", Palette.Green, "groceries")
internal val SampleRent = previewCategory("Rent", Palette.Orange, "house")
private val Salary = previewCategory("Salary", Palette.Yellow, "work")
internal val SampleCategories = persistentListOf(SampleGroceries, Salary, SampleRent)

internal val SampleHoliday = tag("Holiday")
private val Work = tag("Work")
internal val SampleTags = persistentListOf(SampleHoliday, Work, tag("Family"))

// A credit card of the bank's, and when it charges a purchase.
internal val SampleVisa = CreditCard(
    id = CreditCardId(UUID(0, 7)),
    account = SampleBank.id,
    name = NotBlankTrimmedString.unsafe("Visa"),
    chargeDay = 5,
    statementClosingDay = null,
    creditLimit = null,
)
internal val SampleCharge = CardCharge(day = LocalDate.of(2026, 12, 5), canMoveEarlier = true)

// The accounts to choose from, with what each holds.
internal val SampleAccounts = persistentListOf(
    AccountChoice(SampleBank, balance = 1_284.3, cards = persistentListOf(SampleVisa)),
    AccountChoice(previewAccount("Revolut", Palette.Nivy, "revolut", currency = "EUR"), balance = 312.08),
    AccountChoice(previewAccount("Cash", Palette.Green, "cash", currency = "EUR"), balance = 64.0),
    AccountChoice(previewAccount("Savings", Palette.Orange, "safe", currency = "EUR"), balance = 5_400.0),
    AccountChoice(SampleTravelCard, balance = 210.5),
)

// An account and its card, both with long names.
private val LongAccount = previewAccount("Joint household account", Palette.Blue, "bank", currency = "EUR").let {
    val card = SampleVisa.copy(account = it.id, name = NotBlankTrimmedString.unsafe("Family Mastercard Gold"))
    AccountChoice(it, balance = 1_284.3, cards = persistentListOf(card))
}

// A planned payment's due date.
internal val SampleDue: Instant = Instant.parse("2026-11-20T12:00:00Z")

internal val SampleExpense = EditTransactionViewState(
    transactionType = TransactionType.EXPENSE,
    initialTitle = "Groceries at Lidl",
    titleSuggestions = persistentListOf(),
    currency = "EUR",
    description = "Weekly shop",
    dateTime = Instant.parse("2026-11-03T17:30:00Z"),
    dueDate = null,
    accountChoices = SampleAccounts,
    account = SampleBank,
    toAccount = null,
    creditCard = null,
    charge = null,
    categories = SampleCategories,
    mostUsedCategories = persistentListOf(),
    category = SampleGroceries,
    amount = 42.5,
    canSave = true,
    hasChanges = false,
    displayLoanHelper = EditTransactionDisplayLoan(),
    repeatable = true,
    backgroundProcessingStarted = false,
    customExchangeRateState = CustomExchangeRateState(),
    tags = SampleTags,
    transactionAssociatedTags = persistentListOf(SampleHoliday.id),
    tagNames = persistentListOf("Holiday"),
    leftOut = false,
    loaded = true,
)

// Nothing set yet but the amount.
internal val NewExpense = SampleExpense.withoutTags().copy(
    initialTitle = null,
    description = null,
    dateTime = null,
    category = null,
    repeatable = false,
)

// Charged on December 5, tagged, and left out of the statistics: every row an expense can have.
internal val PaidByCard = SampleExpense.copy(
    creditCard = SampleVisa,
    charge = SampleCharge,
    transactionAssociatedTags = persistentListOf(SampleHoliday.id, Work.id),
    tagNames = persistentListOf("Holiday", "Work"),
    leftOut = true,
)

// Paid with a card of an account, both with long names.
internal val PaidByLongCard = PaidByCard.copy(
    accountChoices = persistentListOf(LongAccount, AccountChoice(SampleTravelCard, balance = 210.5)),
    account = LongAccount.account,
    creditCard = LongAccount.cards.single(),
    category = previewCategory("Groceries and household", Palette.Green, "groceries"),
)

internal val Deposit = SampleExpense.withoutTags().copy(
    initialTitle = "Flat deposit",
    amount = 10_000.0,
    category = SampleRent,
    description = "Paid back when we move out",
    leftOut = true,
)

// The rent planned for the 20th, not paid yet: its due date, no date of its own.
internal val PlannedRent = SampleExpense.withoutTags().copy(
    initialTitle = "Rent",
    amount = 950.0,
    category = SampleRent,
    description = null,
    dateTime = null,
    dueDate = SampleDue,
    repeatable = false,
)

internal val Income = SampleExpense.withoutTags().copy(
    transactionType = TransactionType.INCOME,
    initialTitle = "Salary",
    amount = 2_100.0,
    category = Salary,
    description = null,
)

// Money paid back on a loan, which the loan's record made.
internal val LoanRecord = SampleExpense.withoutTags().copy(
    initialTitle = "Paid back to Anna",
    amount = 200.0,
    category = null,
    description = null,
    displayLoanHelper = EditTransactionDisplayLoan(isLoan = true, isLoanRecord = true, loanName = "Anna"),
)

// A hundred euros sent to the dollar account, at 1.08 dollars to the euro.
internal val HolidayMoney = SampleExpense.withoutTags().copy(
    transactionType = TransactionType.TRANSFER,
    initialTitle = "Holiday money",
    amount = 100.0,
    category = null,
    description = null,
    toAccount = SampleTravelCard,
    customExchangeRateState = CustomExchangeRateState(
        showCard = true,
        fromCurrencyCode = "EUR",
        toCurrencyCode = "USD",
        exchangeRate = 1.08,
        convertedAmount = 108.0,
    ),
)

private fun EditTransactionViewState.withoutTags() =
    copy(transactionAssociatedTags = persistentListOf(), tagNames = persistentListOf())

private fun tag(name: String) = Tag(
    id = TagId(UUID.nameUUIDFromBytes(name.toByteArray())),
    name = NotBlankTrimmedString.unsafe(name),
    creationTimestamp = Instant.parse("2026-01-01T00:00:00Z"),
)
