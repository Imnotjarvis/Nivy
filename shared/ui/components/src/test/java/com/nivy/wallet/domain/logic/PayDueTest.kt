package com.nivy.wallet.domain.logic

import android.database.sqlite.SQLiteException
import com.nivy.base.SaveHaptics
import com.nivy.base.Toaster
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.domain.usecase.planned.NoTransferExchangeRate
import com.nivy.ui.R
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Test

class PayDueTest {
    private val toaster = mockk<Toaster>(relaxed = true)
    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)
    private val userWrites = UserWrites(toaster, saveHaptics)
    private val dueTransactionsUseCase = mockk<DueTransactionsUseCase>()
    private val due = mockk<Transfer>()

    @Test
    fun `a payment made clicks once, with nothing said`() = runTest {
        // given
        coEvery { dueTransactionsUseCase.pay(due) } returns due

        // when
        val paid = userWrites.pay(due, dueTransactionsUseCase)

        // then
        paid shouldBe true
        verify(exactly = 1) { saveHaptics.ended(saved = true) }
        coVerify(exactly = 0) { toaster.show(any<Int>()) }
    }

    @Test
    fun `a transfer without the rate it needs isn't paid, and the message asks for one`() = runTest {
        // given
        coEvery { dueTransactionsUseCase.pay(due) } throws
            NoTransferExchangeRate(from = AssetCode.EUR, to = AssetCode.unsafe("JPY"))

        // when
        val paid = userWrites.pay(due, dueTransactionsUseCase)

        // then
        paid shouldBe false
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
        coVerify(exactly = 1) { toaster.show(R.string.msg_enter_exchange_rate) }
    }

    @Test
    fun `a payment the database refuses says so`() = runTest {
        // given
        coEvery { dueTransactionsUseCase.pay(due) } throws SQLiteException("disk I/O error")

        // when
        val paid = userWrites.pay(due, dueTransactionsUseCase)

        // then
        paid shouldBe false
        coVerify(exactly = 1) { toaster.show(R.string.msg_change_not_saved) }
    }
}
