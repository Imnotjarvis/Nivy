package com.nivy.budgets.buckets

import androidx.compose.runtime.Immutable
import com.nivy.budgets.BudgetScreenEvent
import com.nivy.wallet.ui.component.tenthsOfWhole
import com.nivy.wallet.ui.theme.modal.hiddenInForm
import com.nivy.wallet.ui.theme.modal.workedOutAmount
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.HalfCent
import java.time.YearMonth
import kotlin.math.roundToInt

/**
 * The buckets as the sheet sets them, before they're saved: the fixed [salary], or, [fromIncome],
 * the month's [income] as its salary; and what's set aside of it, as an [amount], or as a [share]
 * of the salary, from 0 to 1, when it's set as one. From [carrySince], what a month doesn't spend
 * of its spending money carries over to the next; none, it's off.
 */
@Immutable
internal data class BucketsDraft(
    val salary: Double,
    val amount: Double,
    val share: Double?,
    val fromIncome: Boolean = false,
    val income: Double = 0.0,
    val carrySince: YearMonth? = null,
) {
    /** The month's salary: what comes in in it, or the fixed one. */
    val monthSalary: Double get() = if (fromIncome) income else salary

    /** What's set aside as an amount: set as a share, it follows the salary. */
    val setAside: Double get() = share?.let { it * monthSalary } ?: amount

    /** [amount]'s share of the salary; none until there's a salary. */
    fun shareOf(amount: Double): Double? = if (monthSalary > 0) amount / monthSalary else null

    /** The spending money the salary leaves, less the month's [bills] and [investments]. */
    fun free(bills: Double, investments: Double): Double = monthSalary - bills - investments - setAside

    /**
     * The buckets' shares of the salary as the sheet writes them, in tenths of a percent, in the
     * buckets' order: the month's [bills], its [investments], what's set aside and the spending money,
     * which come to a thousand between them, 100.0%; none until there's a salary.
     */
    fun shareTenths(bills: Double, investments: Double): List<Int>? = if (monthSalary > 0) {
        tenthsOfWhole(listOf(bills, investments, setAside, free(bills, investments)).map { it / monthSalary })
    } else {
        null
    }

    /** What's set aside as the amount pad takes it: the share in percent, or the amount. */
    val padValue: Double get() = share?.let { it * Hundred } ?: amount

    /** What's set aside, from the amount pad: a share in percent, kept at 100 at most, or an amount. */
    fun withPadValue(value: Double): BucketsDraft =
        if (share != null) copy(share = (value / Hundred).coerceIn(0.0, 1.0)) else copy(amount = value)

    /**
     * What's set aside in its other form, the same part of the salary: an amount becomes its share,
     * in whole percent as the pad takes it, and a share the amount it comes to.
     */
    fun switched(): BucketsDraft = if (share != null) {
        copy(amount = setAside, share = null)
    } else {
        val percent = ((shareOf(amount) ?: 0.0) * Hundred).roundToInt()
        copy(share = (percent / Hundred).coerceIn(0.0, 1.0))
    }

    /** What Save sends: the amount set aside, and its share when it's set as one. */
    fun save(): BudgetScreenEvent.OnSaveBuckets = BudgetScreenEvent.OnSaveBuckets(
        salary = salary,
        setAside = setAside,
        share = share,
        fromIncome = fromIncome,
        carrySince = carrySince,
    )
}

/**
 * The month's salary as the sheet writes it. While the app hides what comes in, a fixed one is hidden as
 * long as it's the one that's [untyped], as in any form ([hiddenInForm]), and the month's income always,
 * as nobody types it.
 */
internal fun BucketsDraft.salaryText(untyped: BucketsDraft, currency: String): String =
    workedOutAmount(monthSalary, currency, hidden = hidesSalary(untyped, currency))

/** What's set aside as the sheet writes it, an amount also when it's set as a share ([hidesSetAside]). */
internal fun BucketsDraft.setAsideText(untyped: BucketsDraft, currency: String): String =
    workedOutAmount(setAside, currency, hidden = hidesSetAside(untyped, currency))

/** Whether the sheet hides the month's salary: the month's income, or a fixed one that's the [untyped] one's. */
internal fun BucketsDraft.hidesSalary(untyped: BucketsDraft, currency: String): Boolean =
    if (fromIncome) {
        AmountPrivacy.hides(AmountKind.Income)
    } else {
        hiddenInForm(salary, untyped.salary, currency, AmountKind.Income)
    }

/**
 * Whether the sheet hides what's set aside: one set as an amount as long as it's the one that's [untyped];
 * one set as a share with the salary, which the two together would tell, or with the share.
 */
internal fun BucketsDraft.hidesSetAside(untyped: BucketsDraft, currency: String): Boolean =
    if (share != null) {
        hidesSalary(untyped, currency) || hidesShare(untyped)
    } else {
        hiddenInForm(amount, untyped.amount, currency, AmountKind.Flow)
    }

/**
 * Whether the sheet hides the share what's set aside is set as: the one that's [untyped], while only some
 * amounts are hidden, as with a salary that shows it would tell the amount.
 */
internal fun BucketsDraft.hidesShare(untyped: BucketsDraft): Boolean =
    share == untyped.share && AmountPrivacy.hidesHint(AmountKind.Flow)

/**
 * Whether the sheet hides the shares it works out of the salary, and the bar of them: all of them, as the
 * rest of the hundred would give one back. While only some amounts are hidden; and, with all of them
 * hidden, once the salary or what's set aside is typed and shows: 450.00 at 22.5% is a salary of 2,000.
 */
internal fun BucketsDraft.hidesShares(untyped: BucketsDraft, currency: String): Boolean {
    val showsOne = !hidesSalary(untyped, currency) || setAside >= HalfCent && !hidesSetAside(untyped, currency)
    return AmountPrivacy.hidesHint(AmountKind.Flow) || AmountPrivacy.hides(AmountKind.Flow) && showsOne
}

/**
 * What's [untyped] once what's set aside is [switched][BucketsDraft.switched] to its other form: that one
 * too where it was hidden, as it's worked out from it and would tell it.
 */
internal fun BucketsDraft.untypedOnceSwitched(untyped: BucketsDraft, currency: String): BucketsDraft {
    if (!hidesSetAside(untyped, currency)) return untyped
    val switched = switched()
    return if (switched.share != null) untyped.copy(share = switched.share) else untyped.copy(amount = switched.amount)
}

private const val Hundred = 100.0
