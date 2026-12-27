package com.nivy.simulator.item

import com.nivy.simulator.shownShare
import com.nivy.wallet.ui.theme.modal.hiddenInForm
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.formatAlways
import com.nivy.wallet.utils.formatAmount

/**
 * How the sheet writes [draft]'s amounts, in [currency], while the app hides them: one that's still the
 * [saved] item's stays hidden, one typed shows ([hiddenInForm]), and one worked out shows once none it's
 * worked out from is hidden, as it would tell the hidden one. A new item has none saved, so all of its
 * show.
 */
internal class SheetAmounts(
    private val draft: ItemDraft,
    private val saved: ItemDraft?,
    private val currency: String,
) {
    /** The amounts what leaves each month is worked out from: the payment typed, or what makes it, and its cost. */
    val monthlyFrom: Set<Field>
        get() = if (draft.payment == null) PaidBackFrom + Field.PaymentCost else setOf(Field.Payment, Field.PaymentCost)

    /**
     * The draft with its payment typed instead of the rate, starting from the one the rate makes. Nobody
     * typed that one, so it's hidden, unless all it's worked out from shows, as it did then.
     */
    fun typingPayment(): ItemDraft = draft.typingPayment().let { typed ->
        if (PaidBackFrom.any(::hides)) typed else typed.copy(workedPayment = null)
    }

    /** What [field] holds, without its code. */
    fun number(field: Field): String = written(draft.valueOf(field), hidden = hides(field))

    /** What [field] holds, with its code. */
    fun of(field: Field): String = "${number(field)} $currency"

    /** [amount], worked out from the amounts [from], without its code. */
    fun workedNumber(amount: Double, from: Set<Field>): String = written(amount, hidden = from.any(::hides))

    /** [workedNumber] with its code. */
    fun worked(amount: Double, from: Set<Field>): String = "${workedNumber(amount, from)} $currency"

    /**
     * The [share] of the income going out in a month with the item, or without it, as it's shown beside the item's
     * amount: hidden while that one shows, as typed, and the app hides its own, as the two would tell the income.
     */
    fun share(share: Double): String =
        if (AmountPrivacy.hidden && !hides(Field.Amount)) HiddenAmount else shownShare(share)

    // The payment typed starts from the one worked out, which nobody typed: that's the one hidden.
    private fun hides(field: Field): Boolean = saved != null && hiddenInForm(
        amount = draft.valueOf(field),
        saved = if (field == Field.Payment) draft.workedPayment else saved.valueOf(field),
        currency = currency,
    )

    private fun written(amount: Double, hidden: Boolean): String =
        if (hidden) formatAmount(amount, currency) else amount.formatAlways(currency)
}

/** The amounts what's borrowed is worked out from. */
internal val BorrowedFrom = setOf(Field.Price, Field.DownPayment)

/** The amounts a financing's costs are worked out from. */
internal val CostsFrom = setOf(Field.StartCosts, Field.PaymentCost)

// What's paid back each month, before its cost, comes from these.
private val PaidBackFrom = BorrowedFrom + Field.FinalPayment

/** The amounts a financing's interest is worked out from. */
internal val InterestFrom = PaidBackFrom + Field.Payment

/** The amounts what's paid in all is worked out from. */
internal val TotalFrom = InterestFrom + CostsFrom
