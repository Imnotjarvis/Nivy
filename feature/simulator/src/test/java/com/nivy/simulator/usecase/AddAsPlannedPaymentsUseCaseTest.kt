package com.nivy.simulator.usecase

import com.nivy.base.model.TransactionType
import com.nivy.base.resource.TestResourceProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.AccountId
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.SimulationRepository
import com.nivy.domain.usecase.planned.PlannedPaymentsGenerator
import com.nivy.simulator.SimulatorSample
import com.nivy.ui.R
import io.kotest.matchers.shouldBe
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.UUID

class AddAsPlannedPaymentsUseCaseTest {
    private val ruleRepository = mockk<PlannedPaymentRuleRepository>(relaxed = true)
    private val generator = mockk<PlannedPaymentsGenerator>(relaxed = true)
    private val simulationRepository = mockk<SimulationRepository>(relaxed = true)

    private val useCase = AddAsPlannedPaymentsUseCase(
        plannedPaymentRuleRepository = ruleRepository,
        plannedPaymentsGenerator = generator,
        simulationRepository = simulationRepository,
        databaseTransaction = FakeDatabaseTransaction(),
        resourceProvider = TestResourceProvider().apply {
            putString(R.string.simulator_plan_down_payment, "%1\$s, down payment")
            putString(R.string.simulator_plan_start_costs, "%1\$s, costs at the start")
            putString(R.string.simulator_plan_final_payment, "%1\$s, final payment")
        },
        timeConverter = TestTimeConverter(),
    )

    private val account = AccountId(UUID(7L, 7L))

    @Test
    fun `the first car's items switched on become planned payments, at noon on each month's first day`() {
        // when
        val rules = useCase.plan(SimulatorSample.Items, account, factor = 1.0, startDayOfMonth = 1)

        // then: the down payment with the costs, the payments, the insurance and the fuel; the tyres are off
        rules.map { it.schedule() } shouldBe listOf(
            Schedule("Car loan, down payment", 5_216.0, "2027-03-01T12:00:00Z", null, null),
            Schedule("Car loan", 218.47, "2027-04-01T12:00:00Z", "1 MONTH", "2032-03-01T12:00:00Z"),
            Schedule("Car insurance", 480.0, "2027-03-01T12:00:00Z", "1 YEAR", null),
            Schedule("Fuel", 60.0, "2027-03-01T12:00:00Z", "1 MONTH", null),
        )
        rules.map { it.type }.distinct() shouldBe listOf(TransactionType.EXPENSE)
        rules.map { it.account }.distinct() shouldBe listOf(account)
    }

    @Test
    fun `a final payment comes a month after the last, and a later start day moves every day`() {
        // given a loan of 11,000 in 35 payments, with a final payment and no down payment
        val loan = SimulatorSample.Loan.copy(
            price = PositiveDouble.unsafe(11_000.0),
            downPayment = NonNegativeDouble.unsafe(0.0),
            payments = PositiveInt.unsafe(35),
            finalPayment = NonNegativeDouble.unsafe(6_500.0),
        )
        val items = listOf(SimulatorSample.Items.first().copy(kind = loan))

        // when months start on the 31st
        val rules = useCase.plan(items, account, factor = 1.0, startDayOfMonth = 31)

        // then: February's is on the 28th, and the costs at the start keep their own title
        rules.map { it.schedule() } shouldBe listOf(
            Schedule("Car loan, costs at the start", 316.0, "2027-03-31T12:00:00Z", null, null),
            Schedule("Car loan", 180.73, "2027-04-30T12:00:00Z", "1 MONTH", "2030-02-28T12:00:00Z"),
            Schedule("Car loan, final payment", 6_500.0, "2030-03-31T12:00:00Z", null, null),
        )
    }

    @Test
    fun `amounts come in the account's currency, to the cent`() {
        val rules = useCase.plan(SimulatorSample.Items.drop(2), account, factor = 1.1, startDayOfMonth = 1)

        // 60.00 of fuel at 1.1
        rules.single().amount.value shouldBe 66.0
    }

    @Test
    fun `adding saves each rule and plans its payments, then switches the items off`() = runTest {
        // given
        val rules = useCase.plan(SimulatorSample.Items, account, factor = 1.0, startDayOfMonth = 1)

        // when
        useCase.add(rules, SimulatorSample.Items)

        // then
        coVerifyOrder {
            rules.forEach { rule ->
                ruleRepository.save(rule)
                generator.generate(rule, previous = null)
            }
        }
        SimulatorSample.Items.filter { it.on }.forEach { item ->
            coVerify { simulationRepository.saveItem(item.copy(on = false)) }
        }
        coVerify(exactly = 0) {
            simulationRepository.saveItem(match<SimulationItem> { it.title.value == "Winter tyres" })
        }
    }

    // A rule's title, amount, start, interval and end, to compare.
    private data class Schedule(
        val title: String,
        val amount: Double,
        val start: String,
        val every: String?,
        val end: String?,
    )

    private fun PlannedPaymentRule.schedule() = Schedule(
        title = title?.value.orEmpty(),
        amount = amount.value,
        start = startDate.toString(),
        every = interval?.let { "${it.n.value} ${it.type.name}" },
        end = endDate?.toString(),
    )

    /** The fake has no transactions; the block simply runs. */
    private class FakeDatabaseTransaction : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R = block()
    }
}
