package com.nivy.planned.list

import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.AccountId
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.domain.usecase.planned.PlanDates
import com.nivy.domain.usecase.planned.PlannedPaymentAmountsUseCase
import com.nivy.domain.usecase.planned.PlannedPaymentDatesUseCase
import com.nivy.ui.testing.runTest
import com.nivy.wallet.ui.previewPlannedPaymentRule
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import org.junit.Test
import java.time.Instant
import java.util.UUID

class PlannedPaymentsViewModelTest {
    // As the repository gives them: the largest amount first.
    private val salary = plan("Salary", 2_100.0, TransactionType.INCOME)
    private val rent = plan("Rent", 750.0)
    private val insurance = plan("Insurance", 486.2)
    private val savings = plan("Savings", 200.0, TransactionType.TRANSFER)
    private val phone = plan("Phone", 18.0)

    private val rules = mockk<PlannedPaymentRuleRepository> {
        coEvery { findAllByOneTime(any()) } returns emptyList()
    }
    private val dates = mockk<PlannedPaymentDatesUseCase>()
    private val viewModel = PlannedPaymentsViewModel(
        currencyRepository = mockk { coEvery { getBaseCurrency() } returns AssetCode.unsafe("EUR") },
        plannedPaymentRuleRepository = rules,
        plannedPaymentAmountsUseCase = PlannedPaymentAmountsUseCase(
            accountRepository = mockk { coEvery { findById(any()) } returns null },
            exchangeUseCase = mockk(),
        ),
        plannedPaymentDatesUseCase = dates,
        categoriesRepository = mockk { coEvery { findAll() } returns emptyList() },
        accountRepository = mockk { coEvery { findAll() } returns emptyList() },
        timeConverter = TestTimeConverter(),
    )

    @Test
    fun `the soonest comes first, an overdue one before it, and one with nothing left to pay last`() {
        // given
        coEvery { rules.findAllByOneTime(oneTime = false) } returns listOf(salary, rent, insurance, phone)
        coEvery { dates.dates(any()) } returns mapOf(
            salary.id to PlanDates(next = at("2026-11-27")),
            insurance.id to PlanDates(next = at("2027-03-12")),
            phone.id to PlanDates(next = at("2026-12-03"), overdueSince = at("2026-11-03")),
        )

        // then
        viewModel.runTest {
            recurringPlannedPayment shouldBe listOf(
                ListedPlan(phone, PlanDates(next = at("2026-12-03"), overdueSince = at("2026-11-03"))),
                ListedPlan(salary, PlanDates(next = at("2026-11-27"))),
                ListedPlan(insurance, PlanDates(next = at("2027-03-12"))),
                ListedPlan(rent, PlanDates()),
            )
        }
    }

    @Test
    fun `on the same day, whatever the time, the largest amount comes first`() {
        // given
        coEvery { rules.findAllByOneTime(oneTime = false) } returns listOf(rent, savings)
        coEvery { dates.dates(any()) } returns mapOf(
            rent.id to PlanDates(next = Instant.parse("2026-12-01T18:00:00Z")),
            savings.id to PlanDates(next = Instant.parse("2026-12-01T09:00:00Z")),
        )

        // then
        viewModel.runTest { recurringPlannedPayment.map { it.rule } shouldBe listOf(rent, savings) }
    }

    @Test
    fun `one-time payments go by their dates too`() {
        // given
        coEvery { rules.findAllByOneTime(oneTime = true) } returns listOf(rent, phone)
        coEvery { dates.dates(any()) } returns mapOf(
            rent.id to PlanDates(next = at("2027-01-20")),
            phone.id to PlanDates(next = at("2026-12-12")),
        )

        // then
        viewModel.runTest { oneTimePlannedPayment.map { it.rule } shouldBe listOf(phone, rent) }
    }

    private fun plan(
        title: String,
        amount: Double,
        type: TransactionType = TransactionType.EXPENSE,
    ): PlannedPaymentRule = previewPlannedPaymentRule(
        account = AccountId(UUID(0, 10)),
        title = title,
        category = null,
        amount = amount,
        startDate = at("2026-01-01"),
        type = type,
        interval = 1 to IntervalType.MONTH,
    )

    // Noon of [date], in UTC.
    private fun at(date: String): Instant = Instant.parse("${date}T12:00:00Z")
}
