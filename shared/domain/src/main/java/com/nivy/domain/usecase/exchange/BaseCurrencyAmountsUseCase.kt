package com.nivy.domain.usecase.exchange

import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.AccountId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.LoanRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

// How long a change of currency waits for its rates: the page that asks for it waits too.
private val DownloadWait = 15.seconds

/**
 * The amounts with no currency of their own, which are in the base currency: the budgets', the salary
 * and what's set aside of it, and those of the loans and loan records without an account. They're
 * converted as their currency changes, to be worth what they were; without a rate, they keep their
 * numbers.
 */
@Singleton
class BaseCurrencyAmountsUseCase @Inject constructor(
    private val currencyRepository: CurrencyRepository,
    private val exchangeUseCase: ExchangeUseCase,
    private val syncExchangeRatesUseCase: SyncExchangeRatesUseCase,
    private val appPreferences: AppPreferences,
    private val accountRepository: AccountRepository,
    private val budgetRepository: BudgetRepository,
    private val loanRepository: LoanRepository,
    private val databaseTransaction: DatabaseTransaction,
) {
    // One change at a time: while one waits for its rates, the amounts are still in the currency it
    // leaves, and the next converts from the one it sets.
    private val oneChange = Mutex()

    /**
     * Makes [to] the base currency. A rate the phone doesn't have, as after restoring a backup, is
     * downloaded first. False when there's none to be had, so that the amounts kept their numbers.
     *
     * The accounts [following] are those nobody chose the currency of: made in the base currency,
     * they take the new one, and their transactions keep their amounts.
     */
    suspend fun changeBaseCurrency(
        to: AssetCode,
        following: Set<AccountId> = emptySet(),
    ): Boolean = oneChange.withLock {
        // Before the switch: the stored rates are relative to the old base currency.
        val rate = if (hasAmounts()) exchangeRate(from = currencyRepository.getBaseCurrency(), to = to) else 1.0
        save(to, rate, following)
        rate != null
    }

    // Stopped while it's saved, it's saved whole: the settings' file, which has the currency, isn't the
    // database's, and may be written by then.
    private suspend fun save(to: AssetCode, rate: Double?, following: Set<AccountId>) = withContext(NonCancellable) {
        databaseTransaction.run {
            if (rate != null && rate != 1.0) {
                budgetRepository.saveMany(budgetRepository.findAll().map { it.copy(amount = it.amount.at(rate)) })
                val currencies = accountRepository.findAll().associate { it.id to it.asset }
                convertLoans(rate, to, currencies) { it !in currencies }
            }
            if (following.isNotEmpty()) {
                val accounts = accountRepository.findAll().filter { it.id in following }
                accountRepository.saveMany(accounts.map { it.copy(asset = to) })
            }
            appPreferences.setBaseCurrency(to.code, rate ?: 1.0)
        }
    }

    /** Whether there's anything to convert: a new wallet has nothing, and needs no rate. */
    private suspend fun hasAmounts(): Boolean {
        val setAside = appPreferences.settings()?.bufferAmount ?: 0.0
        return appPreferences.salary() != 0.0 || setAside != 0.0 ||
            budgetRepository.findAll().isNotEmpty() || loanRepository.findAll().isNotEmpty()
    }

    /** What one of [from] is worth in [to]: at the phone's rate, or else at one downloaded for it. */
    private suspend fun exchangeRate(from: AssetCode, to: AssetCode): Double? = storedRate(from, to)
        ?: withTimeoutOrNull(DownloadWait) { syncExchangeRatesUseCase.sync(from).getOrNull() }
            ?.let { storedRate(from, to) }

    private suspend fun storedRate(from: AssetCode, to: AssetCode): Double? =
        BaseCurrencyRates(exchangeUseCase, base = to).factor(from)

    /** Before [account] is deleted: its loans and their records are in the base currency from then on. */
    suspend fun convertLoansIn(account: AccountId) {
        val currencies = accountRepository.findAll().associate { it.id to it.asset }
        val base = currencyRepository.getBaseCurrency()
        val rate = BaseCurrencyRates(exchangeUseCase, base).factor(currencies[account] ?: base) ?: 1.0
        if (rate != 1.0) convertLoans(rate, base, currencies - account) { it == account }
    }

    /**
     * Converts at [rate] what the loans and records that [moved] picks by their account hold: they're
     * in the base currency, [base], and the others in their account's of [currencies]. What a record
     * counts for in its loan's currency stays the same, or changes at the loan's rate.
     */
    private suspend fun convertLoans(
        rate: Double,
        base: AssetCode,
        currencies: Map<AccountId, AssetCode>,
        moved: (AccountId?) -> Boolean,
    ) {
        loanRepository.findAll().forEach { loan ->
            val loanMoved = moved(loan.account)
            if (loanMoved) loanRepository.save(loan.copy(amount = loan.amount.at(rate)))
            loanRepository.findRecordsByLoanId(loan.id)
                .filter { loanMoved || moved(it.account) }
                .forEach { record ->
                    val counted = (record.convertedAmount ?: record.amount).at(if (loanMoved) rate else 1.0)
                    val sameCurrency = (currencies[record.account] ?: base) == (currencies[loan.account] ?: base)
                    loanRepository.saveRecord(
                        record.copy(
                            amount = when {
                                !moved(record.account) -> record.amount
                                sameCurrency -> counted
                                else -> record.amount.at(rate)
                            },
                            convertedAmount = counted.takeUnless { sameCurrency },
                        )
                    )
                }
        }
    }

    private fun PositiveDouble.at(rate: Double): PositiveDouble = PositiveDouble.from(value * rate).getOrNull() ?: this
}
