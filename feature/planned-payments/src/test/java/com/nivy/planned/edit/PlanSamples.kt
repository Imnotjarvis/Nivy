package com.nivy.planned.edit

import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.navigation.EditPlannedScreen
import com.nivy.wallet.ui.edit.core.AccountChoice
import com.nivy.wallet.ui.edit.core.ItemFormState
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewCreditCard
import kotlinx.collections.immutable.persistentListOf
import java.time.LocalDateTime
import java.util.UUID

// What the planned payment editor's tests draw and check: the rent, every month from December 1, and what
// else a plan can be.

internal val December1: LocalDateTime = LocalDateTime.of(2026, 12, 1, 12, 0)
internal val November30: LocalDateTime = LocalDateTime.of(2027, 11, 30, 12, 0)

internal val SampleBank = previewAccount("Bank", Palette.Blue, icon = "bank", currency = "EUR")
internal val SampleSavings = previewAccount("Savings", Palette.Green, icon = "safe", currency = "EUR")
internal val SampleVisa = previewCreditCard("Visa", SampleBank)

internal val SampleHousing = previewCategory("Housing", Palette.Orange, "house")
internal val SampleFun = previewCategory("Fun", Palette.Purple1, "game")

/** The editor opened on a plan that's saved already. */
internal val SavedPlan = EditPlannedScreen(plannedPaymentRuleId = UUID(0, 1), type = TransactionType.EXPENSE)

/** The editor opened on a new plan with nothing given, as from the plans' list. */
internal val BlankPlan = EditPlannedScreen(plannedPaymentRuleId = null, type = TransactionType.EXPENSE)

/** The editor opened on a new plan of a transaction's: its amount, account, category and title. */
internal val PlanOfTransaction = BlankPlan.copy(
    amount = 950.0,
    accountId = SampleBank.id.value,
    categoryId = SampleHousing.id.value,
    title = "Rent",
)

internal val SampleRent = EditPlannedScreenState(
    form = ItemFormState(
        type = TransactionType.EXPENSE,
        amount = 950.0,
        initialTitle = "Rent",
        currency = "EUR",
        accountChoices = persistentListOf(
            AccountChoice(SampleBank, balance = 1_284.3, cards = persistentListOf(SampleVisa)),
            AccountChoice(SampleSavings, balance = 5_400.0),
        ),
        account = SampleBank,
        categories = persistentListOf(SampleFun, SampleHousing),
        category = SampleHousing,
        canSave = true,
        loaded = true,
    ),
    description = null,
    startDate = December1,
    intervalN = 1,
    intervalType = IntervalType.MONTH,
)

/** This plan with a [change] to what it shares with a quick add. */
internal fun EditPlannedScreenState.withForm(change: ItemFormState.() -> ItemFormState) = copy(form = form.change())

// Everything set but when it's paid.
internal val WithoutSchedule =
    SampleRent.copy(startDate = null, intervalN = null, intervalType = null).withForm { copy(canSave = false) }

// Nothing set yet: the account is the first there is.
internal val NewPlan = WithoutSchedule.withForm { copy(amount = 0.0, initialTitle = null, category = null) }

// Paid by card, with an end, and added by itself: every row an expense can have, with its note.
internal val PaidByCard = SampleRent.copy(
    description = "The flat on Rue Oberkampf",
    endDate = November30,
    automatic = true,
).withForm { copy(creditCard = SampleVisa) }

// The same with long names.
internal val PaidByLongCard = PaidByCard.copy(intervalN = 6).withForm {
    copy(
        account = SampleBank.copy(name = NotBlankTrimmedString.unsafe("Joint household account")),
        creditCard = previewCreditCard("Family Mastercard Gold", SampleBank),
        category = previewCategory("Rent and running costs", Palette.Orange, "house"),
    )
}

internal val Deposit = SampleRent.copy(
    startDate = LocalDateTime.of(2026, 11, 20, 12, 0),
    intervalN = null,
    intervalType = null,
    oneTime = true,
).withForm { copy(initialTitle = "Deposit", amount = 1_500.0) }

internal val ToSavings = SampleRent.withForm {
    copy(
        type = TransactionType.TRANSFER,
        initialTitle = "Savings",
        amount = 200.0,
        category = null,
        toAccount = SampleSavings,
    )
}
