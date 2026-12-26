package com.nivy.wallet.domain.logic

import android.database.sqlite.SQLiteException
import androidx.compose.ui.graphics.Color
import com.nivy.base.SaveHaptics
import com.nivy.base.Toaster
import com.nivy.base.model.AccountType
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
import com.nivy.domain.UserWrites
import com.nivy.ui.R
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.utils.ioThread
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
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
    private val creator = AccountCreator(
        adjustAccountBalanceUseCase = adjustBalance,
        accountRepository = accountRepository,
        accountCardsUseCase = accountCards,
        userWrites = UserWrites(toaster, saveHaptics),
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

    @Before
    fun setUp() {
        mockkStatic("com.nivy.wallet.utils.MVVMExtKt")
        coEvery { ioThread<Any?>(any()) } coAnswers { firstArg<suspend () -> Any?>().invoke() }
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `an account that can't be saved says so, and isn't shown as created`() = runTest {
        var shown = false

        creator.createAccount(bankData) { shown = true }

        coVerify { toaster.show(R.string.msg_account_not_saved, any()) }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
        shown shouldBe false
    }

    @Test
    fun `an account edit that can't be saved says so, and isn't shown as made`() = runTest {
        var shown = false

        creator.editAccount(bank, newBalance = 0.0, creditCards = null) { shown = true }

        coVerify { toaster.show(R.string.msg_account_not_saved, any()) }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
        shown shouldBe false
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
        coEvery { accountRepository.save(any()) } returns Unit

        creator.editAccount(bank, newBalance = null, creditCards = null) {}
        creator.editAccount(bank, newBalance = 80.0, creditCards = null) {}

        coVerify(exactly = 1) { adjustBalance.adjust(any(), any(), any()) }
        coVerify { adjustBalance.adjust(account = bank, newBalance = 80.0) }
    }

    @Test
    fun `an account edit saves its cards before a new balance, which then holds as typed`() = runTest {
        // given
        coEvery { accountRepository.save(any()) } returns Unit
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
