package com.nivy.data.model

import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.sync.Identifiable
import com.nivy.data.model.sync.UniqueId
import java.util.UUID

@JvmInline
value class BudgetId(override val value: UUID) : UniqueId

/**
 * A monthly spending limit, in the base currency.
 *
 * @property categories the categories it counts; empty means every category, a total budget.
 * @property accounts the accounts it counts; empty means every account.
 */
data class Budget(
    override val id: BudgetId,
    val name: NotBlankTrimmedString,
    val amount: PositiveDouble,
    val categories: List<CategoryId>,
    val accounts: List<AccountId>,
    val orderNum: Double,
) : Identifiable<BudgetId>

/** Its expenses among [transactions]: of its accounts and categories, all of them when it has none. */
fun Budget.expensesIn(transactions: List<Transaction>): List<Expense> = transactions
    .filterIsInstance<Expense>()
    .filter { accounts.isEmpty() || it.account in accounts }
    .filter { categories.isEmpty() || it.category in categories }

/**
 * The budget once [account] or [category] is deleted: without it. Null when it counted nothing else:
 * with none left, it would count every one.
 */
fun Budget.without(account: AccountId? = null, category: CategoryId? = null): Budget? = when {
    accounts.isNotEmpty() && accounts.all { it == account } -> null
    categories.isNotEmpty() && categories.all { it == category } -> null
    else -> copy(accounts = accounts.filter { it != account }, categories = categories.filter { it != category })
}
