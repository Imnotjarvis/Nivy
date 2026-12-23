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
import javax.inject.Inject

/**
 * The amounts with no currency of their own, which are in the base currency: the budgets', the salary
 * and what's set aside of it, and those of the loans and loan records without an account. They're
 * converted as their currency changes, to be worth what they were; without a rate, they keep their
 * numbers.
 */
class BaseCurrencyAmountsUseCase @Inject constructor(
    private val currencyRepository: CurrencyRepository,
    private val exchangeUseCase: ExchangeUseCase,
    private val appPreferences: AppPreferences,
    private val accountRepository: AccountRepository,
    private val budgetRepository: BudgetRepository,
    private val loanRepository: LoanRepository,
    private val databaseTransaction: DatabaseTransaction,
) {
    /** Makes [to] the base currency. */
    suspend fun changeBaseCurrency(to: AssetCode) {
        // Before the switch: the stored rates are relative to the old base currency.
        val rate = BaseCurrencyRates(exchangeUseCase, base = to).factor(currencyRepository.getBaseCurrency()) ?: 1.0
        databaseTransaction.run {
            if (rate != 1.0) {
                budgetRepository.saveMany(budgetRepository.findAll().map { it.copy(amount = it.amount.at(rate)) })
                val currencies = accountRepository.findAll().associate { it.id to it.asset }
                convertLoans(rate, to, currencies) { it !in currencies }
            }
            appPreferences.setBaseCurrency(to.code, rate)
        }
    }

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
