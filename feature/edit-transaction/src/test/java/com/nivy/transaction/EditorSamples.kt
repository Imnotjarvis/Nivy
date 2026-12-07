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
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

// What the editor's tests draw and check: an expense saved and paid, the accounts, a card and a tag.

internal val SampleBank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR")
internal val SampleRevolut = previewAccount("Revolut", color = Palette.Nivy, icon = "revolut", currency = "USD")
internal val SampleGroceries = previewCategory("Groceries", Palette.Green, "groceries")

internal val SampleHoliday = Tag(
    id = TagId(UUID.nameUUIDFromBytes("Holiday".toByteArray())),
    name = NotBlankTrimmedString.unsafe("Holiday"),
    creationTimestamp = Instant.parse("2026-01-01T00:00:00Z"),
)

// A credit card of the bank's, and the day a purchase on it is charged.
internal val SampleVisa = CreditCard(
    id = CreditCardId(UUID(0, 7)),
    account = SampleBank.id,
    name = NotBlankTrimmedString.unsafe("Visa"),
    chargeDay = 5,
    statementClosingDay = null,
    creditLimit = null,
)
internal val SampleCharge: LocalDateTime = LocalDateTime.of(2026, 12, 5, 12, 0)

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
    creditCards = persistentListOf(),
    creditCard = null,
    chargeDate = null,
    canMoveChargeEarlier = false,
    accounts = persistentListOf(SampleBank, SampleRevolut),
    categories = persistentListOf(SampleGroceries),
    mostUsedCategories = persistentListOf(),
    account = SampleBank,
    toAccount = null,
    category = SampleGroceries,
    amount = 42.5,
    canSave = true,
    hasChanges = false,
    displayLoanHelper = EditTransactionDisplayLoan(),
    repeatable = true,
    backgroundProcessingStarted = false,
    customExchangeRateState = CustomExchangeRateState(),
    tags = persistentListOf(SampleHoliday),
    transactionAssociatedTags = persistentListOf(SampleHoliday.id),
    leftOut = false,
    loaded = true,
)

// The expense made a transfer to the dollar account, at 1.08 dollars to the euro.
internal val SampleTransfer = SampleExpense.copy(
    transactionType = TransactionType.TRANSFER,
    toAccount = SampleRevolut,
    customExchangeRateState = CustomExchangeRateState(
        showCard = true,
        fromCurrencyCode = "EUR",
        toCurrencyCode = "USD",
        exchangeRate = 1.08,
        convertedAmount = 45.9,
    ),
)
