package com.nivy.reports

import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.TagId
import com.nivy.design.system.colors.Palette
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDateTime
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

    @Test
    fun `over all time, what the accounts took in and spent tells a balance too`() {
        // given
        val everything = ReportFilter.everything(listOf(Cash, Bank), listOf(Food, Rent), period = AllTime)
        val reports = listOf(
            everything,
            everything.copy(accounts = listOf(Cash)),
            everything.copy(trnTypes = listOf(TransactionType.EXPENSE, TransactionType.INCOME)),
            everything.copy(categories = listOf(Rent, Food)),
        )

        // then
        reports.forEach { report ->
            Totals.forEach { report.totalKind(it, listOf(Food, Rent)) shouldBe AmountKind.Mixed }
        }
    }

    @Test
    fun `a report of another period, or narrowed by more than its accounts, tells none`() {
        // given
        val everything = ReportFilter.everything(listOf(Cash, Bank), listOf(Food, Rent), period = AllTime)
        val reports = listOf(
            everything.copy(period = December),
            everything.copy(trnTypes = listOf(TransactionType.INCOME)),
            everything.copy(categories = listOf(Food)),
            everything.copy(minAmount = 50.0),
            everything.copy(maxAmount = 50.0),
            everything.copy(includeKeywords = listOf("rent")),
            everything.copy(excludeKeywords = listOf("rent")),
            everything.copy(includedTags = listOf(Trip)),
            everything.copy(excludedTags = listOf(Trip)),
        )

        // then
        reports.forEach { report ->
            Totals.forEach { report.totalKind(it, listOf(Food, Rent)) shouldBe it }
        }
    }

    private companion object {
        val Totals = listOf(AmountKind.Income, AmountKind.Spending, AmountKind.Flow)
        val AllTime = TimePeriod.allTime(FixedTimeProvider(LocalDateTime.of(2026, 12, 14, 12, 0)))
        val Trip = TagId(UUID(0, 21))
        val December = TimePeriod(month = Month.fromMonthValue(12), year = 2026)

        val Cash = previewAccount("Cash", color = Palette.Green, currency = "EUR", id = UUID(0, 1))
        val Bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR", id = UUID(0, 2))
        val Food = previewCategory("Food", id = UUID(0, 11))
        val Rent = previewCategory("Rent", id = UUID(0, 12))
    }
}
