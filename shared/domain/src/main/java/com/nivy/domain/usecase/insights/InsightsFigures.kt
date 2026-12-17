package com.nivy.domain.usecase.insights

import java.util.Locale

/**
 * The payload's figures and series by id, each with what it is in words for the model: what
 * [InsightsPayload.toJson] sends, and what the phone writes a placeholder from.
 */
internal class PayloadFigures(private val payload: InsightsPayload) {
    private val unit = payload.grouping.key
    private val counted = payload.counted
    private val overCounted = "over the $counted finished ${if (counted == 1) unit else "${unit}s"}"

    fun series(): Map<String, Series> = buildMap {
        put(Income, Series("Income by $unit", payload.income))
        put(Spending, Series("Spending by $unit", payload.spending))
        put(Saved, Series("Saved by $unit: income less spending", payload.saved))
        val shares = payload.income.indices.map { share(payload.saved[it], payload.income[it]) }
        put(SavedShare, Series("Share of income saved, by $unit", shares, share = true))
        payload.categories.forEach { put(it.id, Series("${it.name}, spending by $unit", it.values)) }
    }

    fun all(): Map<String, Figure> = buildMap {
        averages()
        totals()
        habits()
        budgets()
        split()
        planned()
        loans()
        balance()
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
            val limit = "$name for the period: its amount a month, a month partly in it its share"
            amount("${budget.id}.limit", limit, budget.limit)
            amount("${budget.id}.spent", "$name, spent over the period", budget.spent)
            if (budget.left >= 0) {
                amount("${budget.id}.left", "$name, left over the period", budget.left)
            } else {
                amount("${budget.id}.over", "$name, spent beyond it over the period", -budget.left)
            }
            if (months > 0) {
                count("${budget.id}.overMonths", "Finished months $name went over, of the $months", budget.overMonths)
            }
        }
    }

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
    }

    private fun MutableMap<String, Figure>.planned() {
        val planned = payload.planned ?: return
        val time = "from tomorrow to ${planned.until}"
        if (planned.outCount > 0) {
            count("planned.out.count", "Planned payments out $time", planned.outCount)
            amount("planned.out.total", "Planned payments out $time, in all", planned.outTotal)
        }
        if (planned.inCount > 0) {
            count("planned.in.count", "Planned income $time", planned.inCount)
            amount("planned.in.total", "Planned income $time, in all", planned.inTotal)
        }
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

    private fun MutableMap<String, Figure>.balance() {
        val balance = payload.balance
        amount("balance.now", "Balance of the accounts in the balance, today", balance.now)
        val monthly = balance.monthlySpending ?: return
        amount("balance.monthlySpending", "Spending a month on average over the period's finished months", monthly)
        val covered = balance.monthsCovered ?: return
        text("balance.monthsCovered", "Months of that spending the balance covers", monthsText(covered))
    }

    private companion object {
        const val Income = "income"
        const val Spending = "spending"
        const val Saved = "saved"
        const val SavedShare = "savedShare"
    }
}

/** A number of months to their tenth: "4.7". */
fun monthsText(months: Double): String = String.format(Locale.ENGLISH, "%.1f", months)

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
