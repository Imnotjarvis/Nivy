package com.nivy.domain.usecase.planned

import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.AccountId
import com.nivy.data.model.Income
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TransactionRepository
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

class AutomaticPaymentsUseCaseTest {
    private val ruleRepository = mockk<PlannedPaymentRuleRepository>(relaxed = true)
    private val transactionRepository = mockk<TransactionRepository>(relaxed = true)
    private val dueTransactionsUseCase = mockk<DueTransactionsUseCase>()
    private val appPreferences = mockk<AppPreferences>()
    private val dataObserver = mockk<DataObserver>(relaxed = true)

    // What the preferences hold: the payments taken back.
    private var declined = emptySet<String>()

    private val useCase = AutomaticPaymentsUseCase(
        plannedPaymentRuleRepository = ruleRepository,
        transactionRepository = transactionRepository,
        dueTransactionsUseCase = dueTransactionsUseCase,
        appPreferences = appPreferences,
        dataObserver = dataObserver,
        // 2 October 2026, 10:00, in UTC.
        timeProvider = FixedTimeProvider(LocalDateTime.of(2026, 10, 2, 10, 0)),
        timeConverter = TestTimeConverter(),
        databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
            override suspend fun <R> run(block: suspend () -> R): R = block()
        },
    )

    init {
        coEvery { appPreferences.declinedAutomaticPayments() } answers { declined }
        coEvery { appPreferences.setDeclinedAutomaticPayments(any()) } answers { declined = firstArg() }
        coEvery { dueTransactionsUseCase.pay(any(), any()) } answers {
            firstArg<Transaction>().copy(settled = true, time = secondArg<Instant>())
        }
        coEvery { ruleRepository.findAllAutomatic() } returns listOf(Salary)
        coEvery { ruleRepository.findById(Salary.id) } returns Salary
    }

    @Test
    fun `adds an automatic plan's payments whose day has come, each on its due date`() = runTest {
        // given: one paid, two due by today, one next month
        val paid = income(Salary, due = "2026-08-27T09:00:00Z", settled = true)
        val september = income(Salary, due = "2026-09-27T09:00:00Z")
        val yesterday = income(Salary, due = "2026-10-01T09:00:00Z")
        val next = income(Salary, due = "2026-10-27T09:00:00Z")
        coEvery { transactionRepository.findAllByRecurringRuleId(Salary.id.value) } returns
            listOf(paid, next, yesterday, september)

        // when
        val added = useCase.addDue()

        // then
        added.map { it.due } shouldBe listOf(september, yesterday)
        coVerify { dueTransactionsUseCase.pay(september, at = september.time) }
        coVerify { dueTransactionsUseCase.pay(yesterday, at = yesterday.time) }
        coVerify(exactly = 0) { dueTransactionsUseCase.pay(next, any()) }
        coVerify(exactly = 0) { dueTransactionsUseCase.pay(paid, any()) }
        coVerify { dataObserver.post(DataWriteEvent.TransactionsChanged) }
    }

    @Test
    fun `one due later today is added now, on its day`() = runTest {
        // given: due at 18:00, the app opened at 10:00
        val tonight = income(Salary, due = "2026-10-02T18:00:00Z")
        coEvery { transactionRepository.findAllByRecurringRuleId(Salary.id.value) } returns listOf(tonight)

        // when
        useCase.addDue()

        // then
        coVerify { dueTransactionsUseCase.pay(tonight, at = Instant.parse("2026-10-02T10:00:00Z")) }
    }

    @Test
    fun `with nothing due, nothing is added or announced`() = runTest {
        // given
        coEvery { transactionRepository.findAllByRecurringRuleId(Salary.id.value) } returns
            listOf(income(Salary, due = "2026-10-27T09:00:00Z"))

        // when
        val added = useCase.addDue()

        // then
        added shouldBe emptyList()
        coVerify(exactly = 0) { dataObserver.post(any()) }
    }

    @Test
    fun `taken back, a payment is due again and isn't added again`() = runTest {
        // given
        val yesterday = income(Salary, due = "2026-10-01T09:00:00Z")
        coEvery { transactionRepository.findAllByRecurringRuleId(Salary.id.value) } returns listOf(yesterday)
        val added = useCase.addDue()

        // when
        useCase.undo(added)
        val again = useCase.addDue()

        // then
        coVerify { transactionRepository.save(yesterday) }
        again shouldBe emptyList()
        coVerify(exactly = 1) { dueTransactionsUseCase.pay(yesterday, any()) }
    }

    @Test
    fun `taking back the payment a plan ended with brings the plan back`() = runTest {
        // given: a one-time plan, removed once paid
        val once = Salary.copy(id = PlannedPaymentRuleId(UUID.randomUUID()), interval = null)
        val due = income(once, due = "2026-10-01T09:00:00Z")
        coEvery { ruleRepository.findAllAutomatic() } returns listOf(once)
        coEvery { ruleRepository.findById(once.id) } returns null
        coEvery { transactionRepository.findAllByRecurringRuleId(once.id.value) } returns listOf(due)
        val added = useCase.addDue()

        // when
        useCase.undo(added)

        // then
        coVerify { ruleRepository.save(once) }
        coVerify { transactionRepository.save(due) }
    }

    @Test
    fun `a payment taken back and then paid or skipped by hand is forgotten`() = runTest {
        // given: taken back once, no longer due
        declined = setOf(UUID.randomUUID().toString())
        coEvery { transactionRepository.findAllByRecurringRuleId(Salary.id.value) } returns emptyList()

        // when
        useCase.addDue()

        // then
        declined shouldBe emptySet()
    }

    private fun income(rule: PlannedPaymentRule, due: String, settled: Boolean = false) = Income(
        id = TransactionId(UUID.randomUUID()),
        title = rule.title,
        description = null,
        category = null,
        time = Instant.parse(due),
        settled = settled,
        metadata = TransactionMetadata(
            recurringRuleId = rule.id.value,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        ),
        value = PositiveValue(rule.amount, AssetCode.unsafe("EUR")),
        account = rule.account,
    )

    private companion object {
        val Salary = PlannedPaymentRule(
            id = PlannedPaymentRuleId(UUID.randomUUID()),
            type = TransactionType.INCOME,
            account = AccountId(UUID.randomUUID()),
            toAccount = null,
            amount = PositiveDouble.unsafe(2400.0),
            category = null,
            title = NotBlankTrimmedString.unsafe("Salary"),
            description = null,
            startDate = Instant.parse("2026-01-27T09:00:00Z"),
            interval = PlannedPaymentInterval(PositiveInt.unsafe(1), IntervalType.MONTH),
            endDate = null,
            creditCard = null,
            automatic = true,
        )
    }
}
