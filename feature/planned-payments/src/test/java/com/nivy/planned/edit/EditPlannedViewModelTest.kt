package com.nivy.planned.edit

import android.database.sqlite.SQLiteException
import com.nivy.base.SaveHaptics
import com.nivy.base.Toaster
import com.nivy.base.model.AccountType
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.account.ShownBalancesUseCase
import com.nivy.domain.usecase.category.MostUsedCategoriesUseCase
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.domain.usecase.planned.PlannedPaymentsGenerator
import com.nivy.navigation.EditPlannedScreen
import com.nivy.navigation.Navigation
import com.nivy.planned.edit.EditPlannedScreenEvent.OnForm
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.ui.edit.core.ItemFormEvent
import com.nivy.wallet.ui.edit.core.ItemFormNeeds
import com.nivy.wallet.ui.theme.modal.PlanSchedule
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class EditPlannedViewModelTest {

    private val bank = account("Bank", AccountType.BANK)
    private val visa = account("Visa", AccountType.CREDIT_CARD)
    private val closed = account("Closed", AccountType.CASH, archived = true)
    private val visaCard = CreditCard(
        id = CreditCardId(UUID.randomUUID()),
        account = visa.id,
        name = NotBlankTrimmedString.unsafe("Visa"),
        chargeDay = 5,
        statementClosingDay = null,
        creditLimit = null,
    )
    private val rent = Category(
        id = CategoryId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("Rent"),
        color = ColorInt(0),
        icon = null,
        orderNum = 0.0,
    )
    private val salary = rent.copy(id = CategoryId(UUID.randomUUID()), name = NotBlankTrimmedString.unsafe("Salary"))
    private val gym = PlannedPaymentRule(
        id = PlannedPaymentRuleId(UUID.randomUUID()),
        type = TransactionType.EXPENSE,
        account = visa.id,
        toAccount = null,
        amount = PositiveDouble.unsafe(30.0),
        category = null,
        title = NotBlankTrimmedString.unsafe("Gym"),
        description = null,
        startDate = Instant.parse("2026-11-02T08:00:00Z"),
        interval = PlannedPaymentInterval(PositiveInt.unsafe(2), IntervalType.WEEK),
        endDate = null,
        creditCard = visaCard.id,
    )

    private var accounts = listOf(bank, visa, closed)
    private val saved = mutableListOf<PlannedPaymentRule>()
    private val ruleRepository = mockk<PlannedPaymentRuleRepository>(relaxUnitFun = true) {
        coEvery { findById(any()) } returns null
        coEvery { findById(gym.id) } returns gym
        coEvery { save(capture(saved)) } returns Unit
    }
    private val generator = mockk<PlannedPaymentsGenerator> {
        coEvery { generate(any(), any()) } answers { firstArg<PlannedPaymentRule>().copy(plannedUntil = LastPlanned) }
    }
    private val transactionRepository = mockk<TransactionRepository>(relaxUnitFun = true)

    // Its block runs as it is.
    private var inTransaction = false
    private val databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R {
            inTransaction = true
            return block().also { inTransaction = false }
        }
    }
    private val nav = mockk<Navigation>(relaxed = true)
    private val toaster = mockk<Toaster>(relaxed = true)
    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)

    private val deleteWithUndo = mockk<DeleteWithUndoUseCase>(relaxUnitFun = true)

    // Made once setUp has set the main dispatcher: what it reads on its scope runs on that.
    private val viewModel by lazy {
        EditPlannedViewModel(
            formNeeds = ItemFormNeeds(
                accountRepository = mockk<AccountRepository> {
                    coEvery { findAll() } answers { accounts }
                },
                categoryRepository = mockk<CategoryRepository> {
                    coEvery { findAll() } returns listOf(rent)
                },
                creditCardRepository = mockk<CreditCardRepository> { coEvery { findAll() } returns listOf(visaCard) },
                mostUsedCategories = mockk<MostUsedCategoriesUseCase> {
                    coEvery { mostUsed(TransactionType.EXPENSE) } returns listOf(rent)
                    coEvery { mostUsed(TransactionType.INCOME) } returns listOf(salary)
                    coEvery { mostUsed(TransactionType.TRANSFER) } returns emptyList()
                },
                shownBalances = mockk<ShownBalancesUseCase> {
                    coEvery { shownBalances(any()) } answers { firstArg<List<Account>>().associate { it.id to 64.0 } }
                },
                categoryCreator = mockk(),
                accountCreator = mockk(),
                nav = nav,
                userWrites = UserWrites(toaster, saveHaptics),
            ),
            plannedPaymentRuleRepository = ruleRepository,
            deleteWithUndo = deleteWithUndo,
            plannedPaymentsGenerator = generator,
            transactionRepository = transactionRepository,
            databaseTransaction = databaseTransaction,
            timeConverter = TestTimeConverter(),
        )
    }

    private val firstOfDecember = LocalDateTime.of(2026, 12, 1, 9, 0)
    private val monthly = schedule(firstOfDecember, oneTime = false, intervalN = 1, intervalType = IntervalType.MONTH)

    @Before
    fun setUp() {
        // start() runs in viewModelScope before runTest() sets its own main dispatcher.
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun newPlan(type: TransactionType = TransactionType.EXPENSE, account: Account = bank) =
        viewModel.start(
            EditPlannedScreen(
                plannedPaymentRuleId = null,
                type = type,
                amount = 50.0,
                accountId = account.id.value,
                title = "Rent",
            )
        )

    private fun openGym() =
        viewModel.start(EditPlannedScreen(plannedPaymentRuleId = gym.id.value, type = TransactionType.EXPENSE))

    /** Opens the editor on the gym's plan, sends [events] and checks what it shows then with [verify]. */
    private fun openGym(vararg events: EditPlannedScreenEvent, verify: EditPlannedScreenState.() -> Unit) =
        runComposeTest(
            present = { viewModel.uiState() },
            actions = {
                openGym()
                events.forEach(viewModel::onEvent)
            },
            verify = verify,
        )

    @Test
    fun `a new plan starts on its account, in its currency, without archived accounts to pick`() {
        // when
        newPlan()

        // then
        viewModel.runTest {
            form.account shouldBe bank
            form.currency shouldBe "EUR"
            form.amount shouldBe 50.0
            form.initialTitle shouldBe "Rent"
            startDate shouldBe null
            form.accountChoices.map { it.account } shouldBe listOf(bank, visa)
        }
    }

    @Test
    fun `what each account holds comes with it, once the plan shows`() {
        // when
        newPlan()

        // then
        viewModel.runTest { form.accountChoices.map { it.balance } shouldBe listOf(64.0, 64.0) }
    }

    @Test
    fun `the editor is loaded once its plan is shown, and not on the one it showed last`() {
        // given
        newPlan()

        // then: opened again, it still has the last plan until the next is read
        viewModel.runTest { form.loaded shouldBe false }
        openGym {
            form.loaded shouldBe true
            form.amount shouldBe 30.0
        }
    }

    @Test
    fun `what's done before a saved plan is read waits for it, and changes nothing else`() {
        // given: the last plan is still there while the next is read
        newPlan()
        viewModel.onEvent(monthly)
        val read = CompletableDeferred<Unit>()
        coEvery { ruleRepository.findById(gym.id) } coAnswers {
            read.await()
            gym
        }
        openGym()

        // when
        viewModel.onEvent(OnForm(ItemFormEvent.OnAmountChanged(45.0)))
        saved shouldBe emptyList()
        read.complete(Unit)

        // then
        saved.single() shouldBe gym.copy(amount = PositiveDouble.unsafe(45.0))
    }

    @Test
    fun `a new plan has nothing of the one shown before`() {
        // given: one that adds itself, repeats and ends
        coEvery { ruleRepository.findById(gym.id) } returns
            gym.copy(automatic = true, endDate = Instant.parse("2027-11-30T12:00:00Z"), category = rent.id)
        openGym()

        // when
        newPlan()

        // then
        viewModel.runTest {
            automatic shouldBe false
            startDate shouldBe null
            intervalN shouldBe null
            intervalType shouldBe null
            oneTime shouldBe false
            endDate shouldBe null
            form.category shouldBe null
            form.creditCard shouldBe null
        }
    }

    @Test
    fun `a new plan's page drawn anew, as once the app is unlocked, has what was filled in, and another's nothing`() {
        // given
        val screen = EditPlannedScreen(plannedPaymentRuleId = null, type = TransactionType.EXPENSE)
        viewModel.start(screen)
        listOf(
            OnForm(ItemFormEvent.OnAmountChanged(45.0)),
            OnForm(ItemFormEvent.OnTitleChanged("Gym")),
            OnForm(ItemFormEvent.OnCategoryChanged(rent)),
            monthly,
        ).forEach(viewModel::onEvent)

        // when
        runComposeTest(present = { viewModel.uiState() }, actions = { viewModel.start(screen) }) {
            // then
            form.amount shouldBe 45.0
            form.initialTitle shouldBe "Gym"
            form.category shouldBe rent
            startDate shouldBe firstOfDecember
            form.loaded shouldBe true
        }

        // when: another one, whose screen reads the same
        runComposeTest(present = { viewModel.uiState() }, actions = { viewModel.start(screen.copy()) }) {
            // then
            form.amount shouldBe 0.0
            form.initialTitle shouldBe null
            form.category shouldBe null
            startDate shouldBe null
            form.loaded shouldBe true
        }
    }

    @Test
    fun `the categories used most are the plan's type's`() {
        // when
        newPlan()

        // then
        viewModel.runTest { form.mostUsedCategories shouldBe listOf(rent) }
        viewModel.runTest(events = listOf(OnForm(ItemFormEvent.OnTypeChanged(TransactionType.INCOME)))) {
            form.mostUsedCategories shouldBe listOf(salary)
        }
    }

    @Test
    fun `saving a monthly plan saves its rule, generates its payments and closes the editor`() {
        // given
        newPlan()

        // when
        viewModel.runTest(
            events = listOf(monthly, OnForm(ItemFormEvent.OnCategoryChanged(rent)), OnForm(ItemFormEvent.OnSave))
        ) {}

        // then
        val rule = saved.single()
        rule.type shouldBe TransactionType.EXPENSE
        rule.account shouldBe bank.id
        rule.amount shouldBe PositiveDouble.unsafe(50.0)
        rule.category shouldBe rent.id
        rule.title shouldBe NotBlankTrimmedString.unsafe("Rent")
        rule.startDate shouldBe Instant.parse("2026-12-01T09:00:00Z")
        rule.interval shouldBe PlannedPaymentInterval(PositiveInt.unsafe(1), IntervalType.MONTH)
        coVerifyOrder {
            ruleRepository.save(rule)
            generator.generate(rule, previous = null)
            nav.back()
        }
    }

    @Test
    fun `a plan and its payments change in one database transaction`() {
        // given: whether each write is made within one
        val writes = mutableListOf<Boolean>()
        coEvery { ruleRepository.save(any()) } answers { writes += inTransaction }
        coEvery { generator.generate(any(), any()) } answers {
            writes += inTransaction
            firstArg()
        }
        openGym()

        // when
        viewModel.onEvent(OnForm(ItemFormEvent.OnAmountChanged(45.0)))

        // then
        writes shouldBe listOf(true, true)
    }

    @Test
    fun `Save tapped twice saves one plan and goes back once`() {
        // given
        val written = CompletableDeferred<Unit>()
        coEvery { ruleRepository.save(any()) } coAnswers {
            written.await()
            saved += firstArg<PlannedPaymentRule>()
        }
        newPlan()
        viewModel.onEvent(monthly)

        // when
        repeat(2) { viewModel.onEvent(OnForm(ItemFormEvent.OnSave)) }
        written.complete(Unit)

        // then
        saved.size shouldBe 1
        verify(exactly = 1) { nav.back() }
    }

    @Test
    fun `a one-time plan has no interval`() {
        // given
        newPlan()
        val once = schedule(
            firstOfDecember,
            oneTime = true,
            intervalN = 1,
            intervalType = IntervalType.MONTH,
        )

        // when
        viewModel.runTest(events = listOf(once, OnForm(ItemFormEvent.OnSave))) {}

        // then
        saved.single().interval shouldBe null
    }

    @Test
    fun `an incomplete plan isn't saved, and the editor stays open`() {
        // given
        newPlan()

        // when
        viewModel.runTest(events = listOf(OnForm(ItemFormEvent.OnSave))) {}
        viewModel.runTest(
            events = listOf(monthly, OnForm(ItemFormEvent.OnAmountChanged(0.0)), OnForm(ItemFormEvent.OnSave))
        ) {}

        // then
        saved shouldBe emptyList()
        verify(exactly = 0) { nav.back() }
    }

    @Test
    fun `Set is enabled once the form makes a rule`() {
        // given
        newPlan()

        // then: no schedule, then an amount of 0, then everything
        viewModel.runTest {
            form.canSave shouldBe false
        }
        viewModel.runTest(events = listOf(monthly, OnForm(ItemFormEvent.OnAmountChanged(0.0)))) {
            form.canSave shouldBe false
        }
        viewModel.runTest(events = listOf(monthly, OnForm(ItemFormEvent.OnAmountChanged(25.0)))) {
            form.canSave shouldBe true
        }
    }

    @Test
    fun `a transfer is planned to the account it goes to, one other than its own, and Save says so`() {
        // given
        newPlan(type = TransactionType.TRANSFER)
        val save = OnForm(ItemFormEvent.OnSave)

        // when: no account to go to
        viewModel.runTest(events = listOf(monthly, save)) { form.canSave shouldBe true }

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_select_account_to_transfer) }

        // when: its own
        viewModel.runTest(events = listOf(OnForm(ItemFormEvent.OnToAccountChanged(bank)), save)) {
            form.canSave shouldBe true
        }

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_source_account_destination_account_same_for_transfer) }
        verify(exactly = 2) { saveHaptics.ended(saved = false) }
        saved shouldBe emptyList()
        verify(exactly = 0) { nav.back() }

        // when: another one
        viewModel.runTest(events = listOf(OnForm(ItemFormEvent.OnToAccountChanged(visa)), save)) {}

        // then
        val rule = saved.single()
        rule.type shouldBe TransactionType.TRANSFER
        rule.account shouldBe bank.id
        rule.toAccount shouldBe visa.id
    }

    @Test
    fun `a transfer with no account to go to can't be saved without its amount or its schedule either`() {
        // given
        newPlan(type = TransactionType.TRANSFER)
        val noAmount = OnForm(ItemFormEvent.OnAmountChanged(0.0))

        // then
        viewModel.runTest { form.canSave shouldBe false }
        viewModel.runTest(events = listOf(monthly, noAmount, OnForm(ItemFormEvent.OnSave))) {
            form.canSave shouldBe false
        }
        verify { toaster wasNot Called }
    }

    @Test
    fun `a saved plan turned into a transfer waits for the account it goes to, and only Save says so`() {
        // given
        val transfer = OnForm(ItemFormEvent.OnTypeChanged(TransactionType.TRANSFER))

        // when
        openGym(transfer) {}

        // then
        verify { toaster wasNot Called }
        verify { saveHaptics wasNot Called }

        // when
        viewModel.runTest(events = listOf(OnForm(ItemFormEvent.OnSave))) { form.canSave shouldBe true }

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_select_account_to_transfer) }
        saved shouldBe emptyList()
        verify(exactly = 0) { nav.back() }
    }

    @Test
    fun `a repeating plan keeps its end date, a one-time plan has none`() {
        // given
        newPlan()
        val end = LocalDateTime.of(2027, 11, 30, 12, 0)

        // when
        viewModel.runTest(
            events = listOf(
                schedule(firstOfDecember, oneTime = false, intervalN = 1, intervalType = IntervalType.MONTH, end),
                OnForm(ItemFormEvent.OnSave),
            )
        ) {}
        viewModel.runTest(
            events = listOf(
                schedule(firstOfDecember, oneTime = true, intervalN = 1, intervalType = IntervalType.MONTH, end),
                OnForm(ItemFormEvent.OnSave),
            )
        ) {}

        // then
        saved.map { it.endDate } shouldBe listOf(Instant.parse("2027-11-30T12:00:00Z"), null)
    }

    @Test
    fun `a plan repeating a saved transaction counts it as its first payment`() {
        // given: Gym, paid on November 3, repeated
        val paid = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = NotBlankTrimmedString.unsafe("Gym"),
            description = null,
            category = null,
            time = Instant.parse("2026-11-03T17:30:00Z"),
            settled = true,
            metadata = TransactionMetadata(
                recurringRuleId = null,
                paidForDateTime = null,
                loanRecordId = null,
                purchaseDateTime = null,
            ),
            value = PositiveValue(PositiveDouble.unsafe(45.0), AssetCode.unsafe("EUR")),
            account = bank.id,
        )
        coEvery { transactionRepository.findById(paid.id) } returns paid
        val linked = slot<Transaction>()
        coEvery { transactionRepository.save(capture(linked)) } returns Unit
        viewModel.start(
            EditPlannedScreen(
                plannedPaymentRuleId = null,
                type = TransactionType.EXPENSE,
                amount = 45.0,
                accountId = bank.id.value,
                title = "Gym",
                startDate = paid.time,
                repeatedTransactionId = paid.id.value,
            )
        )
        // Its date is the one the schedule starts on, which isn't set yet.
        viewModel.runTest {
            startDate shouldBe LocalDateTime.of(2026, 11, 3, 17, 30)
            form.canSave shouldBe false
        }
        val fromItsDate = schedule(
            LocalDateTime.of(2026, 11, 3, 17, 30),
            oneTime = false,
            intervalN = 1,
            intervalType = IntervalType.MONTH,
        )

        // when
        viewModel.runTest(events = listOf(fromItsDate, OnForm(ItemFormEvent.OnSave))) {}

        // then: in the plan, paid for its own day, before the plan's payments are generated
        val rule = saved.single()
        rule.startDate shouldBe paid.time
        linked.captured.metadata.recurringRuleId shouldBe rule.id.value
        linked.captured.metadata.paidForDateTime shouldBe paid.time
        coVerifyOrder {
            ruleRepository.save(rule)
            transactionRepository.save(any())
            generator.generate(rule, previous = null)
        }

        // when: another plan is opened and changed
        openGym(OnForm(ItemFormEvent.OnAmountChanged(45.0))) {}

        // then: the transaction stays the first one's
        saved.size shouldBe 2
        coVerify(exactly = 1) { transactionRepository.save(any()) }
    }

    @Test
    fun `an expense on a credit card account is paid with its card, an income with none`() {
        // given
        newPlan(account = visa)

        viewModel.runTest {
            form.creditCard shouldBe visaCard
            form.accountChoices.single { it.account == visa }.cards shouldBe listOf(visaCard)
        }
        // when
        viewModel.runTest(events = listOf(OnForm(ItemFormEvent.OnTypeChanged(TransactionType.INCOME)))) {
            // then
            form.creditCard shouldBe null
            form.accountChoices.flatMap { it.cards } shouldBe emptyList()
        }
    }

    @Test
    fun `an account and its card chosen together pay the plan, and a saved one is saved once`() {
        // given
        newPlan(account = bank)

        // when
        viewModel.runTest(
            events = listOf(
                monthly,
                OnForm(ItemFormEvent.OnPayWithChanged(visa, visaCard)),
                OnForm(ItemFormEvent.OnSave),
            )
        ) {
            // then
            form.account shouldBe visa
            form.creditCard shouldBe visaCard
            form.currency shouldBe "EUR"
        }
        saved.single().account shouldBe visa.id
        saved.single().creditCard shouldBe visaCard.id

        // when: a saved plan is moved to an account without a card
        saved.clear()
        openGym(OnForm(ItemFormEvent.OnPayWithChanged(bank, creditCard = null))) {
            // then
            form.account shouldBe bank
            form.creditCard shouldBe null
        }
        saved.single() shouldBe gym.copy(account = bank.id, creditCard = null)
    }

    @Test
    fun `an existing plan shows its rule, and each change saves it without closing the editor`() {
        // given
        openGym()

        viewModel.runTest {
            form.account shouldBe visa
            form.creditCard shouldBe visaCard
            form.amount shouldBe 30.0
            oneTime shouldBe false
            intervalN shouldBe 2
            intervalType shouldBe IntervalType.WEEK
            startDate shouldBe LocalDateTime.of(2026, 11, 2, 8, 0)
        }

        // when
        viewModel.runTest(events = listOf(OnForm(ItemFormEvent.OnAmountChanged(45.0)))) {}

        // then
        val rule = saved.single()
        rule.id shouldBe gym.id
        rule.amount shouldBe PositiveDouble.unsafe(45.0)
        rule.interval shouldBe gym.interval
        // The rule as it was tells which of its dates were skipped.
        coVerify(exactly = 1) { generator.generate(rule, previous = gym) }
        verify(exactly = 0) { nav.back() }
    }

    @Test
    fun `a plan being changed keeps the last date it has planned, even cut short`() {
        // given
        val planned = gym.copy(plannedUntil = LastPlanned)
        coEvery { ruleRepository.findById(gym.id) } returns planned
        openGym()

        // when
        viewModel.runTest(events = listOf(OnForm(ItemFormEvent.OnAmountChanged(45.0)))) {}

        // then: saved before its payments are planned again
        saved.single() shouldBe planned.copy(amount = PositiveDouble.unsafe(45.0))
    }

    @Test
    fun `a plan that ended with a change is still known at the next one`() {
        // given: read as the page opens, and at the first change; it ends there, with nothing left to pay
        coEvery { ruleRepository.findById(gym.id) } returnsMany listOf(gym, gym, null)
        openGym()

        // when
        viewModel.runTest(
            events = listOf(OnForm(ItemFormEvent.OnAmountChanged(45.0)), OnForm(ItemFormEvent.OnAmountChanged(46.0)))
        ) {}

        // then
        val ended = gym.copy(amount = PositiveDouble.unsafe(45.0), plannedUntil = LastPlanned)
        coVerify { generator.generate(ended.copy(amount = PositiveDouble.unsafe(46.0)), previous = ended) }
    }

    @Test
    fun `a new plan set to add itself is saved so`() {
        // given
        newPlan()

        // when
        viewModel.runTest(
            events = listOf(monthly, EditPlannedScreenEvent.OnAutomaticChanged(true), OnForm(ItemFormEvent.OnSave))
        ) {}

        // then
        saved.single().automatic shouldBe true
    }

    @Test
    fun `an existing plan shows whether it adds itself, and turning it off saves it`() {
        // given
        val automaticGym = gym.copy(automatic = true)
        coEvery { ruleRepository.findById(gym.id) } returns automaticGym
        openGym()
        viewModel.runTest { automatic shouldBe true }

        // when
        viewModel.runTest(events = listOf(EditPlannedScreenEvent.OnAutomaticChanged(false))) {}

        // then
        saved.single().automatic shouldBe false
    }

    @Test
    fun `deleting a plan deletes it, to be undone, and closes the editor, once for two taps`() {
        // given
        openGym()

        // when
        viewModel.runTest(events = listOf(OnForm(ItemFormEvent.OnDelete), OnForm(ItemFormEvent.OnDelete))) {}

        // then
        coVerifyOrder {
            deleteWithUndo.plannedPayment(gym.id)
            nav.back()
        }
        verify(exactly = 1) { nav.back() }
    }

    @Test
    fun `a change still being saved is saved before the plan is deleted, not after it`() {
        // given: a slow phone
        val written = CompletableDeferred<Unit>()
        coEvery { ruleRepository.save(any()) } coAnswers { written.await() }
        openGym()

        // when
        viewModel.onEvent(OnForm(ItemFormEvent.OnAmountChanged(45.0)))
        viewModel.onEvent(OnForm(ItemFormEvent.OnDelete))

        // then
        coVerify(exactly = 0) { deleteWithUndo.plannedPayment(any()) }

        // when
        written.complete(Unit)

        // then
        coVerifyOrder {
            ruleRepository.save(any())
            deleteWithUndo.plannedPayment(gym.id)
        }
    }

    @Test
    fun `nothing is saved once the plan is deleted`() {
        // given
        openGym()

        // when
        viewModel.onEvent(OnForm(ItemFormEvent.OnDelete))
        viewModel.onEvent(OnForm(ItemFormEvent.OnAmountChanged(45.0)))

        // then
        saved shouldBe emptyList()
    }

    @Test
    fun `a plan that can't be deleted stays in the editor, still saved as it changes`() {
        // given
        coEvery { deleteWithUndo.plannedPayment(gym.id) } throws SQLiteException("disk I/O error") andThen Unit
        openGym()

        // when
        viewModel.onEvent(OnForm(ItemFormEvent.OnDelete))

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_change_not_saved) }
        verify(exactly = 0) { nav.back() }

        // when
        viewModel.onEvent(OnForm(ItemFormEvent.OnAmountChanged(45.0)))
        viewModel.onEvent(OnForm(ItemFormEvent.OnDelete))

        // then
        saved.single() shouldBe gym.copy(amount = PositiveDouble.unsafe(45.0))
        verify(exactly = 1) { nav.back() }
    }

    @Test
    fun `a new plan that can't be saved stays in the editor, to be saved again`() {
        // given
        coEvery { ruleRepository.save(any()) } throws SQLiteException("disk I/O error") andThen Unit
        newPlan()
        viewModel.onEvent(monthly)

        // when
        viewModel.onEvent(OnForm(ItemFormEvent.OnSave))

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_change_not_saved) }
        verify(exactly = 0) { nav.back() }

        // when
        viewModel.onEvent(OnForm(ItemFormEvent.OnSave))

        // then
        verify(exactly = 1) { nav.back() }
    }

    @Test
    fun `a saved plan's description is saved as it changes, and once it's taken away`() {
        // given
        openGym()

        // when
        viewModel.onEvent(EditPlannedScreenEvent.OnDescriptionChanged("Two evenings a week"))
        viewModel.onEvent(EditPlannedScreenEvent.OnDescriptionChanged(""))

        // then
        saved shouldBe listOf(gym.copy(description = NotBlankTrimmedString.unsafe("Two evenings a week")), gym)
    }

    @Test
    fun `the phone clicks once for a plan its button saves`() {
        // given
        newPlan()

        // when
        viewModel.runTest(events = listOf(monthly, OnForm(ItemFormEvent.OnSave))) {}

        // then
        verify(exactly = 1) { saveHaptics.ended(saved = true) }
    }

    @Test
    fun `a plan saved as it changes, then deleted, is silent`() {
        // given
        openGym()

        // when
        viewModel.runTest(
            events = listOf(OnForm(ItemFormEvent.OnAmountChanged(45.0)), OnForm(ItemFormEvent.OnDelete))
        ) {}

        // then
        saved.size shouldBe 1
        verify { saveHaptics wasNot Called }
    }

    @Test
    fun `without an account there's nothing to plan, so the editor closes`() {
        // given
        accounts = emptyList()

        // when
        newPlan()

        // then
        verify(exactly = 1) { nav.back() }
    }

    private companion object {
        val LastPlanned: Instant = Instant.parse("2027-01-11T08:00:00Z")

        fun account(name: String, type: AccountType, archived: Boolean = false) = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe(name),
            asset = AssetCode.unsafe("EUR"),
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = type,
            archived = archived,
            orderNum = 0.0,
        )
    }

    private fun schedule(
        start: LocalDateTime,
        oneTime: Boolean,
        intervalN: Int,
        intervalType: IntervalType,
        endDate: LocalDateTime? = null,
    ) = EditPlannedScreenEvent.OnRuleChanged(PlanSchedule(start, oneTime, intervalN, intervalType, endDate))
}
