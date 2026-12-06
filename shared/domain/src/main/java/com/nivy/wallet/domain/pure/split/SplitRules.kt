package com.nivy.wallet.domain.pure.split

import com.nivy.base.model.AccountType
import com.nivy.data.model.Account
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
 * due in it, and [planned] the transfers. Only what's paid, or due, out of the accounts in the
 * balance counts: a bill counts the same before and after it's paid.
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
): MonthSplit {
    val elapsed = elapsed(days, today)
    val flows = paid.filter { it.inBalance() }
    // What's paid on a day still to come, as a card's purchase dated the day it's charged, is
    // already spent: it counts in the month it's charged in.
    val chosen = flows.chosen()
    fun spentOn(day: LocalDate) = chosen.filter { it.day == day }.sumOf { it.amount }
    return MonthSplit(
        salary = salary,
        bills = Bills(
            paid = flows.fixed().sumOf { it.amount },
            due = due.filter { it.purchase && it.inBalance() }
                .sortedBy { it.day }
                .map { DueBill(it.day, it.title ?: it.category?.name?.value, it.account?.name?.value, it.amount) }
                .toImmutableList(),
        ),
        investments = investments(moves, planned),
        setAside = setAside,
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
