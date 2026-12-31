package com.nivy.wallet.domain.logic

import androidx.compose.ui.graphics.toArgb
import arrow.core.raise.either
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.repository.AccountRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.account.AdjustAccountBalanceUseCase
import com.nivy.domain.usecase.creditcard.AccountCardsUseCase
import com.nivy.domain.usecase.loan.LoanTransactionsUseCase
import com.nivy.domain.usecase.loan.NoLoanExchangeRate
import com.nivy.ui.R
import com.nivy.wallet.domain.logic.model.CreateAccountData
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

class AccountCreator @Inject constructor(
    private val adjustAccountBalanceUseCase: AdjustAccountBalanceUseCase,
    private val accountRepository: AccountRepository,
    private val accountCardsUseCase: AccountCardsUseCase,
    private val loanTransactionsUseCase: LoanTransactionsUseCase,
    private val databaseTransaction: DatabaseTransaction,
    private val dataObserver: DataObserver,
    private val userWrites: UserWrites,
    private val dispatchers: DispatchersProvider,
) {
    /** Saves a new account, with its cards and its starting balance: all of it or, when one can't be, nothing. */
    suspend fun createAccount(
        data: CreateAccountData,
        onRefreshUI: suspend () -> Unit
    ) = saving(onRefreshUI) {
        val account = either {
            Account(
                id = AccountId(value = UUID.randomUUID()),
                name = NotBlankTrimmedString.from(data.name).bind(),
                asset = AssetCode.from(data.currency).bind(),
                color = ColorInt(data.color.toArgb()),
                icon = data.icon?.let(IconAsset::from)?.getOrNull(),
                includeInBalance = data.includeBalance,
                type = data.type,
                archived = false,
                orderNum = accountRepository.findMaxOrderNum() + 1,
            )
        }.getOrNull() ?: return@saving
        accountRepository.save(account)
        accountCardsUseCase.save(
            accountId = account.id,
            cards = data.creditCards.map { it.copy(account = account.id) },
        )

        adjustAccountBalanceUseCase.adjust(
            account = account,
            currentBalance = 0.0,
            newBalance = data.balance
        )
    }

    /**
     * Saves the [account], with what its loans' payments count for once its currency is another, and its
     * [creditCards] and [newBalance] unless they're null: all of it or, when one can't be, nothing.
     */
    suspend fun editAccount(
        account: Account,
        newBalance: Double?,
        creditCards: List<CreditCard>?,
        onRefreshUI: suspend () -> Unit
    ) = saving(onRefreshUI) {
        loanTransactionsUseCase.saveAccount(account)
        creditCards?.let { accountCardsUseCase.save(account.id, it) }
        newBalance?.let { adjustAccountBalanceUseCase.adjust(account = account, newBalance = it) }
    }

    /**
     * Runs [save] in the background, in one database transaction, then says that accounts changed and runs
     * [onRefreshUI]; a failure is shown instead.
     */
    private suspend fun saving(onRefreshUI: suspend () -> Unit, save: suspend () -> Unit) {
        // A new account's dialog has closed: without the message, the account would seem saved.
        val saved = try {
            userWrites.save(R.string.msg_account_not_saved) {
                withContext(dispatchers.io) { databaseTransaction.run(save) }
            }
        } catch (e: NoLoanExchangeRate) {
            e.sayWhy(userWrites::refuse)
            false
        }
        if (!saved) return
        dataObserver.post(DataWriteEvent.AccountsChanged)
        onRefreshUI()
    }
}
