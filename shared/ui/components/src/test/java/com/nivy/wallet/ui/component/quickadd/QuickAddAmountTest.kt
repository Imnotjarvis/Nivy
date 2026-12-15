package com.nivy.wallet.ui.component.quickadd

import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Black
import com.nivy.design.system.colors.Palette
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.incomeGreen
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewQuickAdd
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Before
import org.junit.Test
import java.util.Locale
import java.util.UUID

/**
 * A quick add's amount as its tile and its row write it: signed as a transaction's, so that it says
 * whether it's money in or out in minimal colors too, and green only for money in.
 */
class QuickAddAmountTest {
    private val bank = previewAccount("Bank", Palette.Blue3, currency = "EUR", id = UUID(0, 1))
    private val savings = previewAccount("Savings", Palette.Purple1, currency = "EUR", id = UUID(0, 2))
    private val baseData = AppBaseData(
        baseCurrency = "EUR",
        accounts = persistentListOf(bank, savings),
        categories = persistentListOf(),
    )

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `income takes a plus, money out a minus and a transfer no sign`() {
        // given
        val tips = previewQuickAdd("Tips", TransactionType.INCOME, bank, 20.0, null)
        val metro = previewQuickAdd("Metro", TransactionType.EXPENSE, bank, 2.2, null)
        val toSavings = previewQuickAdd("To savings", TransactionType.TRANSFER, bank, 50.0, null, toAccount = savings)

        // when
        val amounts = listOf(tips, metro, toSavings).map { it.signedAmount(baseData) }

        // then
        amounts shouldBe listOf("+20.00 EUR", "-2.20 EUR", "50.00 EUR")
    }

    @Test
    fun `a quick add whose amount is entered each time has none to sign`() {
        // given
        val lunch = previewQuickAdd("Lunch", TransactionType.EXPENSE, bank, null, null)

        // when
        val amount = lunch.signedAmount(baseData)

        // then
        amount shouldBe null
    }

    @Test
    fun `income is green on its background, money out and transfers in the text's color`() {
        for ((background, text) in listOf(White to Black, Black to White)) {
            // when
            val income = amountColor(TransactionType.INCOME, background, text)
            val expense = amountColor(TransactionType.EXPENSE, background, text)
            val transfer = amountColor(TransactionType.TRANSFER, background, text)

            // then
            income shouldBe incomeGreen(background)
            expense shouldBe text
            transfer shouldBe text
        }
    }
}
