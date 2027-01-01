package com.nivy.quickadd.edit

import com.nivy.base.model.TransactionType
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.navigation.EditQuickAddScreen
import com.nivy.wallet.ui.edit.core.AccountChoice
import com.nivy.wallet.ui.edit.core.ItemFormState
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewCreditCard
import kotlinx.collections.immutable.persistentListOf
import java.util.UUID

// What the quick add editor's tests draw and check: a coffee, a lunch of any amount, and what else one can be.

internal val SampleBank = previewAccount("Bank", Palette.Blue3, icon = "bank", currency = "EUR")
internal val SampleSavings = previewAccount("Savings", Palette.Purple1, icon = "safe", currency = "EUR")
internal val SampleVisa = previewCreditCard("Visa", SampleBank)

internal val SampleBar = previewCategory("Bar", Palette.Orange3, "coffee")
internal val SampleEatingOut = previewCategory("Eating out", Palette.Red3, "restaurant")

/** The editor opened on a quick add that's saved already. */
internal val SavedQuickAdd = EditQuickAddScreen(quickAddId = UUID(0, 1), type = TransactionType.EXPENSE)

/** The editor opened on a new quick add with nothing given, as from the quick adds' list. */
internal val BlankQuickAdd = EditQuickAddScreen(quickAddId = null, type = TransactionType.EXPENSE)

/** The editor opened on a new quick add of a transaction's: its amount, account, category and title. */
internal val QuickAddOfTransaction = BlankQuickAdd.copy(
    amount = 3.5,
    accountId = SampleBank.id.value,
    categoryId = SampleBar.id.value,
    title = "Coffee",
)

internal val SampleCoffee = ItemFormState(
    type = TransactionType.EXPENSE,
    amount = 3.5,
    initialTitle = "Coffee",
    currency = "EUR",
    accountChoices = persistentListOf(
        AccountChoice(SampleBank, balance = 1_284.3, cards = persistentListOf(SampleVisa)),
        AccountChoice(SampleSavings, balance = 5_400.0),
    ),
    account = SampleBank,
    categories = persistentListOf(SampleBar, SampleEatingOut),
    category = SampleBar,
    canSave = true,
    loaded = true,
)

// Entered each time.
internal val SampleLunch = SampleCoffee.copy(amount = 0.0, initialTitle = "Lunch", category = SampleEatingOut)

// Nothing set yet: the account is the first there is, and that's enough to add it.
internal val NewQuickAdd = SampleCoffee.copy(amount = 0.0, initialTitle = null, category = null)

internal val PaidByCard = SampleCoffee.copy(creditCard = SampleVisa)

internal val ToSavings = SampleCoffee.copy(
    type = TransactionType.TRANSFER,
    amount = 50.0,
    initialTitle = "Monthly savings",
    category = null,
    toAccount = SampleSavings,
)

// A transfer by card, with long names: every row a quick add can have.
internal val LongTransfer = ToSavings.copy(
    account = SampleBank.copy(name = NotBlankTrimmedString.unsafe("Joint household account")),
    creditCard = previewCreditCard("Family Mastercard Gold", SampleBank),
    toAccount = SampleSavings.copy(name = NotBlankTrimmedString.unsafe("Savings for the house")),
    category = previewCategory("Rent and running costs", Palette.Orange3, "house"),
)
