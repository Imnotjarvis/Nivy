package com.nivy.domain.usecase.planned

import arrow.core.Some
import com.nivy.base.model.AccountType
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Expense
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Tag
import com.nivy.data.model.TagAssociation
import com.nivy.data.model.TagId
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TagRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.DueTransactionsUseCase.Handled
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

class DueTransactionsUseCaseTest {
    // What the database holds: what the tests make, until it's paid or skipped.
    private val stored = mutableMapOf<TransactionId, Transaction>()
    private val transactionRepository = mockk<TransactionRepository>(relaxed = true) {
        coEvery { findByIds(any()) } answers { firstArg<List<TransactionId>>().mapNotNull(stored::get) }
        coEvery { save(any()) } answers { stored[firstArg<Transaction>().id] = firstArg() }
        // An id is a value class: a mock is handed its UUID.
        coEvery { deleteById(any()) } answers { stored -= TransactionId(firstArg()) }
    }
    private val plannedPaymentRuleRepository = mockk<PlannedPaymentRuleRepository>(relaxed = true)
    private val tagRepository = mockk<TagRepository>(relaxUnitFun = true) {
        coEvery { findByAssociatedId(any<List<AssociationId>>()) } returns emptyMap()
    }
    private val currencyRepository = mockk<CurrencyRepository>()
    private val accountRepository = mockk<AccountRepository>()
    private val plannedPaymentsGenerator = mockk<PlannedPaymentsGenerator> {
        coEvery { topUp(any(), any()) } returns emptyList()
    }
    private val creditCardChargeUseCase = mockk<CreditCardChargeUseCase> {
        coEvery { dated(any()) } answers { firstArg() }
    }
    private val countedDueUseCase = mockk<CountedDueUseCase>()

    // The day's rate from euros to dollars: 1.25.
    private val exchangeUseCase = mockk<ExchangeUseCase> {
        coEvery { convert(any(), AssetCode.unsafe("USD")) } answers {
            val amount = firstArg<PositiveValue>().amount.value * 1.25
            Some(PositiveValue(PositiveDouble.unsafe(amount), AssetCode.unsafe("USD")))
        }
    }

    // The database transaction's block runs as it is; inTransaction says when.
    private var inTransaction = false
    private val databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R {
            inTransaction = true
            return try {
                block()
            } finally {
                inTransaction = false
            }
        }
    }

    // What the preferences hold: the automatic payments taken back.
    private var declined = emptySet<String>()
    private val appPreferences = mockk<AppPreferences> {
        coEvery { declinedAutomaticPayments() } answers { declined }
        coEvery { setDeclinedAutomaticPayments(any()) } answers { declined = firstArg() }
    }
    private val undoOffers = UndoOffers(mockk(relaxed = true))

    private val useCase = DueTransactionsUseCase(
        transactionRepository = transactionRepository,
        plannedPaymentRuleRepository = plannedPaymentRuleRepository,
        tagRepository = tagRepository,
        currencyRepository = currencyRepository,
        accountRepository = accountRepository,
        plannedPaymentsGenerator = plannedPaymentsGenerator,
        creditCardChargeUseCase = creditCardChargeUseCase,
        countedDueUseCase = countedDueUseCase,
        exchangeUseCase = exchangeUseCase,
        appPreferences = appPreferences,
        // 2 October 2026, 10:00, in UTC.
        timeProvider = FixedTimeProvider(LocalDateTime.of(2026, 10, 2, 10, 0)),
        timeConverter = TestTimeConverter(),
        databaseTransaction = databaseTransaction,
        undoOffers = undoOffers,
    )

    init {
        coEvery { plannedPaymentRuleRepository.findById(OneTimeRule.id) } returns OneTimeRule
        coEvery { plannedPaymentRuleRepository.findById(MonthlyRule.id) } returns MonthlyRule
        coEvery { plannedPaymentRuleRepository.findById(AutomaticRule.id) } returns AutomaticRule
    }

    @Test
    fun `paid late, it's settled on its due day, paid for it`() = runTest {
        // given: due yesterday
        val due = expense(rule = MonthlyRule.id, settled = false)

        // when
        val paid = useCase.pay(due)

        // then
        val saved = slot<Transaction>()
        coVerify { transactionRepository.save(capture(saved)) }
        val expense = saved.captured.shouldBeInstanceOf<Expense>()
        expense.settled shouldBe true
        expense.time shouldBe DueTime
        expense.metadata.paidForDateTime shouldBe DueTime
        paid shouldBe expense
    }

    @Test
    fun `a planned payment left out of the statistics is paid left out, as the same one settled`() = runTest {
        // given
        val due = expense(rule = MonthlyRule.id, settled = false).let {
            it.copy(metadata = it.metadata.copy(leftOut = true))
        }

        // when
        val paid = useCase.pay(due)

        // then
        paid?.settled shouldBe true
        paid?.metadata?.leftOut shouldBe true
    }

    @Test
    fun `paid before its day, it's settled now, paid for its due time`() = runTest {
        // given: due in three weeks
        val later = Instant.parse("2026-10-23T09:00:00Z")
        val due = expense(rule = MonthlyRule.id, settled = false, time = later)

        // when
        val paid = useCase.pay(due)

        // then
        paid?.settled shouldBe true
        paid?.time shouldBe Now
        paid?.metadata?.paidForDateTime shouldBe later
    }

    @Test
    fun `paying offers to take it back, on the day it counts on`() = runTest {
        // when
        val paid = useCase.pay(expense(rule = MonthlyRule.id, settled = false))

        // then
        undoOffers.current.value?.done shouldBe Undoable.Paid(paid!!)
    }

    @Test
    fun `a payment taken back is due again, and the occurrence planned after it goes`() = runTest {
        // given
        val due = expense(rule = MonthlyRule.id, settled = false)
        val next = expense(rule = MonthlyRule.id, settled = false, time = Instant.parse("2032-10-01T09:00:00Z"))
        coEvery { plannedPaymentsGenerator.topUp(MonthlyRule, any()) } returns listOf(next)
        useCase.pay(due)
        coEvery { plannedPaymentRuleRepository.findById(MonthlyRule.id) } returns
            MonthlyRule.copy(plannedUntil = next.time)

        // when
        undo()

        // then
        coVerify { transactionRepository.saveMany(listOf(due)) }
        coVerify(exactly = 1) { transactionRepository.deleteById(any()) }
        coVerify { transactionRepository.deleteById(next.id) }
        // To plan that one again.
        coVerify(exactly = 1) { plannedPaymentRuleRepository.save(MonthlyRule) }
        declined shouldBe emptySet()
    }

    @Test
    fun `taking back the payment a plan ended with brings the plan back`() = runTest {
        // given: a one-time plan, removed once paid
        val due = expense(rule = OneTimeRule.id, settled = false)
        useCase.pay(due)
        coEvery { plannedPaymentRuleRepository.findById(OneTimeRule.id) } returns null

        // when
        undo()

        // then
        coVerify { plannedPaymentRuleRepository.save(OneTimeRule) }
        coVerify { transactionRepository.saveMany(listOf(due)) }
    }

    @Test
    fun `skipping offers to bring the payments back, with their tags`() = runTest {
        // given: two skipped at once, the first tagged
        val rent = expense(rule = MonthlyRule.id, settled = false)
        val phone = expense(rule = MonthlyRule.id, settled = false)
        val rentId = AssociationId(rent.id.value)
        coEvery { tagRepository.findByAssociatedId(listOf(rentId, AssociationId(phone.id.value))) } returns
            mapOf(rentId to listOf(Home))

        // when
        useCase.skip(listOf(rent, phone))

        // then
        undoOffers.current.value?.done shouldBe Undoable.Skipped(listOf(rent, phone))

        // when
        undo()

        // then
        coVerify { transactionRepository.saveMany(listOf(rent, phone)) }
        coVerify { tagRepository.associateMany(listOf(TagAssociation(Home.id, rentId))) }
    }

    @Test
    fun `a second tap on Skip does nothing, and Undo still brings back all of it`() = runTest {
        // given: a tagged one-time payment, tapped twice before the page shows it gone
        val rent = expense(rule = OneTimeRule.id, settled = false)
        val rentId = AssociationId(rent.id.value)
        coEvery { tagRepository.findByAssociatedId(listOf(rentId)) } returnsMany
            listOf(mapOf(rentId to listOf(Home)), emptyMap())
        useCase.skip(listOf(rent))
        coEvery { plannedPaymentRuleRepository.findById(OneTimeRule.id) } returns null

        // when
        useCase.skip(listOf(rent))
        undo()

        // then
        coVerify(exactly = 1) { transactionRepository.deleteById(rent.id) }
        coVerify { plannedPaymentRuleRepository.save(OneTimeRule) }
        coVerify { tagRepository.associateMany(listOf(TagAssociation(Home.id, rentId))) }
    }

    @Test
    fun `a second tap on Pay does nothing, and Undo still brings back the plan`() = runTest {
        // given
        val rent = expense(rule = OneTimeRule.id, settled = false)
        useCase.pay(rent)
        coEvery { plannedPaymentRuleRepository.findById(OneTimeRule.id) } returns null

        // when
        val again = useCase.pay(rent)
        undo()

        // then
        again shouldBe null
        coVerify(exactly = 1) { transactionRepository.save(any()) }
        coVerify { plannedPaymentRuleRepository.save(OneTimeRule) }
    }

    @Test
    fun `several payments of a rule skipped at once, those planned next come after all of them`() = runTest {
        // given
        val october = expense(rule = MonthlyRule.id, settled = false)
        val november = expense(rule = MonthlyRule.id, settled = false, time = Instant.parse("2026-11-01T09:00:00Z"))

        // when: the later one first
        useCase.skip(listOf(november, october))

        // then
        coVerify(exactly = 2) { plannedPaymentsGenerator.topUp(MonthlyRule, handledUpTo = november.time) }
    }

    @Test
    fun `taking back is one database transaction`() = runTest {
        // given
        useCase.skip(listOf(expense(rule = OneTimeRule.id, settled = false)))
        coEvery { plannedPaymentRuleRepository.findById(OneTimeRule.id) } returns null
        val writes = mutableListOf<Boolean>()
        coEvery { plannedPaymentRuleRepository.save(any()) } answers { writes += inTransaction }
        coEvery { transactionRepository.saveMany(any()) } answers { writes += inTransaction }
        coEvery { tagRepository.associateMany(any()) } answers { writes += inTransaction }

        // when
        undo()

        // then
        writes shouldBe listOf(true, true, true)
    }

    @Test
    fun `an automatic payment whose day has come, taken back, waits for a tap`() = runTest {
        // given: one due yesterday, one later today and one in three weeks
        val yesterday = expense(rule = AutomaticRule.id, settled = false)
        val tonight = expense(rule = AutomaticRule.id, settled = false, time = Instant.parse("2026-10-02T18:00:00Z"))
        val later = expense(rule = AutomaticRule.id, settled = false, time = Instant.parse("2026-10-23T09:00:00Z"))
        useCase.skip(listOf(yesterday, tonight, later))

        // when
        undo()

        // then: the later one still adds itself on its day
        declined shouldBe setOf(yesterday.id.value.toString(), tonight.id.value.toString())
    }

    @Test
    fun `an automatic payment deleted before the app added it adds itself still, once back`() = runTest {
        // when: one due yesterday, deleted and taken back
        val yesterday = expense(rule = AutomaticRule.id, settled = false)
        useCase.takeBack(listOf(Handled(yesterday, AutomaticRule, addsItself = true)))

        // then
        coVerify { transactionRepository.saveMany(listOf(yesterday)) }
        declined shouldBe emptySet()
    }

    @Test
    fun `with nothing to skip, nothing is offered`() = runTest {
        // when
        useCase.skip(listOf(expense(rule = MonthlyRule.id, settled = true)))

        // then
        undoOffers.current.value shouldBe null
    }

    @Test
    fun `paying saves the payment and the rule's next occurrences in one database transaction`() = runTest {
        // given
        val writes = mutableListOf<Boolean>()
        coEvery { transactionRepository.save(any()) } answers { writes += inTransaction }
        coEvery { plannedPaymentsGenerator.topUp(MonthlyRule, any()) } answers {
            writes += inTransaction
            emptyList()
        }

        // when
        useCase.pay(expense(rule = MonthlyRule.id, settled = false))

        // then
        writes shouldBe listOf(true, true)
    }

    @Test
    fun `skipping deletes the payments and a one-time rule in one database transaction`() = runTest {
        // given
        val writes = mutableListOf<Boolean>()
        coEvery { transactionRepository.deleteById(any()) } answers { writes += inTransaction }
        coEvery { plannedPaymentRuleRepository.deleteById(OneTimeRule.id) } answers { writes += inTransaction }

        // when
        useCase.skip(
            listOf(expense(rule = MonthlyRule.id, settled = false), expense(rule = OneTimeRule.id, settled = false))
        )

        // then
        writes shouldBe listOf(true, true, true)
    }

    @Test
    fun `paying a one-time rule's transaction deletes the rule`() = runTest {
        // when
        useCase.pay(expense(rule = OneTimeRule.id, settled = false))

        // then
        coVerify { plannedPaymentRuleRepository.deleteById(OneTimeRule.id) }
    }

    @Test
    fun `paying keeps a recurring rule`() = runTest {
        // when
        useCase.pay(expense(rule = MonthlyRule.id, settled = false))

        // then: it gets more occurrences instead
        coVerify(exactly = 0) { plannedPaymentRuleRepository.deleteById(any()) }
        coVerify { plannedPaymentsGenerator.topUp(MonthlyRule, handledUpTo = DueTime) }
    }

    @Test
    fun `a settled transaction can't be paid again`() = runTest {
        // when
        val paid = useCase.pay(expense(rule = MonthlyRule.id, settled = true))

        // then
        paid shouldBe null
        coVerify(exactly = 0) { transactionRepository.save(any()) }
    }

    @Test
    fun `skipping deletes only the due transactions`() = runTest {
        // given
        val due = expense(rule = OneTimeRule.id, settled = false)
        val settled = expense(rule = MonthlyRule.id, settled = true)

        // when
        useCase.skip(listOf(due, settled))

        // then
        coVerify { transactionRepository.deleteById(due.id) }
        coVerify(exactly = 0) { transactionRepository.deleteById(settled.id) }
        coVerify { plannedPaymentRuleRepository.deleteById(OneTimeRule.id) }
    }

    @Test
    fun `a transfer between currencies is paid at the day's rate`() = runTest {
        // given: planned at 1.10, paid when the rate is 1.25
        val due = Transfer(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = DueTime,
            settled = false,
            metadata = expense(rule = MonthlyRule.id, settled = false).metadata,
            fromAccount = Account,
            fromValue = PositiveValue(PositiveDouble.unsafe(100.0), AssetCode.unsafe("EUR")),
            toAccount = AccountId(UUID.randomUUID()),
            toValue = PositiveValue(PositiveDouble.unsafe(110.0), Usd),
        ).also { stored[it.id] = it }

        // when
        val paid = useCase.pay(due)

        // then
        paid.shouldBeInstanceOf<Transfer>().toValue shouldBe PositiveValue(PositiveDouble.unsafe(125.0), Usd)
        paid.fromValue shouldBe due.fromValue
    }

    @Test
    fun `the due balance is what they move the accounts in the balance by`() = runTest {
        // given
        val due = expense(rule = MonthlyRule.id, settled = false)
        coEvery { currencyRepository.getBaseCurrency() } returns Usd
        coEvery { accountRepository.findAll() } returns listOf(account(Account), account(Savings, inBalance = false))
        val startOfToday = Instant.parse("2026-10-02T00:00:00Z")
        coEvery { countedDueUseCase.balanceMovesBy(Now, DueTime, startOfToday, setOf(Account), any()) } returns
            listOf(DueMove(due, DueTime, -50.0), DueMove(due, Now, 8.0))

        // when
        val balance = useCase.dueBalance(monthStart = DueTime, to = Now)

        // then
        balance shouldBe -42.0
    }

    private fun account(id: AccountId, inBalance: Boolean = true) = Account(
        id = id,
        name = NotBlankTrimmedString.unsafe("Account"),
        asset = Usd,
        color = ColorInt(0),
        icon = null,
        includeInBalance = inBalance,
        type = AccountType.BANK,
        archived = false,
        orderNum = 0.0,
    )

    private suspend fun undo() = undoOffers.accept(undoOffers.current.value!!)

    private fun expense(
        rule: PlannedPaymentRuleId,
        settled: Boolean,
        time: Instant = DueTime,
    ): Expense = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = time,
        settled = settled,
        metadata = TransactionMetadata(
            recurringRuleId = rule.value,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        ),
        value = PositiveValue(PositiveDouble.unsafe(42.0), Usd),
        account = Account,
    ).also { stored[it.id] = it }

    private companion object {
        val Usd = AssetCode.unsafe("USD")
        val Account = AccountId(UUID.randomUUID())
        val Savings = AccountId(UUID.randomUUID())
        val DueTime: Instant = Instant.parse("2026-10-01T09:00:00Z")
        val Now: Instant = Instant.parse("2026-10-02T10:00:00Z")
        val OneTimeRule = rule(interval = null)
        val MonthlyRule = rule(
            interval = PlannedPaymentInterval(PositiveInt.unsafe(1), IntervalType.MONTH)
        )
        val AutomaticRule = MonthlyRule.copy(id = PlannedPaymentRuleId(UUID.randomUUID()), automatic = true)
        val Home = Tag(
            id = TagId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Home"),
            creationTimestamp = DueTime,
        )

        fun rule(interval: PlannedPaymentInterval?) = PlannedPaymentRule(
            id = PlannedPaymentRuleId(UUID.randomUUID()),
            type = TransactionType.EXPENSE,
            account = Account,
            toAccount = null,
            amount = PositiveDouble.unsafe(42.0),
            category = null,
            title = null,
            description = null,
            startDate = DueTime,
            interval = interval,
            endDate = null,
            creditCard = null,
        )
    }
}
