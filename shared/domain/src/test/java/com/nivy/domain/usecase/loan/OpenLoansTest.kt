package com.nivy.domain.usecase.loan

import com.nivy.base.model.LoanType
import com.nivy.data.model.Account
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import com.nivy.wallet.domain.pure.loan.LoanProgress
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.UUID

class OpenLoansTest {
    private val numbers = HomeNumbers()

    @Test
    fun `each open loan counts in its account's currency, or the base one without an account`() = runTest {
        // given: 2 dollars to a euro, and no rate for pesos
        val dollars = numbers.account("Dollars", currency = "USD")
        val pesos = numbers.account("Pesos", currency = "ARS")
        numbers.rate("USD", perEuro = 2.0)

        // when
        val open = BaseCurrencyRates(numbers.exchange, AssetCode.EUR).openLoans(
            loans = listOf(
                loan(LoanType.BORROW, dollars) to LoanProgress(total = 100.0, paid = 40.0, interestPaid = 5.0),
                loan(LoanType.BORROW, account = null) to LoanProgress(total = 300.0, paid = 50.0, interestPaid = 0.0),
                loan(LoanType.LEND, pesos) to LoanProgress(total = 9_000.0, paid = 0.0, interestPaid = 0.0),
                loan(LoanType.LEND, account = null) to LoanProgress(total = 80.0, paid = 80.0, interestPaid = 0.0),
            ),
            accounts = listOf(dollars, pesos),
        )

        // then: 30 and 250 borrowed, the pesos one loan worth nothing, and the one paid back no longer open
        open shouldBe OpenLoans(owe = 280.0, oweCount = 2, owed = 0.0, owedCount = 1)
    }

    private fun loan(type: LoanType, account: Account?) = Loan(
        id = LoanId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("Loan"),
        amount = PositiveDouble.unsafe(100.0),
        type = type,
        color = ColorInt(0),
        icon = null,
        account = account?.id,
        note = null,
        dateTime = null,
        orderNum = 0.0,
    )
}
