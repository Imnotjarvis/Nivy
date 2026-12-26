package com.nivy.domain.usecase.insights

import com.nivy.wallet.domain.pure.spending.ChangeMonths
import com.nivy.wallet.domain.pure.spending.RunwayMonths
import java.util.Locale

/**
 * The payload's figures and series by id, each with what it is in words for the model: what
 * [InsightsPayload.toJson] sends, and what the phone writes a placeholder from.
 */
internal class PayloadFigures(private val payload: InsightsPayload) {
    private val unit = payload.grouping.key
    private val counted = payload.counted
    private val overCounted = "over the $counted finished ${if (counted == 1) unit else "${unit}s"}"

    /**
     * The series: income, spending, saved and its share of income, each bucket's habits where there
     * are the period's, each category's spending, and what each budget spent. Spending is every
     * expense: the fixed and chosen spending, and a loan's money, which neither counts.
     */
    fun series(): Map<String, Series> = buildMap {
        put(Income, Series("Income by $unit", payload.income))
        val spending = "Spending by $unit: every expense, fixed + chosen + a loan's money going out"
        put(Spending, Series(spending, payload.spending))
        put(Saved, Series("Saved by $unit: income less spending", payload.saved))
        val shares = payload.income.indices.map { share(payload.saved[it], payload.income[it]) }
        put(SavedShare, Series("Share of income saved, by $unit", shares, SeriesKind.Share))
        if (payload.habits != null) bucketHabits()
        payload.categories.forEach { put(it.id, Series("${it.name}, spending by $unit", it.values)) }
        payload.budgets?.items?.forEach { budget ->
            val spent = "${budget.name} budget, spent by $unit as the Budgets screen counts it, ${budget.of}"
            put(budget.id, Series(spent, budget.byBucket))
        }
    }

    /** The period's figures: averages a bucket, totals, the categories' changes, habits and budgets. */
    fun ofPeriod(): Map<String, Figure> = buildMap {
        averages()
        totals()
        changes()
        habits()
        budgets()
    }

    /**
     * Today's figures, the same whatever the period: this month so far, the categories' changes over
     * the months before it, its salary split, what's planned to its end and the balance then, loans
     * and the balance.
     */
    fun ofToday(): Map<String, Figure> = buildMap {
        soFar()
        shifts()
        split()
        planned()
        ahead()
        loans()
        balance()
    }

    /**
     * Which accounts the figures count, in words, with how many there are, never their names: the
     * series and what's worked out from them, habits, so far, the salary split and the balance
     * count those in the balance; budgets, their series too, count every account unless set to
     * some, as Budgets does; planned payments and loans count every account; and the balance ahead
     * counts those in the balance with what's planned of every account, as Balance does.
     */
    fun accounts(): String {
        val (inBalance, all) = payload.accounts
        return when {
            all == 0 -> "There are no accounts yet."
            all == 1 && inBalance == 1 -> "The 1 account is in the balance: every figure counts it."
            inBalance == all ->
                "All $all accounts are in the balance: every figure counts them all, but a budget set to some " +
                    "counts only those."
            else ->
                "$inBalance of the $all accounts ${if (inBalance == 1) "is" else "are"} in the balance. " +
                    "The series and their averages and totals, habits, soFar, split and balance count only the " +
                    "accounts in the balance; budgets, their series too, count every account unless set to " +
                    "some; planned and loans count every account; ahead counts the accounts in the balance " +
                    "and what's planned of every account."
        }
    }

    // Each bucket's habits, as the period's count them: they go with those.
    private fun MutableMap<String, Series>.bucketHabits() {
        val habits = payload.bucketHabits
        val purchases = habits.purchases.map { it.toDouble() }
        val counted = "Purchases made by choice by $unit: how many went into chosen"
        put(Purchases, Series(counted, purchases, SeriesKind.Count))
        val typical = "Typical purchase made by choice by $unit: the median, null in a $unit without one"
        put(Typical, Series(typical, habits.typical))
        put(Fixed, Series("Fixed spending by $unit: bills and subscriptions planned payments paid", habits.fixed))
        put(Chosen, Series("Spending by choice by $unit: purchases neither fixed nor a loan's money", habits.chosen))
    }

    private fun MutableMap<String, Figure>.averages() {
        count("buckets.finished", "Finished ${unit}s, all of them in the period: the averages are over them", counted)
        val income = payload.averageOf(payload.income) ?: return
        val spending = payload.averageOf(payload.spending) ?: return
        amount("$Income.avg", "Income, average a $unit $overCounted", income)
        amount("$Spending.avg", "Spending, average a $unit $overCounted", spending)
        amount("$Saved.avg", "Saved, income less spending, average a $unit $overCounted", income - spending)
        share("$SavedShare.avg", "Share of income saved $overCounted", share(income - spending, income))
        payload.categories.forEach { category ->
            payload.averageOf(category.values)?.let {
                amount("${category.id}.avg", "${category.name}, spending, average a $unit $overCounted", it)
            }
        }
    }

    private fun MutableMap<String, Figure>.totals() {
        val income = payload.totalOf(payload.income)
        val spending = payload.totalOf(payload.spending)
        amount("$Income.total", "Income over the period", income)
        amount("$Spending.total", "Spending over the period", spending)
        amount("$Saved.total", "Saved over the period: income less spending", income - spending)
        share("$SavedShare.total", "Share of income saved over the period", share(income - spending, income))
        payload.categories.forEach { category ->
            val total = payload.totalOf(category.values)
            amount("${category.id}.total", "${category.name}, spending over the period", total)
        }
    }

    // Each category's spending in the last two finished buckets all in the period, those that changed,
    // the most first, each change a share of the change in spending.
    private fun MutableMap<String, Figure>.changes() {
        val changes = payload.changes ?: return
        val (from, to) = changes.from.key to changes.to.key
        val first = "The $unit the category changes are from: $from, the one before change.to"
        text("change.from", first, changes.from.name)
        val last = "The $unit the category changes are to: $to, the last finished $unit all in the period"
        text("change.to", last, changes.to.name)
        changes.items.forEachIndexed { i, change ->
            val id = "change.${i + 1}"
            val category = change.id
            val ranked = "$category, ranked ${i + 1} by how much its spending changed from $from to $to"
            text("$id.name", ranked, change.name)
            amount("$id.was", "$category's spending in $from, set against $to's", change.was)
            amount("$id.now", "$category's spending in $to, set against $from's", change.now)
            val ofChange = "$category's change from $from to $to as a share of the change in spending: below 0 " +
                "or over 100% where other categories moved the other way; not a share of spending"
            share("$id.share", ofChange, change.share)
        }
    }

    private fun MutableMap<String, Figure>.habits() {
        val habits = payload.habits ?: return
        val byChoice = "made by choice: not a bill or subscription a planned payment paid, nor a loan's money"
        count("habits.purchases", "Purchases $byChoice, over the period", habits.purchases)
        habits.purchasesAverage?.let {
            count("habits.purchases.avg", "Purchases made by choice, a $unit on average $overCounted", it)
        }
        habits.typical?.let { amount("habits.typicalPurchase", "Typical purchase made by choice: the median", it) }
        val weekends = habits.weekendShare
        share("habits.weekendShare", "Share of the spending by choice made on Saturdays and Sundays", weekends)
        text("habits.busiestWeekday", "Weekday with the most spending by choice", habits.busiest)
        count("habits.trackedDays", "Days of the period gone by today", habits.trackedDays)
        count("habits.noSpendDays", "Days without a purchase made by choice, of those days", habits.noSpendDays)
        val fixed = "Fixed spending over the period: bills and subscriptions planned payments paid"
        amount("habits.fixed", fixed, habits.fixed)
        amount("habits.chosen", "Spending by choice over the period", habits.chosen)
        habits.biggest?.let { biggest ->
            amount("habits.biggest", "Biggest purchase made by choice", biggest.amount)
            text("habits.biggest.category", "Category of the biggest purchase made by choice", biggest.category)
            text("habits.biggest.day", "Day of the biggest purchase made by choice", biggest.day)
        }
    }

    private fun MutableMap<String, Figure>.budgets() {
        val budgets = payload.budgets ?: return
        val months = budgets.months
        if (months > 0) {
            count("budgets.months", "Finished months, all of them in the period, budgets are checked over", months)
        }
        budgets.items.forEach { budget ->
            val name = "${budget.name} budget"
            val of = budget.of
            // Only today's amount is kept: a month gone by is set against it, as a budget's page does.
            val amount = "$name's amount a month, as it's set today. The app keeps only today's amount, so " +
                "earlier months are set against today's amount, as the Budget page does"
            amount("${budget.id}.amount", amount, budget.amount)
            val limit = "$name for the period: its amount a month, a month partly in it its share"
            amount("${budget.id}.limit", limit, budget.limit)
            amount("${budget.id}.spent", "$name, spent over the period, $of", budget.spent)
            if (budget.left >= 0) {
                amount("${budget.id}.left", "$name, left over the period, $of", budget.left)
            } else {
                amount("${budget.id}.over", "$name, spent beyond it over the period, $of", -budget.left)
            }
            if (months > 0) {
                val over = "Finished months $name went over, of the $months, $of"
                count("${budget.id}.overMonths", over, budget.overMonths)
            }
        }
    }

    // This month so far, as Balance's pace counts it, and the month before by the same day.
    private fun MutableMap<String, Figure>.soFar() {
        val soFar = payload.soFar
        val days = "from its first day, ${soFar.first}, to today, ${soFar.last}, both counted"
        val spent = "Purchases this month so far, $days: every purchase out of the accounts in the balance, " +
            "bills and subscriptions included, not a loan's money, as the Balance screen's pace counts them"
        amount("soFar.spent", spent, soFar.spent)
        count("soFar.days", "Days of this month so far, $days", soFar.days)
        val lastMonth = soFar.lastMonth ?: return
        val sameDays = "Purchases last month by the same day, from its first day, ${lastMonth.first}, " +
            "to ${lastMonth.day}, both counted, counted as soFar.spent is"
        amount("soFar.lastMonth", sameDays, lastMonth.spent)
        val day = "The day last month as many days into it as today is into this month, where soFar.lastMonth ends"
        text("soFar.lastMonthDay", day, lastMonth.dayName)
    }

    // The categories whose spending changed the most, as Trends counts its biggest changes.
    private fun MutableMap<String, Figure>.shifts() {
        val shifts = payload.shifts ?: return
        val before = "${shifts.before.first} to ${shifts.before.last}"
        val after = "${shifts.after.first} to ${shifts.after.last}"
        shifts.items.forEachIndexed { i, shift ->
            val id = "shift.${i + 1}"
            val name = "Category ranked ${i + 1} by how much its spending a month changed, the $ChangeMonths full " +
                "months from $after against the $ChangeMonths before, from $before, as the Trends screen counts it"
            text("$id.name", name, shift.name)
            amount("$id.before", "${shift.name}, spending a month on average from $before", shift.before)
            amount("$id.after", "${shift.name}, spending a month on average from $after", shift.after)
            val ofBefore = "${shift.name}, the change from $id.before to $id.after, a share of $id.before"
            share("$id.change", ofBefore, shift.change)
        }
    }

    // This month's salary split, and what's spent and left of its spending money, as the Budgets
    // screen counts them.
    private fun MutableMap<String, Figure>.split() {
        val split = payload.split ?: return
        val month = "this month, ${split.month}"
        amount("split.salary", "Salary $month, as the salary split has it", split.salary)
        amount("split.bills", "Bills $month: bills and subscriptions planned payments pay", split.bills)
        amount("split.setAside", "Set aside $month", split.setAside)
        share("split.setAsideShare", "Set aside, share of the salary", split.setAsideShare)
        amount("split.investments", "Moved to investments $month", split.investments)
        val spendingMoney = "Spending money $month: the salary less bills, set aside and investments"
        amount("split.spendingMoney", spendingMoney, split.spendingMoney)
        val spent = "Spent by choice $month, of the spending money, as the Budgets screen counts it: purchases " +
            "out of the accounts in the balance that aren't bills, subscriptions or a loan's money, so far and " +
            "charged later in the month: split.chargedLater is already in it. Not soFar.spent, which counts " +
            "bills and subscriptions too, and nothing charged later"
        amount("split.spent", spent, split.spent)
        if (split.chargedLater > 0) {
            val later = "Of split.spent, what's already spent but charged later $month, as a card charges it"
            amount("split.chargedLater", later, split.chargedLater)
        }
        split.over?.let { over ->
            val before = "What earlier months went over their spending money by, in all, which the Budgets screen " +
                "carries over to this month: split.left is already less by it"
            amount("split.over", before, over.amount)
            text("split.over.months", "The months split.over is of", over.name)
        }
        val less = if (split.over == null) {
            "split.spent, below zero when more was spent"
        } else {
            "split.spent and split.over, below zero when they come to more"
        }
        val left = "Spending money left $month: split.spendingMoney less $less"
        amount("split.left", left, split.left)
        count("split.daysLeft", "Days left $month, after today", split.daysLeft)
        split.leftADay?.let {
            val aDay = "split.left for each of the split.daysLeft days, as the Budgets screen's Left a day"
            amount("split.leftADay", aDay, it)
        }
    }

    private fun MutableMap<String, Figure>.planned() {
        val planned = payload.planned ?: return
        val time = "from tomorrow to ${planned.until}"
        val onCard = "one on a card by the day it's charged"
        if (planned.outCount > 0) {
            count("planned.out.count", "Planned payments out $time, $onCard", planned.outCount)
            amount("planned.out.total", "Planned payments out $time, in all, $onCard", planned.outTotal)
        }
        if (planned.inCount > 0) {
            count("planned.in.count", "Planned income $time", planned.inCount)
            amount("planned.in.total", "Planned income $time, in all", planned.inTotal)
        }
    }

    // The balance to the month's last day, as the Balance screen's month counts each day ahead.
    private fun MutableMap<String, Figure>.ahead() {
        val ahead = payload.ahead ?: return
        val counts = "counting only the planned payments of every account due by then, or charged by then when " +
            "on a card, those overdue this month too, and what's already spent but charged on a later day, as a " +
            "card's purchase is: before any other spending to come"
        text("ahead.until", "The month's last day, where the balance ahead ends", ahead.until)
        val end = "Balance of the accounts in the balance on ${ahead.until}, the month's last day, as the Balance " +
            "screen's month counts it: balance.now, $counts"
        amount("ahead.end", end, ahead.end)
        val lowest = ahead.lowest ?: return
        val low = "Lowest the balance goes after today, by ${ahead.until}, below balance.now: counted as ahead.end " +
            "is, $counts"
        amount("ahead.lowest", low, lowest.amount)
        text("ahead.lowestDay", "The day the balance first goes down to ahead.lowest", lowest.day)
    }

    private fun MutableMap<String, Figure>.loans() {
        val loans = payload.loans ?: return
        if (loans.oweCount > 0) {
            amount("loans.owe", "Left to pay back of the open loans borrowed", loans.owe)
            count("loans.owe.count", "Open loans borrowed", loans.oweCount)
        }
        if (loans.owedCount > 0) {
            amount("loans.owed", "Left to be paid back of the open loans lent", loans.owed)
            count("loans.owed.count", "Open loans lent", loans.owedCount)
        }
    }

    // The balance today, and how long it lasts, as Balance's runway counts it.
    private fun MutableMap<String, Figure>.balance() {
        val balance = payload.balance
        amount("balance.now", "Balance of the accounts in the balance, today", balance.now)
        val runway = balance.runway ?: return
        val months = "the $RunwayMonths full months before this one"
        val monthly = "Spending a month, as the Balance screen counts it for how long the balance lasts: every " +
            "expense out of the accounts in the balance in $months, on average over those with any"
        amount("balance.monthlySpending", monthly, runway.monthly)
        val averaged = "Months with spending of $months, which balance.monthlySpending is the average of"
        count("balance.monthsAveraged", averaged, runway.over)
        val covered = "Months balance.now lasts at balance.monthlySpending, as the Balance screen counts it"
        put("balance.monthsCovered", Figure(covered, FigureValue.Tenths(runway.months)))
    }

    private companion object {
        const val Income = "income"
        const val Spending = "spending"
        const val Saved = "saved"
        const val SavedShare = "savedShare"
        const val Purchases = "purchases"
        const val Typical = "typical"
        const val Fixed = "fixed"
        const val Chosen = "chosen"
    }
}

/** A number to its tenth as it's sent, "4.7": with a dot, whatever the app writes its numbers with. */
internal fun tenthsText(value: Double): String = String.format(Locale.ENGLISH, "%.1f", value)

// Which accounts a budget counts, as Budgets counts them: the expenses of every account, in the
// balance or not, or of those the budget is set to.
private val BudgetFigures.of: String
    get() = if (everyAccount) "of every account" else "of the accounts it's set to"

private fun MutableMap<String, Figure>.amount(id: String, what: String, value: Double) {
    put(id, Figure(what, FigureValue.Amount(cents(value))))
}

private fun MutableMap<String, Figure>.count(id: String, what: String, value: Number) {
    put(id, Figure(what, FigureValue.Count(value.toDouble())))
}

private fun MutableMap<String, Figure>.share(id: String, what: String, value: Double?) {
    if (value != null) put(id, Figure(what, FigureValue.Share(value)))
}

private fun MutableMap<String, Figure>.text(id: String, what: String, value: String?) {
    if (value != null) put(id, Figure(what, FigureValue.Text(value)))
}
