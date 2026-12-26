package com.nivy.importdata.cashew

import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.ExchangeRate
import com.nivy.data.model.Expense
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Tag
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.importdata.cashew.CashewPlanner.Companion.NoMetadata
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

internal val Now: Instant = Instant.parse("2026-11-11T10:00:00Z")

/** A wallet to import into: empty, in euros, on UTC, unless told otherwise. */
internal fun wallet(
    accounts: List<Account> = emptyList(),
    categories: List<Category> = emptyList(),
    tags: List<Tag> = emptyList(),
    manualRates: List<ExchangeRate> = emptyList(),
    base: String = "EUR",
) = NivyWallet(
    accounts = accounts,
    categories = categories,
    tags = tags,
    transactions = emptyList(),
    plannedPayments = emptyList(),
    loans = emptyList(),
    loanRecords = emptyList(),
    budgets = emptyList(),
    manualRates = manualRates,
    baseCurrency = AssetCode.unsafe(base),
    zone = ZoneOffset.UTC,
    now = Now,
    lastLoanOrder = -1.0,
    lastBudgetOrder = -1.0,
)

/** This wallet once [plan] is written into it, with the next payment of each planned payment due. */
internal fun NivyWallet.with(plan: CashewPlan): NivyWallet {
    val written = plan.transactions.mapTo(HashSet()) { it.id }
    val plansPaid = plan.paidPlans.keys.filter { it.interval == null }
    return copy(
        accounts = accounts + plan.accounts,
        categories = categories + plan.categories,
        tags = tags + plan.tags,
        transactions = transactions.filterNot { it.id in written } + plan.transactions +
            plan.plannedPayments.map(::due),
        plannedPayments = plannedPayments - plansPaid.toSet() + plan.plannedPayments,
        loans = loans + plan.loans,
        loanRecords = loanRecords + plan.loanRecords,
        budgets = budgets + plan.budgets,
    )
}

/** The payment due at the start of [rule], as the app plans it. */
internal fun due(rule: PlannedPaymentRule): Transaction = Expense(
    id = TransactionId(UUID.randomUUID()),
    title = rule.title,
    description = rule.description,
    category = rule.category,
    time = rule.startDate,
    settled = false,
    metadata = NoMetadata.copy(recurringRuleId = rule.id.value),
    value = PositiveValue(rule.amount, AssetCode.EUR),
    account = rule.account,
)

/** The plan for a Cashew file that [build] fills, read from the file as the import reads it. */
internal fun plan(wallet: NivyWallet = wallet(), build: CashewFile.() -> Unit): CashewPlan =
    CashewFile().use { file ->
        file.build()
        planCashewImport(readCashew(file.tables), wallet)
    }
