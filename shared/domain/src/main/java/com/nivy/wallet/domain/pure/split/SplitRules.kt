package com.nivy.wallet.domain.pure.split

import com.nivy.base.model.AccountType
import com.nivy.data.model.Account
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.spending.Flow
import com.nivy.wallet.domain.pure.spending.chosen
import com.nivy.wallet.domain.pure.spending.fixed
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate

/**
 * A transfer in the base currency: what left [from], [sent], and what reached [to], [received];
 * an amount without a rate is null. An account the wallet doesn't hold is null.
 */
internal data class Move(val from: Account?, val to: Account?, val sent: Double?, val received: Double?)

/**
 * The split of the month of [days], seen [today], amounts in the base currency. [paid] are the
 * month's paid flows of every account, and [moves] its paid transfers; [due] are the flows still
 * due that count in it, and [planned] the transfers due in it. Only what's paid, or due, out of the
 * accounts in the balance counts: a bill counts the same before and after it's paid. The [salary] is
 * a fixed amount, or, [fromIncome], the month's [incomes] into those accounts, paid or still planned,
 * a loan's money left out by the caller. What's set aside is [setAside], or the [setAsideShare] of
 * the salary.
 */
internal fun monthSplit(
    salary: Double,
    setAside: Double,
    days: List<LocalDate>,
    today: LocalDate,
    paid: List<Flow>,
    due: List<Flow>,
    moves: List<Move>,
    planned: List<Move>,
    setAsideShare: Double? = null,
    fromIncome: Boolean = false,
    incomes: List<Flow> = emptyList(),
    leftOut: LeftOut = LeftOut(),
): MonthSplit {
    val elapsed = elapsed(days, today)
    val income = incomes.filter { it.income && it.inBalance() }.sumOf { it.amount }
    val monthSalary = if (fromIncome) income else salary
    val flows = paid.filter { it.inBalance() }
    // What's paid on a day still to come, as a card's purchase dated the day it's charged, is
    // already spent: it counts in the month it's charged in.
    val chosen = flows.chosen()
    fun spentOn(day: LocalDate) = chosen.filter { it.day == day }.sumOf { it.amount }
    return MonthSplit(
        salary = monthSalary,
        bills = Bills(
            paid = flows.fixed().sumOf { it.amount },
            due = due.filter { it.purchase && it.inBalance() }
                .sortedBy { it.day }
                .map { DueBill(it.day, it.title ?: it.category?.name?.value, it.account?.name?.value, it.amount) }
                .toImmutableList(),
        ),
        investments = investments(moves, planned),
        setAside = setAsideShare?.let { it * monthSalary } ?: setAside,
        firstDay = days.first(),
        days = days.size,
        current = today in days,
        spentByDay = elapsed.map(::spentOn).toImmutableList(),
        chargedLaterByDay = days.drop(elapsed.size).map(::spentOn).toImmutableList(),
        whereItWent = chosen.groupBy { it.category?.name?.value }
            .map { (name, inCategory) ->
                CategorySpend(name, inCategory.sumOf { it.amount }, inCategory.first().category?.color)
            }
            .sortedByDescending { it.amount }
            .toImmutableList(),
        income = income,
        fromIncome = fromIncome,
        leftOut = leftOut,
    )
}

/**
 * What the transactions left out of the statistics would have counted in a [monthSplit], by its
 * rules, out of and into the accounts in the balance: the [paid] purchases by choice as spending; the
 * paid ones of planned payments and every purchase still [due] as bills; the [incomes] as income; and
 * the transfers into investments, made, [moves], or still [planned], as invested, and those made back
 * out of them as withdrawn, each by what it would have moved.
 */
internal fun splitLeftOut(
    paid: List<Flow>,
    due: List<Flow>,
    incomes: List<Flow>,
    moves: List<Move>,
    planned: List<Move>,
): LeftOut {
    val flows = paid.filter { it.inBalance() }
    return LeftOut(
        spending = flows.chosen().sumOf { it.amount },
        bills = flows.fixed().sumOf { it.amount } + due.filter { it.purchase && it.inBalance() }.sumOf { it.amount },
        income = incomes.filter { it.income && it.inBalance() }.sumOf { it.amount },
        invested = (moves + planned).filter { it.isIn() }.sumOf { it.sent ?: 0.0 },
        withdrawn = moves.filter { it.isBackOut() }.sumOf { it.received ?: 0.0 },
    )
}

private fun Flow.inBalance(): Boolean = account?.includeInBalance == true

// The days so far, as the month page counts them: to today in the current month, every day of a
// month that's over, none of one that hasn't started.
private fun elapsed(days: List<LocalDate>, today: LocalDate): List<LocalDate> = when {
    today in days -> days.takeWhile { !it.isAfter(today) }
    today.isAfter(days.last()) -> days
    else -> emptyList()
}

/**
 * Into an investment account from one in the balance, what was sent counts; back out of one into
 * an account in the balance, what was received. Between two investment accounts, or with one
 * outside the balance, nothing moves.
 */
private fun investments(moves: List<Move>, planned: List<Move>): Investments {
    val into = moves.filter { it.isIn() && it.sent != null }
    val plannedIn = planned.filter { it.isIn() && it.sent != null }
    val backOut = moves.filter { it.isBackOut() }.sumOf { it.received ?: 0.0 }
    return Investments(
        moved = (into.sumOf { it.sent ?: 0.0 } - backOut).coerceAtLeast(0.0),
        planned = plannedIn.sumOf { it.sent ?: 0.0 },
        accounts = (into + plannedIn).mapNotNull { it.to?.name?.value }.distinct().toImmutableList(),
    )
}

private fun Move.isIn(): Boolean = to.isInvestment() && !from.isInvestment() && from?.includeInBalance == true

private fun Move.isBackOut(): Boolean = from.isInvestment() && !to.isInvestment() && to?.includeInBalance == true

private fun Account?.isInvestment(): Boolean = this?.type == AccountType.INVESTMENT
