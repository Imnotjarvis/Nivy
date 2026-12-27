package com.nivy.domain.usecase.deleting

import com.nivy.base.model.TransactionType
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.Expense
import com.nivy.data.model.LoanRecord
import com.nivy.data.model.LoanRecordId
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Simulation
import com.nivy.data.model.SimulationId
import com.nivy.data.model.SimulationItem
import com.nivy.data.model.Tag
import com.nivy.data.model.TagAssociation
import com.nivy.data.model.TagId
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.SimulationRepository
import com.nivy.data.repository.TagRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import com.nivy.domain.usecase.loan.LoanTransactionsUseCase
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.domain.usecase.planned.DueTransactionsUseCase.Handled
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

class DeleteWithUndoUseCaseTest {
    private val transactionRepository = mockk<TransactionRepository>(relaxUnitFun = true)
    private val tagRepository = mockk<TagRepository> {
        coEvery { findByAssociatedId(any<List<AssociationId>>()) } returns emptyMap()
    }
    private val plannedPaymentRuleRepository = mockk<PlannedPaymentRuleRepository>(relaxUnitFun = true)
    private val dueTransactionsUseCase = mockk<DueTransactionsUseCase>(relaxUnitFun = true)
    private val budgetRepository = mockk<BudgetRepository>(relaxUnitFun = true)
    private val loanRepository = mockk<LoanRepository>(relaxUnitFun = true)
    private val loanTransactionsUseCase = mockk<LoanTransactionsUseCase>(relaxUnitFun = true)
    private val simulationRepository = mockk<SimulationRepository>(relaxUnitFun = true)
    private val accountRepository = mockk<AccountRepository>()
    private val appPreferences = mockk<AppPreferences> {
        coEvery { declinedAutomaticPayments() } returns emptySet()
    }
    private val undoOffers = UndoOffers(mockk(relaxed = true))

    private val useCase = DeleteWithUndoUseCase(
        transactionRepository = transactionRepository,
        tagRepository = tagRepository,
        plannedPaymentRuleRepository = plannedPaymentRuleRepository,
        dueTransactionsUseCase = dueTransactionsUseCase,
        quickAddRepository = mockk(),
        budgetRepository = budgetRepository,
        loanRepository = loanRepository,
        loanTransactionsUseCase = loanTransactionsUseCase,
        simulationRepository = simulationRepository,
        accountRepository = accountRepository,
        accountValueRepository = mockk(),
        appPreferences = appPreferences,
        databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
            override suspend fun <R> run(block: suspend () -> R): R = block()
        },
        undoOffers = undoOffers,
    )

    @Test
    fun `a deleted transaction comes back with its tags`() = runTest {
        // given
        val lunch = expense(settled = true)
        coEvery { transactionRepository.findById(lunch.id) } returns lunch
        coEvery { tagRepository.findByAssociatedId(listOf(AssociationId(lunch.id.value))) } returns
            mapOf(AssociationId(lunch.id.value) to listOf(Work))

        // when
        useCase.transaction(lunch.id)

        // then
        coVerify { transactionRepository.deleteById(lunch.id) }
        undoOffers.current.value?.done shouldBe Undoable.DeletedTransaction(lunch)

        // when
        undo()

        // then
        val tags = listOf(TagAssociation(Work.id, AssociationId(lunch.id.value)))
        coVerify { dueTransactionsUseCase.takeBack(listOf(Handled(lunch, rule = null, tags = tags))) }
    }

    @Test
    fun `a due payment is deleted as Skip does, and an automatic one still adds itself once back`() = runTest {
        // given
        val rule = rule().copy(automatic = true)
        val due = expense(settled = false, rule = rule.id)
        coEvery { transactionRepository.findById(due.id) } returns due
        coEvery { dueTransactionsUseCase.delete(listOf(due)) } returns listOf(Handled(due, rule))

        // when
        useCase.transaction(due.id)

        // then
        undoOffers.current.value?.done shouldBe Undoable.DeletedTransaction(due)

        // when
        undo()

        // then
        coVerify { dueTransactionsUseCase.takeBack(listOf(Handled(due, rule, addsItself = true))) }
    }

    @Test
    fun `a transaction already gone offers nothing`() = runTest {
        // given
        val gone = expense(settled = true)
        coEvery { transactionRepository.findById(gone.id) } returns null

        // when
        useCase.transaction(gone.id)

        // then
        undoOffers.current.value.shouldBeNull()
    }

    @Test
    fun `a deleted planned payment comes back with what it had still to pay, and only that`() = runTest {
        // given: one payment paid, one due
        val rule = rule()
        val paid = expense(settled = true, rule = rule.id)
        val due = expense(settled = false, rule = rule.id)
        coEvery { plannedPaymentRuleRepository.findById(rule.id) } returns rule
        coEvery { transactionRepository.findAllByRecurringRuleId(rule.id.value) } returns listOf(paid, due)
        coEvery { accountRepository.findById(Bank) } returns mockk<Account> { every { asset } returns Eur }

        // when
        useCase.plannedPayment(rule.id)

        // then
        coVerify { plannedPaymentRuleRepository.deleteById(rule.id) }
        coVerify { transactionRepository.deletedByRecurringRuleIdAndNoDateTime(rule.id.value) }
        undoOffers.current.value?.done shouldBe Undoable.DeletedPlannedPayment(rule, Eur)

        // when
        undo()

        // then
        coVerifyOrder {
            plannedPaymentRuleRepository.save(rule)
            dueTransactionsUseCase.takeBack(listOf(Handled(due, rule)))
        }
    }

    @Test
    fun `an automatic payment not added yet still adds itself once back, and one taken back doesn't`() = runTest {
        // given: two due payments of an automatic plan, the first one taken back by hand before
        val rule = rule().copy(automatic = true)
        val takenBack = expense(settled = false, rule = rule.id)
        val waiting = expense(settled = false, rule = rule.id)
        coEvery { plannedPaymentRuleRepository.findById(rule.id) } returns rule
        coEvery { transactionRepository.findAllByRecurringRuleId(rule.id.value) } returns listOf(takenBack, waiting)
        coEvery { accountRepository.findById(Bank) } returns mockk<Account> { every { asset } returns Eur }
        coEvery { appPreferences.declinedAutomaticPayments() } returns setOf(takenBack.id.value.toString())

        // when
        useCase.plannedPayment(rule.id)
        undo()

        // then
        coVerify {
            dueTransactionsUseCase.takeBack(
                listOf(Handled(takenBack, rule, addsItself = false), Handled(waiting, rule, addsItself = true))
            )
        }
    }

    @Test
    fun `a loan's deleted payment comes back with the transaction it added`() = runTest {
        // given
        val record = mockk<LoanRecord> { every { id } returns LoanRecordId(UUID.randomUUID()) }
        val added = expense(settled = true)
        coEvery { loanRepository.findRecordById(record.id) } returns record
        coEvery { transactionRepository.findLoanRecordTransaction(record.id.value) } returns added

        // when
        useCase.loanPayment(record.id, Eur, AmountKind.Spending)

        // then
        coVerify { loanTransactionsUseCase.deleteRecord(record.id) }

        // when
        undo()

        // then
        coVerify { loanRepository.saveRecord(record) }
        coVerify { dueTransactionsUseCase.takeBack(listOf(Handled(added, rule = null))) }
    }

    @Test
    fun `a deleted budget comes back as it was last changed`() = runTest {
        // given
        val food = Budget(
            id = BudgetId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Food"),
            amount = PositiveDouble.unsafe(400.0),
            categories = emptyList(),
            accounts = emptyList(),
            orderNum = 0.0,
        )
        coEvery { budgetRepository.findAll() } returnsMany listOf(listOf(food), emptyList())

        // when: Delete is tapped twice
        useCase.budget(food.id)
        useCase.budget(food.id)

        // then
        coVerify(exactly = 1) { budgetRepository.deleteById(food.id) }
        undoOffers.current.value?.done shouldBe Undoable.DeletedBudget(food)

        // when
        undo()

        // then
        coVerify { budgetRepository.save(food) }
    }

    @Test
    fun `a deleted simulation comes back with its items`() = runTest {
        // given
        val car = Simulation(
            id = SimulationId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Car"),
            currency = Eur,
            orderNum = 0.0,
        )
        val loan = mockk<SimulationItem>()
        coEvery { simulationRepository.findAll() } returnsMany listOf(listOf(car), emptyList())
        coEvery { simulationRepository.findItems(car.id) } returnsMany listOf(listOf(loan), emptyList())

        // when: Delete is tapped twice
        useCase.simulation(car)
        useCase.simulation(car)

        // then
        coVerify(exactly = 1) { simulationRepository.deleteById(car.id) }

        // when
        undo()

        // then
        coVerifyOrder {
            simulationRepository.save(car)
            simulationRepository.saveItem(loan)
        }
    }

    private fun rule() = PlannedPaymentRule(
        id = PlannedPaymentRuleId(UUID.randomUUID()),
        type = TransactionType.EXPENSE,
        account = Bank,
        toAccount = null,
        amount = PositiveDouble.unsafe(650.0),
        category = null,
        title = null,
        description = null,
        startDate = Day,
        interval = null,
        endDate = null,
        creditCard = null,
    )

    private suspend fun undo() = undoOffers.accept(undoOffers.current.value!!)

    private fun expense(settled: Boolean, rule: PlannedPaymentRuleId? = null) = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Day,
        settled = settled,
        metadata = TransactionMetadata(
            recurringRuleId = rule?.value,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        ),
        value = PositiveValue(PositiveDouble.unsafe(12.5), Eur),
        account = Bank,
    )

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Bank = AccountId(UUID.randomUUID())
        val Day: Instant = Instant.parse("2026-10-01T09:00:00Z")
        val Work = Tag(TagId(UUID.randomUUID()), NotBlankTrimmedString.unsafe("Work"), creationTimestamp = Day)
    }
}
