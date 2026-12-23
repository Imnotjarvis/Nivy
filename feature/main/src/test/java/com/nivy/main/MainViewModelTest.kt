package com.nivy.main

import android.database.sqlite.SQLiteFullException
import com.nivy.base.SaveHaptics
import io.mockk.Called
import com.nivy.domain.usecase.planned.AutomaticPaymentsUseCase
import com.nivy.base.model.TransactionType
import com.nivy.data.model.AccountId
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.QuickAdd
import com.nivy.data.model.QuickAddId
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.quickadd.QuickAddUseCase
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.Navigation
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val quickAddUseCase = mockk<QuickAddUseCase>(relaxUnitFun = true)
    private val automaticPaymentsUseCase = mockk<AutomaticPaymentsUseCase>(relaxUnitFun = true)
    private val nav = mockk<Navigation>(relaxed = true)
    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)

    private val viewModel = MainViewModel(
        mainScreenState = mockk(relaxed = true),
        accountCreator = mockk(relaxed = true),
        currencyRepository = mockk(relaxed = true),
        accountRepository = mockk(relaxed = true),
        categoryRepository = mockk(relaxed = true),
        quickAddRepository = mockk(relaxed = true),
        quickAddUseCase = quickAddUseCase,
        automaticPaymentsUseCase = automaticPaymentsUseCase,
        userWrites = UserWrites(mockk(relaxed = true), saveHaptics),
        saveHaptics = saveHaptics,
        nav = nav,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a quick add with an amount is added at once`() = runTest(dispatcher) {
        // given
        coEvery { quickAddUseCase.add(Metro, null) } returns MetroAdded

        // when
        viewModel.quickAdd(Metro)
        runCurrent()

        // then
        viewModel.amountAsked shouldBe null
        coVerify(exactly = 1) { quickAddUseCase.add(Metro, null) }
        verify { nav wasNot Called }
    }

    @Test
    fun `the automatic payments that came due are added as the app opens, without a click`() =
        runTest(dispatcher) {
            // when
            viewModel.addAutomaticPayments()
            runCurrent()

            // then
            coVerify(exactly = 1) { automaticPaymentsUseCase.addDue() }
            verify { saveHaptics wasNot Called }
        }

    @Test
    fun `one without an amount asks for it, then is added with it`() = runTest(dispatcher) {
        // given
        val lunch = Metro.copy(title = NotBlankTrimmedString.unsafe("Lunch"), amount = null)
        coEvery { quickAddUseCase.add(lunch, PositiveDouble.unsafe(11.8)) } returns MetroAdded

        // when
        viewModel.quickAdd(lunch)
        runCurrent()

        // then
        viewModel.amountAsked shouldBe lunch
        coVerify(exactly = 0) { quickAddUseCase.add(lunch, null) }

        // when
        viewModel.enterAmount(11.8)
        runCurrent()

        // then
        viewModel.amountAsked shouldBe null
        coVerify { quickAddUseCase.add(lunch, PositiveDouble.unsafe(11.8)) }
    }

    @Test
    fun `one the use case can't add opens the editor filled in with it`() = runTest(dispatcher) {
        // given: a transfer between currencies without a rate
        coEvery { quickAddUseCase.add(Metro, null) } returns null

        // when
        viewModel.quickAdd(Metro)
        runCurrent()

        // then: nothing is saved yet, so nothing clicks
        verify { saveHaptics wasNot Called }
        verify {
            nav.navigateTo(
                EditTransactionScreen(
                    initialTransactionId = null,
                    type = TransactionType.EXPENSE,
                    accountId = Metro.account.value,
                    categoryId = Metro.category?.value,
                    title = "Metro",
                    amount = 2.2,
                )
            )
        }
    }

    @Test
    fun `the phone clicks once a quick add is added`() = runTest(dispatcher) {
        // given
        coEvery { quickAddUseCase.add(Metro, null) } returns MetroAdded

        // when
        viewModel.quickAdd(Metro)
        runCurrent()

        // then
        verify(exactly = 1) { saveHaptics.ended(any()) }
        verify(exactly = 1) { saveHaptics.ended(saved = true) }
    }

    @Test
    fun `a quick add the database refuses gives the two clicks`() = runTest(dispatcher) {
        // given
        coEvery { quickAddUseCase.add(Metro, null) } throws SQLiteFullException("database or disk is full")

        // when
        viewModel.quickAdd(Metro)
        runCurrent()

        // then
        verify(exactly = 1) { saveHaptics.ended(any()) }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
    }

    private companion object {
        val Bank = AccountId(UUID.randomUUID())

        val Metro = QuickAdd(
            id = QuickAddId(UUID.randomUUID()),
            type = TransactionType.EXPENSE,
            account = Bank,
            toAccount = null,
            amount = PositiveDouble.unsafe(2.2),
            category = CategoryId(UUID.randomUUID()),
            title = NotBlankTrimmedString.unsafe("Metro"),
            creditCard = null,
            orderNum = 0.0,
        )

        val MetroAdded = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = Metro.title,
            description = null,
            category = Metro.category,
            time = Instant.parse("2026-11-17T08:30:00Z"),
            settled = true,
            metadata = TransactionMetadata(
                recurringRuleId = null,
                paidForDateTime = null,
                loanRecordId = null,
                purchaseDateTime = null,
            ),
            value = PositiveValue(PositiveDouble.unsafe(2.2), AssetCode.unsafe("EUR")),
            account = Bank,
        )
    }
}
