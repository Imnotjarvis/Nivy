package com.nivy.reports.trends

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.nivy.base.kotlinxserilzation.KSerializerYearMonth
import com.nivy.design.system.colors.asMark
import com.nivy.design.system.colors.toComposeColor
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.forecast.Shift
import kotlinx.serialization.Serializable
import java.time.YearMonth

// What Trends' panels draw of an account or a category over the months, in plain data: its name and its
// color in place of all of it, which an answer of Insights keeps where a panel is lent to one.

/** An account's or a category's [name], and its [color] as saved. */
@Serializable
@Immutable
internal data class NameAndColor(val name: String, val color: Int) {
    /** Its color as a mark on a chart, in the color mode the app is in. */
    fun mark(): Color = color.toComposeColor().asMark()
}

/** What the accounts held at each month's end, [owned], and what they [owed], the largest of each side first. */
@Serializable
@Immutable
internal data class AccountSides(val owned: List<AccountMonths>, val owed: List<AccountMonths>)

/**
 * What an [account] held, or owed, at each month's end: null for the other accounts together. One that
 * owed is [ownedToo] when it's among those that held something, in its other months.
 */
@Serializable
@Immutable
internal data class AccountMonths(
    val account: NameAndColor?,
    val values: List<Double>,
    val ownedToo: Boolean = false,
) {
    /** Its band's color: the account's own, and grey for the others. */
    fun color(): Color = partColor(account?.mark(), other = account == null)
}

/**
 * A [category]'s spending, null for none, over full months from the month [from] on, and how it
 * shifted from the level [before] to the one [after]: to a new level in the month [at], counted from 0,
 * or steadily, [perMonth] each month.
 */
@Serializable
@Immutable
internal data class ShiftRow(
    val category: NameAndColor?,
    @Serializable(with = KSerializerYearMonth::class) val from: YearMonth,
    val values: List<Double>,
    val before: Double,
    val after: Double,
    val at: Int? = null,
    val perMonth: Double? = null,
) {
    init {
        require((at == null) != (perMonth == null)) { "A shift is a step or a drift" }
    }

    /** How it shifted, for the panel to draw. */
    fun shift(): Shift =
        if (perMonth != null) Shift.Drift(perMonth, before, after) else Shift.Step(checkNotNull(at), before, after)
}

/** The [accounts]' balances and what's [owed], as the panel draws them. */
internal fun accountSides(accounts: List<AccountSeries>, owed: List<AccountSeries>): AccountSides {
    fun AccountSeries.months(ownedToo: Boolean) = AccountMonths(
        account = account?.let { NameAndColor(it.name.value, it.color.value) },
        values = values,
        ownedToo = ownedToo,
    )
    return AccountSides(
        owned = accounts.map { it.months(ownedToo = false) },
        owed = owed.map { side -> side.months(ownedToo = accounts.any { it.account == side.account }) },
    )
}

/** This shift's row, as the panel draws it. */
internal fun HabitShift.row(): ShiftRow = ShiftRow(
    category = category?.let { NameAndColor(it.name.value, it.color.value) },
    from = periods.first().yearMonth(),
    values = values,
    before = shift.before,
    after = shift.after,
    at = (shift as? Shift.Step)?.at,
    perMonth = (shift as? Shift.Drift)?.perMonth,
)

/** The month this period is: the trends' periods all are months. */
internal fun TimePeriod.yearMonth(): YearMonth = YearMonth.of(requireNotNull(year), requireNotNull(month).monthValue)

/** This month as the trends have their periods. */
internal fun YearMonth.period(): TimePeriod = TimePeriod(month = Month.fromMonthValue(monthValue), year = year)
