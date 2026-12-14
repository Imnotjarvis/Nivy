package com.nivy.reports

import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Palette
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.util.UUID

class ReportFilterTest {
    @Test
    fun `a new filter starts from every type, account and category in its period, so it applies at once`() {
        // given
        val accounts = listOf(Cash, Bank)
        val categories = listOf(Food, Rent)

        // when
        val filter = ReportFilter.everything(accounts = accounts, categories = categories, period = December)

        // then
        filter.trnTypes shouldBe listOf(TransactionType.INCOME, TransactionType.EXPENSE, TransactionType.TRANSFER)
        filter.accounts shouldBe accounts
        filter.categories shouldBe categories
        filter.period shouldBe December
        filter.minAmount shouldBe null
        filter.maxAmount shouldBe null
        filter.includeKeywords shouldBe emptyList()
        filter.excludeKeywords shouldBe emptyList()
        filter.includedTags shouldBe emptyList()
        filter.excludedTags shouldBe emptyList()
        filter.validate() shouldBe true
    }

    @Test
    fun `without an account to choose, a new filter can't apply`() {
        // when
        val filter = ReportFilter.everything(accounts = emptyList(), categories = listOf(Food), period = December)

        // then
        filter.validate() shouldBe false
    }

    private companion object {
        val December = TimePeriod(month = Month.fromMonthValue(12), year = 2026)

        val Cash = previewAccount("Cash", color = Palette.Green, currency = "EUR", id = UUID(0, 1))
        val Bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR", id = UUID(0, 2))
        val Food = previewCategory("Food", id = UUID(0, 11))
        val Rent = previewCategory("Rent", id = UUID(0, 12))
    }
}
