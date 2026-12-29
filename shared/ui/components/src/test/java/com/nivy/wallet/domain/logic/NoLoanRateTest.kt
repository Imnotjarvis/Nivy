package com.nivy.wallet.domain.logic

import com.nivy.data.model.primitive.AssetCode
import com.nivy.domain.usecase.loan.NoLoanExchangeRate
import com.nivy.ui.R
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** Why a loan can't be saved without a rate: it names the currency to add one for, or both. */
class NoLoanRateTest {
    @Test
    fun `it names the one currency without a rate, or both`() = runTest {
        said("GBP") shouldBe (R.string.msg_no_loan_exchange_rate to listOf("GBP"))
        said("GBP", "USD") shouldBe (R.string.msg_no_loan_exchange_rates to listOf("GBP", "USD"))
    }

    private suspend fun said(vararg missing: String): Pair<Int, List<Any>> {
        var said = 0 to emptyList<Any>()
        NoLoanExchangeRate(missing.map(AssetCode::unsafe)).sayWhy { message, args -> said = message to args.toList() }
        return said
    }
}
