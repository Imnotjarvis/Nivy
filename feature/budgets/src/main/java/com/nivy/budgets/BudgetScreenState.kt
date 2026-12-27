package com.nivy.budgets

import com.nivy.budgets.model.DisplayBudget
import com.nivy.budgets.range.BudgetRange
import com.nivy.budgets.range.EarlierSalary
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.domain.usecase.split.Carried
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.split.MonthSplit
import kotlinx.collections.immutable.ImmutableList
import java.time.YearMonth
import javax.annotation.concurrent.Immutable

@Immutable
data class BudgetScreenState(
    val baseCurrency: String,
    val budgets: ImmutableList<DisplayBudget>,
    val categories: ImmutableList<Category>,
    val accounts: ImmutableList<Account>,
    // How the month's salary splits into buckets: null until it's loaded.
    val split: MonthSplit?,
    // A period that isn't a month, a month at a time: null on a month, and until it's loaded.
    val range: BudgetRange? = null,
    // The running month's split, for the buckets set up from such a period to start from: null once
    // there's a salary, as the period then has no way to set them up.
    val setUpSplit: MonthSplit? = null,
    // What's set aside as a share of the salary, from 0 to 1, when it's set as one: null as an amount.
    val setAsideShare: Double?,
    // The salary as a fixed amount, and whether each month's is what comes in that month instead.
    val fixedSalary: Double = 0.0,
    val salaryFromIncome: Boolean = false,
    // The month the spending money carries over from: null while it's off. And on the running month,
    // when it carries over from a month before it, what the months from that one didn't spend, from
    // the first recorded month at the earliest.
    val carrySince: YearMonth? = null,
    val carried: Carried? = null,
    // The month of the first paid transaction, the earliest to carry over from: null without one.
    val firstMonth: YearMonth? = null,
    // While the month waits for its income, the salary being each month's income: the most recent
    // month before it whose income came in, and how much, for its split to be planned from. Null
    // otherwise, and without one.
    val earlierSalary: EarlierSalary? = null,
    // The period picked, on the tab or on a budget's page: null until the first load ends.
    val period: TimePeriod?,
    // The period whose content the state holds: null until the first load ends, and while another's is
    // on its way, the state then holding none of the budgets, the split or the range.
    val contentPeriod: TimePeriod?,
    val reorderModalVisible: Boolean,
    val budgetModalData: BudgetModalData?
)
