package com.nivy.domain.usecase.planned

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType.EXPENSE
import com.nivy.base.time.TimeProvider
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.fake.FakePlannedPaymentDao
import com.nivy.data.model.Account
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.Transaction
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.mapper.PlannedPaymentRuleMapper
import com.nivy.domain.UndoOffers
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.HomeNumbers.Companion.Today
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import io.mockk.coEvery
import io.mockk.mockk
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

/**
 * Plans on November 15, 2026, with their payments, paid, skipped, moved and changed as the app does it:
 * the real repositories and use cases over in-memory DAOs.
 */
abstract class PlanTest {
    /** The phone's time zone. */
    protected var zone: ZoneId = ZoneOffset.UTC
    private val phone = object : TimeProvider by Today {
        override fun getZoneId(): ZoneId = zone
    }

    private val home = HomeNumbers()
    private val databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R = block()
    }
    private val rulesDao = FakePlannedPaymentDao()
    private val rules = PlannedPaymentRuleRepository(
        plannedPaymentRuleDao = rulesDao,
        writePlannedPaymentRuleDao = rulesDao,
        mapper = PlannedPaymentRuleMapper(),
        dispatchersProvider = TestDispatchersProvider,
    )
    private val generator = PlannedPaymentsGenerator(
        transactionRepository = home.transactions,
        accountRepository = home.accounts,
        plannedPaymentRuleRepository = rules,
        exchangeUseCase = home.exchange,
        timeProvider = phone,
        databaseTransaction = databaseTransaction,
        tagRepository = home.tags,
    )
    private val undoOffers = UndoOffers(mockk(relaxed = true))
    private var declined = emptySet<String>()
    private val preferences = mockk<AppPreferences> {
        coEvery { declinedAutomaticPayments() } answers { declined }
        coEvery { setDeclinedAutomaticPayments(any()) } answers { declined = firstArg() }
    }
    private val due = DueTransactionsUseCase(
        transactionRepository = home.transactions,
        plannedPaymentRuleRepository = rules,
        tagRepository = home.tags,
        currencyRepository = mockk(),
        accountRepository = home.accounts,
        plannedPaymentsGenerator = generator,
        creditCardChargeUseCase = mockk<CreditCardChargeUseCase> { coEvery { dated(any()) } answers { firstArg() } },
        countedDueUseCase = home.countedDue,
        exchangeUseCase = home.exchange,
        appPreferences = preferences,
        timeProvider = phone,
        timeConverter = HomeNumbers.timeConverter,
        databaseTransaction = databaseTransaction,
        undoOffers = undoOffers,
    )
    private val automaticPayments = AutomaticPaymentsUseCase(
        plannedPaymentRuleRepository = rules,
        transactionRepository = home.transactions,
        dueTransactionsUseCase = due,
        appPreferences = preferences,
        dataObserver = mockk(relaxed = true),
        timeProvider = phone,
        timeConverter = HomeNumbers.timeConverter,
        undoOffers = undoOffers,
    )
    private val deleteWithUndo = DeleteWithUndoUseCase(
        transactionRepository = home.transactions,
        tagRepository = home.tags,
        plannedPaymentRuleRepository = rules,
        dueTransactionsUseCase = due,
        quickAddRepository = mockk(),
        budgetRepository = mockk(),
        loanRepository = mockk(),
        loanTransactionsUseCase = mockk(),
        simulationRepository = mockk(),
        accountRepository = home.accounts,
        accountValueRepository = mockk(),
        appPreferences = preferences,
        databaseTransaction = databaseTransaction,
        undoOffers = undoOffers,
    )
    private val dates = PlannedPaymentDatesUseCase(home.transactions, phone, TestDispatchersProvider)

    protected suspend fun account(name: String, currency: String = HomeNumbers.Euros): Account =
        home.account(name, currency)

    /** Changes the [account]'s currency, as its dialog does; its transactions keep their amounts. */
    protected suspend fun correctCurrency(account: Account, currency: String) =
        home.accounts.save(account.copy(asset = AssetCode.unsafe(currency)))

    /** What one euro buys of [currency] from now on. */
    protected suspend fun rate(currency: String, perEuro: Double) = home.rate(currency, perEuro)

    /** A new plan with its payments, as its editor saves it: every [n] of [every], or once without it. */
    protected suspend fun plan(
        from: String,
        to: String?,
        every: IntervalType? = IntervalType.MONTH,
        n: Int = 1,
        hour: Int = 12,
    ): PlannedPaymentRule {
        val plan = PlannedPaymentRule(
            id = PlannedPaymentRuleId(UUID.randomUUID()),
            type = EXPENSE,
            account = home.account("Bank").id,
            toAccount = null,
            amount = PositiveDouble.unsafe(20.0),
            category = null,
            title = null,
            description = null,
            startDate = at(from, hour),
            interval = every?.let { PlannedPaymentInterval(PositiveInt.unsafe(n), it) },
            endDate = to?.let(::at),
            creditCard = null,
        )
        rules.save(plan)
        lastSaved = generator.generate(plan, previous = null)
        return plan
    }

    // What the editor remembers of its last save.
    private var lastSaved: PlannedPaymentRule? = null

    /** Saves the plan changed by [change], as its editor does at each change. */
    protected suspend fun PlannedPaymentRule.edited(change: PlannedPaymentRule.() -> PlannedPaymentRule = { this }) =
        change().also { changed ->
            val previous = rules.findById(id) ?: lastSaved
            rules.save(changed.copy(plannedUntil = previous?.plannedUntil))
            lastSaved = generator.generate(changed, previous)
        }

    /** The plan as the database keeps it, unless it has ended. */
    protected suspend fun PlannedPaymentRule.kept(): PlannedPaymentRule? = rules.findById(id)

    /** Saves the plan as a version from before it remembered its last date did. */
    protected suspend fun PlannedPaymentRule.forgetsItsLastDate() =
        rules.save(checkNotNull(kept()).copy(plannedUntil = null))

    protected suspend fun PlannedPaymentRule.dates(): PlanDates = dates.dates(listOf(checkNotNull(kept()))).getValue(id)

    /** When its payments still to pay are due. */
    protected suspend fun PlannedPaymentRule.unpaid(): List<Instant> = payments().map { it.time }

    /** Its payments made, the soonest first. */
    protected suspend fun PlannedPaymentRule.paid(): List<Transaction> =
        home.transactions.findAllByRecurringRuleId(id.value).filter { it.settled }.sortedBy { it.time }

    /** Its payments still to pay, the soonest first. */
    protected suspend fun PlannedPaymentRule.payments(): List<Transaction> =
        home.transactions.findAllByRecurringRuleId(id.value).filterNot { it.settled }.sortedBy { it.time }

    protected suspend fun PlannedPaymentRule.pay(date: String, hour: Int = 12) = pay(payment(date, hour))

    protected suspend fun pay(payment: Transaction, brings: PositiveDouble? = null) = due.pay(payment, brings)

    /** Adds what has come due of the automatic plans, as the app opens. */
    protected suspend fun opens() = automaticPayments.addDue()

    protected suspend fun PlannedPaymentRule.skip(date: String) = due.skip(listOf(payment(date)))

    /** Deletes the payment due on [date] from its page. */
    protected suspend fun PlannedPaymentRule.delete(date: String) = deleteWithUndo.transaction(payment(date).id)

    /** Deletes the payment due on [date] as an older version did: none is planned after it. */
    protected suspend fun PlannedPaymentRule.loses(date: String) = home.transactions.deleteById(payment(date).id)

    /** Moves the payment due on [date] to another day, on its page, which sets noon of it. */
    protected suspend fun PlannedPaymentRule.move(date: String, to: String) =
        home.transactions.save(payment(date).copy(time = at(to)))

    protected suspend fun save(payment: Transaction) = home.transactions.save(payment)

    protected suspend fun undo() = undoOffers.accept(checkNotNull(undoOffers.current.value))

    /** Its unpaid payment due on [date]. */
    protected suspend fun PlannedPaymentRule.payment(date: String, hour: Int = 12): Transaction =
        home.transactions.findAllByRecurringRuleId(id.value).first { !it.settled && it.time == at(date, hour) }

    /** Its unpaid payment due at [time]. */
    protected suspend fun PlannedPaymentRule.payment(time: Instant): Transaction =
        home.transactions.findAllByRecurringRuleId(id.value).first { !it.settled && it.time == time }

    /** The [hour] of [date], or noon, in the phone's time zone. */
    protected fun at(date: String, hour: Int = 12): Instant =
        LocalDate.parse(date).atTime(hour, 0).atZone(zone).toInstant()
}
