package com.nivy.simulator.item

import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.theme.modal.formAmountAndCode
import com.nivy.wallet.ui.theme.modal.hiddenInForm
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.formatAlways
import com.nivy.wallet.utils.formatAmount
import com.nivy.wallet.utils.showsAsZero

/**
 * How the sheet writes [draft]'s amounts, in [currency], while the app hides them: one that's still the
 * [saved] item's stays hidden, and one typed shows ([hiddenInForm]). A new item has none saved, so all
 * of its show.
 */
internal class SheetAmounts(private val draft: ItemDraft, saved: ItemDraft?, private val currency: String) {
    // The payment too, as the saved item makes it: asked to type it, the sheet starts from that one.
    private val saved = saved?.typingPayment()

    /** What [field] holds, without its code. */
    fun number(field: Field): String = written(
        amount = draft.valueOf(field),
        hidden = hiddenInForm(draft.valueOf(field), saved?.valueOf(field), currency),
    )

    /** What [field] holds, with its code. */
    fun of(field: Field): String = formAmountAndCode(draft.valueOf(field), saved?.valueOf(field), currency)

    /**
     * [amount], worked out from the fields [from] alone, without its code: hidden while none of them was
     * typed, as it would tell what they hold.
     */
    fun workedNumber(amount: Double, from: Set<Field>): String =
        written(amount, hidden = AmountPrivacy.hidden && from.none(::typed))

    /** [workedNumber] with its code. */
    fun worked(amount: Double, from: Set<Field>): String = "${workedNumber(amount, from)} $currency"

    // Whether [field] no longer holds what the saved item has there, to the last decimal its pad shows.
    private fun typed(field: Field): Boolean {
        val before = saved ?: return true
        // Without a payment of its own the draft goes by its rate.
        if (field == Field.Payment && draft.payment == null) return false
        // The rate's pad has two decimals, also where the currency's is crypto and shows more.
        val written = NivyCurrency.fromCode(currency).takeUnless { field in PlainNumbers }
        return !(draft.valueOf(field) - before.valueOf(field)).showsAsZero(written)
    }

    private fun written(amount: Double, hidden: Boolean): String =
        if (hidden) formatAmount(amount, currency) else amount.formatAlways(currency)
}

/** The fields what's borrowed is worked out from. */
internal val BorrowedFrom = setOf(Field.Price, Field.DownPayment)

/** The fields a financing's payment, and its interest, are worked out from. */
internal val PaymentFrom = BorrowedFrom + setOf(Field.Payments, Field.Rate, Field.Payment, Field.FinalPayment)

/** The fields what leaves each month is worked out from: the payment, and what each one costs. */
internal val MonthlyFrom = PaymentFrom + Field.PaymentCost

/** The fields a financing's costs are worked out from. */
internal val CostsFrom = setOf(Field.StartCosts, Field.PaymentCost, Field.Payments)

/** The fields what's paid in all is worked out from. */
internal val TotalFrom = MonthlyFrom + CostsFrom
