package com.nivy.wallet.domain.logic

import android.database.sqlite.SQLiteException
import androidx.compose.ui.graphics.Color
import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.base.model.AccountType
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.repository.AccountRepository
import com.nivy.domain.usecase.account.AdjustAccountBalanceUseCase
import com.nivy.domain.usecase.creditcard.AccountCardsUseCase
import com.nivy.domain.usecase.loan.LoanTransactionsUseCase
import com.nivy.domain.usecase.loan.NoLoanExchangeRate
import com.nivy.domain.UserWrites
import com.nivy.ui.R
import com.nivy.wallet.domain.logic.model.CreateAccountData
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.UUID

class AccountCreatorTest {

    private val toaster = mockk<Toaster>(relaxed = true)
    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)
    private val accountRepository = mockk<AccountRepository> {
        coEvery { findMaxOrderNum() } returns 0.0
        coEvery { save(any()) } throws SQLiteException("disk I/O error")
    }
    private val adjustBalance = mockk<AdjustAccountBalanceUseCase>(relaxed = true)
    private val accountCards = mockk<AccountCardsUseCase>(relaxUnitFun = true)
    private val loanTransactions = mockk<LoanTransactionsUseCase>(relaxUnitFun = true)

    // The database transaction's block runs as it is; inTransaction says when.
    private var inTransaction = false
    private val databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R {
            inTransaction = true
            return try {
                block()
            } finally {
                inTransaction = false
            }
        }
    }

    // Whether each change of accounts was announced inside the database transaction.
    private val announced = mutableListOf<Boolean>()
    private val dataObserver = mockk<DataObserver> {
        coEvery { post(DataWriteEvent.AccountsChanged) } answers { announced += inTransaction }
    }
    private val creator = AccountCreator(
        adjustAccountBalanceUseCase = adjustBalance,
        accountRepository = accountRepository,
        accountCardsUseCase = accountCards,
        loanTransactionsUseCase = loanTransactions,
        databaseTransaction = databaseTransaction,
        dataObserver = dataObserver,
        userWrites = UserWrites(toaster, saveHaptics),
        dispatchers = TestDispatchersProvider,
    )

    private val bankData = CreateAccountData(
        name = "Bank",
        currency = "EUR",
        color = Color.Blue,
        icon = null,
        balance = 0.0,
    )
    private val bank = Account(
        id = AccountId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("Bank"),
        asset = AssetCode.unsafe("EUR"),
        color = ColorInt(0),
        icon = null,
        includeInBalance = true,
        type = AccountType.BANK,
        archived = false,
        orderNum = 0.0,
    )

    @Test
    fun `an account that can't be saved says so, and isn't shown as created`() = runTest {
        var shown = false

        creator.createAccount(bankData) { shown = true }

        coVerify { toaster.show(R.string.msg_account_not_saved) }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
        shown shouldBe false
    }

    @Test
    fun `an account edit that can't be saved says so, and isn't shown as made`() = runTest {
        coEvery { loanTransactions.saveAccount(any()) } throws SQLiteException("disk I/O error")
        var shown = false

        creator.editAccount(bank, newBalance = 0.0, creditCards = null) { shown = true }

        coVerify { toaster.show(R.string.msg_account_not_saved) }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
        shown shouldBe false
    }

    @Test
    fun `without a rate for a loan's payments, an account keeps its currency and the message says why`() = runTest {
        // given
        val dollars = AssetCode.unsafe("USD")
        coEvery { loanTransactions.saveAccount(any()) } throws NoLoanExchangeRate(listOf(dollars))
        var shown = false

        // when
        creator.editAccount(bank.copy(asset = dollars), newBalance = 80.0, creditCards = emptyList()) { shown = true }

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_no_loan_exchange_rate, "USD") }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
        coVerify(exactly = 0) {
            accountCards.save(any(), any())
            adjustBalance.adjust(any(), any(), any())
        }
        shown shouldBe false
    }

    @Test
    fun `an account added is one database transaction, with its cards and its starting balance`() = runTest {
        // given
        val writes = mutableListOf<Boolean>()
        coEvery { accountRepository.save(any()) } answers { writes += inTransaction }
        coEvery { accountCards.save(any(), any()) } answers { writes += inTransaction }
        coEvery { adjustBalance.adjust(any(), any(), any()) } answers { writes += inTransaction }

        // when
        creator.createAccount(bankData.copy(balance = 80.0)) {}

        // then
        writes shouldBe listOf(true, true, true)
    }

    @Test
    fun `an account edit is one database transaction, with its loans' payments, its cards and its balance`() = runTest {
        // given
        val writes = mutableListOf<Boolean>()
        coEvery { loanTransactions.saveAccount(any()) } answers { writes += inTransaction }
        coEvery { accountCards.save(any(), any()) } answers { writes += inTransaction }
        coEvery { adjustBalance.adjust(any(), any(), any()) } answers { writes += inTransaction }

        // when
        creator.editAccount(bank, newBalance = 80.0, creditCards = emptyList()) {}

        // then
        coVerify { loanTransactions.saveAccount(bank) }
        writes shouldBe listOf(true, true, true)
    }

    @Test
    fun `an account added or edited is announced once, after all of it is saved`() = runTest {
        // given
        coEvery { accountRepository.save(any()) } returns Unit

        // when
        creator.createAccount(bankData) {}

        // then
        announced shouldBe listOf(false)

        // when
        creator.editAccount(bank, newBalance = 80.0, creditCards = emptyList()) {}

        // then
        announced shouldBe listOf(false, false)
    }

    @Test
    fun `an account whose starting balance can't be saved isn't announced`() = runTest {
        // given
        coEvery { accountRepository.save(any()) } returns Unit
        coEvery { adjustBalance.adjust(any(), any(), any()) } throws SQLiteException("disk I/O error")

        // when
        creator.createAccount(bankData.copy(balance = 80.0)) {}

        // then
        announced shouldBe emptyList()
        coVerify { toaster.show(R.string.msg_account_not_saved) }
    }

    @Test
    fun `the phone clicks for an account added, and for one edited`() = runTest {
        coEvery { accountRepository.save(any()) } returns Unit

        creator.createAccount(bankData) {}
        creator.editAccount(bank, newBalance = 0.0, creditCards = null) {}

        verify(exactly = 2) { saveHaptics.ended(saved = true) }
    }

    @Test
    fun `an account edit adjusts the balance only to a new one`() = runTest {
        creator.editAccount(bank, newBalance = null, creditCards = null) {}
        creator.editAccount(bank, newBalance = 80.0, creditCards = null) {}

        coVerify(exactly = 1) { adjustBalance.adjust(any(), any(), any()) }
        coVerify { adjustBalance.adjust(account = bank, newBalance = 80.0) }
    }

    @Test
    fun `an account edit saves its cards before a new balance, which then holds as typed`() = runTest {
        // given
        val card = CreditCard(
            id = CreditCardId(UUID.randomUUID()),
            account = bank.id,
            name = NotBlankTrimmedString.unsafe("Visa"),
            chargeDay = 20,
            statementClosingDay = null,
            creditLimit = null,
        )

        // when
        creator.editAccount(bank, newBalance = 80.0, creditCards = listOf(card)) {}

        // then
        coVerifyOrder {
            accountCards.save(bank.id, listOf(card))
            adjustBalance.adjust(account = bank, newBalance = 80.0)
        }
    }
}
