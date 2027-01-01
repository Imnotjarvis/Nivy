package com.nivy.piechart.usecase

import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.TransactionType
import com.nivy.base.resource.ResourceProvider
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getTransactionType
import com.nivy.design.system.colors.RedLight
import com.nivy.domain.usecase.transaction.TransactionsIncomeExpenseUseCase
import com.nivy.domain.usecase.transaction.TransactionsInRangeUseCase
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.MonthBefore
import com.nivy.wallet.data.model.toCloseTimeRange
import com.nivy.piechart.AccountAmount
import com.nivy.piechart.CategoryAmount
import com.nivy.piechart.ChangeFromBefore
import com.nivy.ui.R
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.domain.pure.account.filterExcluded
import com.nivy.wallet.domain.pure.data.IncomeExpenseTransferPair
import com.nivy.wallet.utils.showsAsZero
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.util.UUID
import javax.inject.Inject

class PieChartUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
    private val transactionsInRangeUseCase: TransactionsInRangeUseCase,
    private val transactionsIncomeExpenseUseCase: TransactionsIncomeExpenseUseCase,
    private val categoryRepository: CategoryRepository,
    private val resourceProvider: ResourceProvider,
    private val dispatchers: DispatchersProvider,
) {

    private val accountTransfersCategory =
        Category(
            name = NotBlankTrimmedString.unsafe(resourceProvider.getString(R.string.account_transfers)),
            color = ColorInt(RedLight.toArgb()),
            icon = IconAsset.unsafe("transfer"),
            id = CategoryId(UUID.randomUUID()),
            orderNum = 0.0,
        )

    /**
     * The total of [type] in [range], in the accounts listed, or in all those in the balance when none is,
     * and what it splits into. Of the [existingTransactions] alone where it's given some, or none that are
     * left, as Search and Reports give theirs, whatever account they're of when none is listed. With
     * [monthBefore], how the total compares with that month's.
     */
    suspend fun pieChart(
        baseCurrency: String,
        range: FromToTimeRange,
        type: TransactionType,
        accountIdFilterList: List<UUID>,
        treatTransferAsIncExp: Boolean = false,
        existingTransactions: List<Transaction>? = null,
        monthBefore: MonthBefore? = null,
    ): PieChartData = withContext(dispatchers.io) {
        val allAccounts = accountRepository.findAll()
        val accountsUsed = usableAccounts(allAccounts, accountIdFilterList, given = existingTransactions != null)
        // The month before is read alongside the shown one, so that it adds next to nothing to the wait.
        val earlier = monthBefore?.let { async { transactionsIn(it.whole, accountsUsed) } }
        val transactions = existingTransactions ?: transactionsIn(range, accountsUsed)

        suspend fun totalsOf(counted: List<Transaction>) =
            transactionsIncomeExpenseUseCase.incomeExpense(counted, baseCurrency, accountsUsed)

        val totals = totalsOf(transactions)
        val total = totals.of(type, treatTransferAsIncExp)
        val categoryAmounts = categoryAmounts(
            baseCurrency = baseCurrency,
            type = type,
            addAssociatedTransactions = existingTransactions != null,
            transactions = transactions,
            accountsUsed = accountsUsed,
        ) + accountTransfers(
            type = type,
            // What the total has beyond its type's own: nothing when the page doesn't count transfers.
            amount = (total - totals.of(type)).toDouble(),
            accountIdFilterList = accountIdFilterList,
            transactions = transactions,
        )

        PieChartData(
            totalAmount = total.toDouble(),
            // Largest first; those with nothing are left out.
            categoryAmounts = categoryAmounts.filter { it.amount != 0.0 }
                .sortedByDescending { it.amount }.toImmutableList(),
            accountAmounts = accountAmounts(
                baseCurrency = baseCurrency,
                type = type,
                transactions = transactions,
                accountsUsed = accountsUsed,
            ).toImmutableList(),
            accountsCovered = accountsUsed.size,
            accountIdFilterList = accountIdFilterList.ifEmpty {
                if (accountsUsed.size < allAccounts.size) accountsUsed.map { it.id.value } else emptyList()
            }.toImmutableList(),
            // What the total leaves out: the transactions of its type left out of the statistics.
            leftOut = transactionsIncomeExpenseUseCase.leftOut(transactions, baseCurrency, accountsUsed)
                .of(type, treatTransferAsIncExp).toDouble(),
            change = monthBefore?.let { before ->
                changeFrom(before, now = transactions, then = earlier?.await().orEmpty(), baseCurrency) { counted ->
                    totalsOf(counted).of(type, treatTransferAsIncExp).toDouble()
                }
            },
        )
    }

    private suspend fun transactionsIn(range: FromToTimeRange, accounts: List<Account>): List<Transaction> =
        transactionsInRangeUseCase.transactions(
            range = range.toCloseTimeRange(),
            accountIdFilterSet = accounts.map { it.id.value }.toHashSet()
        )

    // How the shown month's transactions, [now], compare with those of the month [before], [then], as
    // [total] adds up what counts of each. None when that month had nothing, or when the two come to the
    // same to the cent.
    private suspend fun changeFrom(
        before: MonthBefore,
        now: List<Transaction>,
        then: List<Transaction>,
        baseCurrency: String,
        total: suspend (List<Transaction>) -> Double,
    ): ChangeFromBefore? {
        if (total(then) == 0.0) return null
        val amount = total(now.filter { before.now.includes(it.time) }) -
            total(then.filter { before.then.includes(it.time) })
        return ChangeFromBefore(amount = amount, month = before.month, sameDay = before.sameDay)
            .takeUnless { amount.showsAsZero(NivyCurrency.fromCode(baseCurrency)) }
    }

    // The accounts the page covers: the filtered ones, or all accounts included in the balance. Where it's
    // [given] its transactions, all there are: the total counts them whatever account they're of, and so
    // do its parts.
    private fun usableAccounts(
        allAccounts: List<Account>,
        accountIdFilterList: List<UUID>,
        given: Boolean,
    ): List<Account> = when {
        accountIdFilterList.isNotEmpty() -> allAccounts.filter { accountIdFilterList.contains(it.id.value) }
        given -> allAccounts
        else -> filterExcluded(allAccounts)
    }

    // Each category's total of the page's type.
    private suspend fun categoryAmounts(
        baseCurrency: String,
        type: TransactionType,
        addAssociatedTransactions: Boolean,
        transactions: List<Transaction>,
        accountsUsed: List<Account>,
    ): List<CategoryAmount> {
        val byCategory = transactions.groupBy { it.category }
        // null stands for transactions without a category
        return categoryRepository.findAll().plus(null).map { category ->
            val own = byCategory[category?.id].orEmpty()
            CategoryAmount(
                category = category,
                amount = transactionsIncomeExpenseUseCase.incomeExpense(own, baseCurrency, accountsUsed)
                    .of(type).toDouble(),
                associatedTransactions = if (addAssociatedTransactions) {
                    own.filter { it.getTransactionType() == type }
                } else {
                    emptyList()
                },
                isCategoryUnspecified = category == null
            )
        }
    }

    // Each account's total of the page's type, largest first; accounts with nothing are left out.
    // So are transfers: they move money between the user's own accounts, and pay nothing.
    private suspend fun accountAmounts(
        baseCurrency: String,
        type: TransactionType,
        transactions: List<Transaction>,
        accountsUsed: List<Account>,
    ): List<AccountAmount> {
        val byAccount = transactions.groupBy { it.getFromAccount() }
        return accountsUsed.map { account ->
            val totals = transactionsIncomeExpenseUseCase.incomeExpense(
                transactions = byAccount[account.id].orEmpty(),
                baseCurrency = baseCurrency,
                accounts = listOf(account),
            )
            AccountAmount(account = account, amount = totals.of(type).toDouble())
        }.filter { it.amount != 0.0 }
            .sortedByDescending { it.amount }
    }

    // The page's side of the totals, with its transfers where they count as income and expenses.
    private fun IncomeExpenseTransferPair.of(type: TransactionType, withTransfers: Boolean = false): BigDecimal =
        when (type) {
            TransactionType.INCOME -> if (withTransfers) income + transferIncome else income
            TransactionType.EXPENSE -> if (withTransfers) expense + transferExpense else expense
            else -> error("not supported transactionType - $type")
        }

    // The part for the transfers between accounts, which come to [amount].
    private fun accountTransfers(
        type: TransactionType,
        amount: Double,
        accountIdFilterList: List<UUID>,
        transactions: List<Transaction>,
    ) = CategoryAmount(
        category = accountTransfersCategory,
        amount = amount,
        associatedTransactions = transactions.filterIsInstance<Transfer>().filter {
            (if (type == TransactionType.EXPENSE) it.fromAccount else it.toAccount).value in accountIdFilterList
        },
        isCategoryUnspecified = true,
    )
}

data class PieChartData(
    val totalAmount: Double,
    val categoryAmounts: ImmutableList<CategoryAmount>,
    val accountAmounts: ImmutableList<AccountAmount> = persistentListOf(),
    // How many accounts the page covers: it splits by account only where there's more than one.
    val accountsCovered: Int = 0,
    // The accounts the total counts, which a category's page opened from it keeps to: none when it's all of
    // them.
    val accountIdFilterList: ImmutableList<UUID> = persistentListOf(),
    // What the total leaves out: its type's transactions left out of the statistics, transfers too
    // when they count as income and expenses, in the base currency.
    val leftOut: Double = 0.0,
    val change: ChangeFromBefore? = null,
)
