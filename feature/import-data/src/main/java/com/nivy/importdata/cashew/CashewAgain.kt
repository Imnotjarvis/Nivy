package com.nivy.importdata.cashew

import com.nivy.data.model.Budget
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanId
import com.nivy.data.model.LoanRecord
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.TagAssociation
import com.nivy.data.model.Transaction
import com.nivy.data.model.copy
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getFromValue
import com.nivy.data.model.getToAccount
import com.nivy.data.model.getTransactionType
import com.nivy.data.model.primitive.AssociationId
import com.nivy.domain.usecase.planned.isPlannedAfter
import com.nivy.importdata.cashew.LeftOut.Reason
import java.time.Instant
import java.util.UUID

/**
 * The id Nivy gives what Cashew keeps in a [table] under a [key]: the same at every import, so that one
 * knows what another brought.
 */
internal fun cashewId(table: String, vararg key: Any?): UUID =
    UUID.nameUUIDFromBytes("cashew/$table/${key.joinToString("/")}".toByteArray())

/** A payment planned in Cashew: the id its plan is given, and when it was due. */
internal data class Occurrence(val plan: UUID, val due: Instant, val oneTime: Boolean) {
    /** Whether the plan's payment for [date] is this one: a one-time plan has no other. */
    fun isFor(date: Instant): Boolean = oneTime || !date.isPlannedAfter(due) && !due.isPlannedAfter(date)
}

/**
 * Takes out of a [plan] what the wallet has already, from an import before: it's listed, and stays as it is
 * in Nivy, whatever changed in it since, there or in Cashew. It's known by its id ([cashewId]) or, with
 * another, as those of older imports have, by what it holds ([content]); a planned payment and a loan are
 * known by their transactions too.
 */
internal class CashewAgain(private val planner: CashewPlanner, private val plan: CashewPlan) {
    private val wallet = planner.wallet
    private val paid = wallet.transactions.filter { it.settled }
    private val same = plan.transactions.sameIn(paid, Transaction::id) { it.content() }

    private val paidByPlan = paid.groupBy { it.metadata.recurringRuleId }
    private val dueByPlan = wallet.transactions.filterNot { it.settled }.groupBy { it.metadata.recurringRuleId }
    private val plans = wallet.plannedPayments.associateBy { it.id.value }
    private val loans = wallet.loans.mapTo(HashSet()) { it.id.value }
    private val loanRecords = wallet.loanRecords.mapTo(HashSet()) { it.id.value }

    // The ids of the wallet's plans and loans, by those the import gives them.
    private val planIds = mutableMapOf<UUID, UUID>()
    private val loanIds = mutableMapOf<UUID, UUID>()

    init {
        plan.transactions.forEach { transaction ->
            val there = same[transaction.id]?.metadata ?: return@forEach
            there.recurringRuleId?.let { id -> planner.occurrence(transaction)?.let { planIds[it.plan] = id } }
            there.loanId?.takeIf { it in loans }?.let { id -> transaction.metadata.loanId?.let { loanIds[it] = id } }
        }
        planIds.addSame(planned(), wallet.plannedPayments.map { Known(it.id.value, it.content()) })
        loanIds.addSame(
            plan.loans.map { Known(it.id.value, it.content()) },
            wallet.loans.map { Known(it.id.value, it.content()) },
        )
    }

    // What's planned in Cashew: what's still to pay, and the one-time payments paid, due in Nivy maybe.
    private fun planned(): List<Known> =
        plan.plannedPayments.map { Known(it.id.value, it.content()) } + plan.transactions.mapNotNull { paid ->
            planner.occurrence(paid)?.takeIf { it.oneTime }?.let { Known(it.plan, paid.contentOfPlan(it.due)) }
        }

    fun onlyNew(): CashewPlan {
        val (there, new) = plan.transactions.partition(::isThere)
        val (plansThere, newPlans) = plan.plannedPayments.partition(::isThere)
        val (loansThere, newLoans) = plan.loans.partition { loanOf(it.id.value) in loans }
        val sameBudgets = plan.budgets.sameIn(wallet.budgets, Budget::id) { listOf(it.name, it.amount) }
        val (budgetsThere, newBudgets) = plan.budgets.partition { it.id in sameBudgets }
        there.forEach { planner.leave(Reason.InNivyAlready, planner.rowOf(it.id)) }
        plansThere.forEach { planner.leave(Reason.InNivyAlready, planner.rowOf(it.id)) }
        loansThere.forEach {
            planner.leave(Reason.InNivyAlready, LeftOut.Item(it.name.value, it.dateTime?.toLocalDate()))
        }
        budgetsThere.forEach { planner.leave(Reason.InNivyAlready, LeftOut.Item(it.name.value)) }

        val due = new.mapNotNull { transaction -> dueInNivy(transaction)?.let { transaction.id to it } }
            .distinctBy { (_, due) -> due.id }.toMap()
        val records = plan.loanRecords.newOf(new)
        val links = plan.tagLinks.newOf(new.associate { it.id.value to (due[it.id] ?: it).id.value })
        val linked = links.mapTo(HashSet()) { it.id }
        // Only what comes over now comes over in part.
        planner.keepOnly(Reason.CategoryLimits, newBudgets.map { it.name.value })
        planner.keepOnly(
            Reason.LoanPaymentWithoutRate,
            plan.loans.filter { loan -> records.any { it.loan == loan.id } }.map { it.name.value },
        )
        return plan.copy(
            tags = plan.tags.filter { it.id in linked },
            transactions = new.map { landed(it, due[it.id]) },
            tagLinks = links,
            plannedPayments = newPlans.map { it.copy(id = PlannedPaymentRuleId(planOf(it.id.value))) },
            paidPlans = due.values.sortedBy { it.time }
                .mapNotNull { payment -> plans[payment.metadata.recurringRuleId]?.let { it to payment.time } }.toMap(),
            loans = newLoans,
            loanRecords = records.map { it.copy(loan = LoanId(loanOf(it.loan.value))) },
            budgets = newBudgets,
        )
    }

    private fun planOf(id: UUID): UUID = planIds[id] ?: id
    private fun loanOf(id: UUID): UUID = loanIds[id] ?: id

    /** Whether the wallet has the [transaction], or, of a planned payment, had it paid in Nivy. */
    private fun isThere(transaction: Transaction): Boolean {
        val occurrence = planner.occurrence(transaction)
        val paidInNivy = occurrence != null &&
            paidByPlan[planOf(occurrence.plan)].orEmpty().any { occurrence.isFor(it.dueDate()) }
        return transaction.id in same || paidInNivy || isTakenOff(transaction)
    }

    // A loan or its record that's in Nivy without the transaction it came with had it taken off there.
    private fun isTakenOff(transaction: Transaction): Boolean {
        val loan = transaction.metadata.loanId?.let(::loanOf)?.takeIf { it in loans }
        val record = transaction.metadata.loanRecordId
        return when {
            loan == null -> false
            record != null -> record in loanRecords
            else -> !hasItsTransaction(loan)
        }
    }

    private fun hasItsTransaction(loan: UUID): Boolean =
        paid.any { it.metadata.loanId == loan && it.metadata.loanRecordId == null }

    /** Whether the wallet has the [rule], or had what's left of it to pay paid. */
    private fun isThere(rule: PlannedPaymentRule): Boolean {
        val id = planOf(rule.id.value)
        return id in plans || paidByPlan[id].orEmpty().any {
            rule.interval == null || !rule.startDate.isPlannedAfter(it.dueDate())
        }
    }

    /** The payment still due in Nivy that the [transaction], paid in Cashew, is. */
    private fun dueInNivy(transaction: Transaction): Transaction? = planner.occurrence(transaction)?.let { occurrence ->
        dueByPlan[planOf(occurrence.plan)].orEmpty().find { occurrence.isFor(it.time) }
    }

    /**
     * The new [transaction] in the wallet: in the place of the one [due], left out of the statistics if it
     * was, and on the wallet's plan and loan.
     */
    private fun landed(transaction: Transaction, due: Transaction?): Transaction {
        val metadata = transaction.metadata
        val loan = metadata.loanId?.let(::loanOf)
        // A loan that's there has the transaction it was made with: one from before it stands alone.
        val alone = metadata.loanRecordId == null && loan in loans
        return transaction.copy(
            id = due?.id ?: transaction.id,
            metadata = metadata.copy(
                recurringRuleId = metadata.recurringRuleId?.let(::planOf),
                loanId = loan.takeUnless { alone },
                leftOut = due?.metadata?.leftOut == true,
            ),
        )
    }

    // The records of the [new] transactions, and all those of a loan that's new.
    private fun List<LoanRecord>.newOf(new: List<Transaction>): List<LoanRecord> {
        val records = new.mapNotNullTo(HashSet()) { it.metadata.loanRecordId }
        return filter { it.id.value in records || loanOf(it.loan.value) !in loans }
    }

    // The tags of the new transactions, whose [ids] in the wallet are by those the import gives them.
    private fun List<TagAssociation>.newOf(ids: Map<UUID, UUID>): List<TagAssociation> =
        mapNotNull { link -> ids[link.associatedId.value]?.let { link.copy(associatedId = AssociationId(it)) } }
}

/** A planned payment or a loan, on either side: its id, and what it holds. */
private data class Known(val id: UUID, val content: List<Any?>)

/** Adds the one of [there] that each of [mine] is, where neither is known by these ids yet. */
private fun MutableMap<UUID, UUID>.addSame(mine: List<Known>, there: List<Known>) {
    val known = values.toSet()
    mine.filter { it.id !in this }.sameIn(there.filter { it.id !in known }, Known::id, Known::content)
        .forEach { (id, same) -> put(id, same.id) }
}

/** The one of [there] that each of these is, by its id: the one with that id, or else one of the same [content]. */
private fun <T, I> List<T>.sameIn(there: List<T>, id: (T) -> I, content: (T) -> List<Any?>): Map<I, T> {
    val ids = mapTo(HashSet(), id)
    val (byId, others) = there.partition { id(it) in ids }
    val known = byId.associateBy(id)
    // Each is one of these at most: two coffees of one time and price are two.
    val alike = others.groupBy(content).mapValues { ArrayDeque(it.value) }
    return mapNotNull { mine ->
        (known[id(mine)] ?: alike[content(mine)]?.removeFirstOrNull())?.let { id(mine) to it }
    }.toMap()
}

private fun Transaction.content() =
    listOf(getTransactionType(), time, getFromValue().amount, getFromAccount(), getToAccount(), title)

private fun PlannedPaymentRule.content() =
    listOf(type, amount, account, toAccount, title, interval, startDate.takeIf { interval == null })

// What the one-time plan [due] then holds that this transaction pays.
private fun Transaction.contentOfPlan(due: Instant) =
    listOf(getTransactionType(), getFromValue().amount, getFromAccount(), getToAccount(), title, null, due)

private fun Loan.content() = listOf(name, type, amount, dateTime)

private fun Transaction.dueDate(): Instant = metadata.paidForDateTime ?: time
