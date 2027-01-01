package com.nivy.domain.usecase.exchange

import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.backup.BaseCurrencyOnRestore
import com.nivy.data.backup.NivyCompleteData
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.AccountId
import com.nivy.data.model.MissingRate
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.ExchangeRatesRepository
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
 * numbers. The exchange rates set by hand carry over with them.
 */
@Singleton
class BaseCurrencyAmountsUseCase @Inject constructor(
    private val currencyRepository: CurrencyRepository,
    private val exchangeUseCase: ExchangeUseCase,
    private val exchangeRatesRepository: ExchangeRatesRepository,
    private val syncExchangeRatesUseCase: SyncExchangeRatesUseCase,
    private val appPreferences: AppPreferences,
    private val accountRepository: AccountRepository,
    private val budgetRepository: BudgetRepository,
    private val loanRepository: LoanRepository,
    private val databaseTransaction: DatabaseTransaction,
    private val dataObserver: DataObserver,
) : BaseCurrencyOnRestore {
    // One change at a time: while one waits for its rates, the amounts are still in the currency it
    // leaves, and the next converts from the one it sets.
    private val oneChange = Mutex()

    /**
     * Makes [to] the base currency. A rate the phone doesn't have, as after restoring a backup, is
     * downloaded first. Returns it when there's none to be had, so that the amounts kept their numbers.
     *
     * The accounts [following] are those nobody chose the currency of: made in the base currency,
     * they take the new one, and their transactions keep their amounts.
     */
    suspend fun changeBaseCurrency(
        to: AssetCode,
        following: Set<AccountId> = emptySet(),
    ): MissingRate? = change(to) { rate ->
        if (following.isNotEmpty()) {
            val accounts = accountRepository.findAll().filter { it.id in following }
            accountRepository.saveMany(accounts.map { it.copy(asset = to) })
        }
        appPreferences.setBaseCurrency(to.code, rate)
    }.also { if (following.isNotEmpty()) dataObserver.post(DataWriteEvent.AccountsChanged) }

    /** [changeBaseCurrency], together with what an [import] saves, which is in [to] already. */
    suspend fun changeWithImport(to: AssetCode, import: suspend () -> Unit): MissingRate? = change(to) { rate ->
        import()
        appPreferences.setBaseCurrency(to.code, rate)
    }

    override suspend fun changeTo(backup: NivyCompleteData, restore: suspend (rate: Double) -> Unit): MissingRate? =
        change(
            to = backup.settings.firstOrNull()?.let { AssetCode.from(it.currency).getOrNull() },
            replaced = backup,
            save = restore,
        )

    /**
     * Converts what's in the base currency to [to], if it's another, and runs [save] in the same database
     * transaction, with the rate: 1 without one, or with nothing to convert. All of it is saved or none, the
     * settings with the database's rows. What's [replaced] by a backup asks for no rate. Returns the rate when
     * there's none to be had.
     */
    private suspend fun change(
        to: AssetCode?,
        replaced: NivyCompleteData = NivyCompleteData(),
        save: suspend (rate: Double) -> Unit,
    ): MissingRate? = oneChange.withLock {
        // Before the switch: the stored rates are relative to the old base currency.
        val from = currencyRepository.getBaseCurrency()
        val base = to ?: from
        val rate = if (hasAmounts(from, replaced)) exchangeRate(from, base) else 1.0
        // Stopped while it's saved, it's saved whole: the settings' file, which has the currency, isn't the
        // database's, and may be written by then. A full database can refuse as late as its transaction ends:
        // the settings are put back with its rows.
        withContext(NonCancellable) {
            appPreferences.allOrNone {
                databaseTransaction.run {
                    if (rate != null && base != from) {
                        if (rate != 1.0) convertAmounts(base, rate)
                        carryRatesByHand(from, base, rate)
                    }
                    save(rate ?: 1.0)
                }
            }
        }
        if (rate == null) MissingRate(from, base) else null
    }

    private suspend fun convertAmounts(to: AssetCode, rate: Double) {
        budgetRepository.saveMany(budgetRepository.findAll().map { it.copy(amount = it.amount.at(rate)) })
        val currencies = accountRepository.findAll().associate { it.id to it.asset }
        convertLoans(rate, to, currencies) { it !in currencies }
    }

    /**
     * The rates set by hand are what one of the base currency buys: divided by [rate], what one of [from] is
     * worth in [to], they say the same of the new one, and the one between the two is turned around. They leave
     * the old one, so that going back to it brings none that was changed or removed meanwhile. One the new one
     * has already, left there when there was no rate, stays, unless one that carries over takes its place.
     */
    private suspend fun carryRatesByHand(from: AssetCode, to: AssetCode, rate: Double) {
        val byHand = exchangeRatesRepository.findAllManuallyOverridden().filter { it.baseCurrency == from }
        byHand.forEach { exchangeRatesRepository.deleteByBaseCurrencyAndCurrency(it.baseCurrency, it.currency) }
        exchangeRatesRepository.saveManyRates(
            byHand.filter { it.currency != from }.mapNotNull {
                val between = it.currency == to
                PositiveDouble.from(if (between) 1 / rate else it.rate.value / rate).getOrNull()?.let { carried ->
                    it.copy(baseCurrency = to, currency = if (between) from else it.currency, rate = carried)
                }
            }
        )
    }

    /**
     * Whether there's anything in the base currency, [base], but for what's [replaced]: a new wallet has nothing,
     * and needs no rate.
     */
    private suspend fun hasAmounts(base: AssetCode, replaced: NivyCompleteData): Boolean {
        val setAside = appPreferences.settings()?.bufferAmount ?: 0.0
        val budgets = replaced.budgets.mapTo(mutableSetOf()) { it.id }
        return (appPreferences.salary() != 0.0 && AppPreferences.BackupSalary !in replaced.sharedPrefs) ||
            (setAside != 0.0 && replaced.settings.isEmpty()) ||
            budgetRepository.findAll().any { it.id.value !in budgets } ||
            hasLoans(replaced) ||
            exchangeRatesRepository.findAllManuallyOverridden().any { it.baseCurrency == base }
    }

    private suspend fun hasLoans(replaced: NivyCompleteData): Boolean {
        val loans = replaced.loans.mapTo(mutableSetOf()) { it.id }
        val records = replaced.loanRecords.mapTo(mutableSetOf()) { it.id }
        return loanRepository.findAll().any { loan ->
            loan.id.value !in loans || loanRepository.findRecordsByLoanId(loan.id).any { it.id.value !in records }
        }
    }

    /**
     * What one of [from] is worth in [to]: at the phone's rate, or else at one downloaded for it. One the phone
     * has no room for ends the change instead, with nothing changed.
     */
    private suspend fun exchangeRate(from: AssetCode, to: AssetCode): Double? = storedRate(from, to)
        ?: withTimeoutOrNull(DownloadWait) { syncExchangeRatesUseCase.syncOrThrow(from).getOrNull() }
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
