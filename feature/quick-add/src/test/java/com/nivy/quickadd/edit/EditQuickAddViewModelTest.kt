package com.nivy.quickadd.edit

import com.nivy.base.SaveHaptics
import com.nivy.base.Toaster
import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.QuickAdd
import com.nivy.data.model.QuickAddId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.QuickAddRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.account.ShownBalancesUseCase
import com.nivy.domain.usecase.category.MostUsedCategoriesUseCase
import com.nivy.domain.usecase.deleting.DeleteWithUndoUseCase
import com.nivy.navigation.EditQuickAddScreen
import com.nivy.navigation.Navigation
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class EditQuickAddViewModelTest {

    private val bank = account("Bank", AccountType.BANK)
    private val savings = account("Savings", AccountType.SAVINGS)
    private val visaCard = CreditCard(
        id = CreditCardId(UUID.randomUUID()),
        account = bank.id,
        name = NotBlankTrimmedString.unsafe("Visa"),
        chargeDay = 5,
        statementClosingDay = null,
        creditLimit = null,
    )
    private val transport = Category(
        id = CategoryId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("Transport"),
        color = ColorInt(0),
        icon = null,
        orderNum = 0.0,
    )
    private val salary = transport.copy(
        id = CategoryId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe("Salary"),
    )
    private val coffee = QuickAdd(
        id = QuickAddId(UUID.randomUUID()),
        type = TransactionType.EXPENSE,
        account = bank.id,
        toAccount = null,
        amount = PositiveDouble.unsafe(1.3),
        category = null,
        title = NotBlankTrimmedString.unsafe("Coffee"),
        creditCard = null,
        orderNum = 4.0,
    )

    private val saved = mutableListOf<QuickAdd>()
    private val quickAddRepository = mockk<QuickAddRepository>(relaxUnitFun = true) {
        coEvery { findAll() } returns listOf(coffee)
        coEvery { findById(any()) } returns null
        coEvery { findById(coffee.id) } returns coffee
        coEvery { save(any()) } answers { saved += firstArg<QuickAdd>() }
    }
    private val deleteWithUndo = mockk<DeleteWithUndoUseCase>(relaxUnitFun = true)
    private val nav = mockk<Navigation>(relaxed = true)
    private val toaster = mockk<Toaster>(relaxed = true)
    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)

    // Made once setUp has set the main dispatcher: what it reads on its scope runs on that.
    private val viewModel by lazy {
        EditQuickAddViewModel(
            accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(bank, savings) },
            categoryRepository = mockk<CategoryRepository> {
                coEvery { findAll() } returns listOf(transport)
                coEvery { findById(transport.id) } returns transport
            },
            mostUsedCategoriesUseCase = mockk<MostUsedCategoriesUseCase> {
                coEvery { mostUsed(TransactionType.EXPENSE) } returns listOf(transport)
                coEvery { mostUsed(TransactionType.INCOME) } returns listOf(salary)
                coEvery { mostUsed(TransactionType.TRANSFER) } returns emptyList()
            },
            creditCardRepository = mockk<CreditCardRepository> { coEvery { findAll() } returns listOf(visaCard) },
            quickAddRepository = quickAddRepository,
            deleteWithUndo = deleteWithUndo,
            categoryCreator = mockk(relaxed = true),
            accountCreator = mockk(relaxed = true),
            shownBalancesUseCase = mockk<ShownBalancesUseCase> {
                coEvery { shownBalances(any()) } answers { firstArg<List<Account>>().associate { it.id to 64.0 } }
            },
            nav = nav,
            userWrites = UserWrites(toaster, saveHaptics),
        )
    }

    @Before
    fun setUp() {
        // start() runs in viewModelScope before runTest() sets its own main dispatcher.
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun newQuickAdd(type: TransactionType = TransactionType.EXPENSE, amount: Double? = 2.2) =
        viewModel.start(
            EditQuickAddScreen(
                quickAddId = null,
                type = type,
                amount = amount,
                accountId = bank.id.value,
                categoryId = transport.id.value,
                title = "Metro",
            )
        )

    private fun openCoffee() =
        viewModel.start(EditQuickAddScreen(quickAddId = coffee.id.value, type = TransactionType.EXPENSE))

    /** Opens the editor on the coffee, sends [events] and checks what it shows then with [verify]. */
    private fun openCoffee(vararg events: EditQuickAddEvent, verify: EditQuickAddState.() -> Unit) =
        runComposeTest(
            present = { viewModel.uiState() },
            actions = {
                openCoffee()
                events.forEach(viewModel::onEvent)
            },
            verify = verify,
        )

    @Test
    fun `a new quick add starts with what it's filled in with, and what each account holds comes after`() {
        // when
        newQuickAdd()

        // then
        viewModel.runTest {
            type shouldBe TransactionType.EXPENSE
            amount shouldBe 2.2
            initialTitle shouldBe "Metro"
            account shouldBe bank
            currency shouldBe "EUR"
            category shouldBe transport
            accountChoices.map { it.account } shouldBe listOf(bank, savings)
            accountChoices.flatMap { it.cards } shouldBe listOf(visaCard)
            accountChoices.map { it.balance } shouldBe listOf(64.0, 64.0)
        }
    }

    @Test
    fun `the editor is loaded once its quick add is shown, and not on the one it showed last`() {
        // given
        newQuickAdd()

        // then: opened again, it still has the last quick add until the next is read
        viewModel.runTest { loaded shouldBe false }
        openCoffee {
            loaded shouldBe true
            initialTitle shouldBe "Coffee"
        }
    }

    @Test
    fun `what's done before a saved quick add is read waits for it, and changes nothing else`() {
        // given: the last quick add is still there while the next is read
        newQuickAdd()
        val read = CompletableDeferred<Unit>()
        coEvery { quickAddRepository.findById(coffee.id) } coAnswers {
            read.await()
            coffee
        }
        openCoffee()

        // when
        viewModel.onEvent(EditQuickAddEvent.OnAmountChanged(1.5))
        saved shouldBe emptyList()
        read.complete(Unit)

        // then
        saved.single() shouldBe coffee.copy(amount = PositiveDouble.unsafe(1.5))
    }

    @Test
    fun `a new one's page drawn anew, as once the app is unlocked, has what was filled in, and another's nothing`() {
        // given
        val screen = EditQuickAddScreen(quickAddId = null, type = TransactionType.EXPENSE)
        viewModel.start(screen)
        listOf(
            EditQuickAddEvent.OnAmountChanged(1.5),
            EditQuickAddEvent.OnTitleChanged("Espresso"),
            EditQuickAddEvent.OnCategoryChanged(transport),
        ).forEach(viewModel::onEvent)

        // when
        runComposeTest(present = { viewModel.uiState() }, actions = { viewModel.start(screen) }) {
            // then
            amount shouldBe 1.5
            initialTitle shouldBe "Espresso"
            category shouldBe transport
            loaded shouldBe true
        }

        // when: another one, whose screen reads the same
        runComposeTest(present = { viewModel.uiState() }, actions = { viewModel.start(screen.copy()) }) {
            // then
            amount shouldBe 0.0
            initialTitle shouldBe null
            category shouldBe null
            loaded shouldBe true
        }
    }

    @Test
    fun `the categories used most are the quick add's type's`() {
        // when
        newQuickAdd()

        // then
        viewModel.runTest { mostUsedCategories shouldBe listOf(transport) }
        viewModel.runTest(events = listOf(EditQuickAddEvent.OnTypeChanged(TransactionType.INCOME))) {
            mostUsedCategories shouldBe listOf(salary)
        }
    }

    @Test
    fun `a new quick add is saved as filled in, after the others, and the editor closes`() {
        // given
        newQuickAdd()

        // when
        viewModel.runTest(events = listOf(EditQuickAddEvent.OnSave)) {}

        // then
        val quickAdd = saved.single()
        quickAdd.type shouldBe TransactionType.EXPENSE
        quickAdd.account shouldBe bank.id
        quickAdd.toAccount shouldBe null
        quickAdd.amount shouldBe PositiveDouble.unsafe(2.2)
        quickAdd.category shouldBe transport.id
        quickAdd.title shouldBe NotBlankTrimmedString.unsafe("Metro")
        quickAdd.orderNum shouldBe 5.0
        coVerifyOrder {
            quickAddRepository.save(quickAdd)
            nav.back()
        }
    }

    @Test
    fun `Save tapped twice saves one quick add and goes back once`() {
        // given
        val written = CompletableDeferred<Unit>()
        coEvery { quickAddRepository.save(any()) } coAnswers {
            written.await()
            saved += firstArg<QuickAdd>()
        }
        newQuickAdd()

        // when
        repeat(2) { viewModel.onEvent(EditQuickAddEvent.OnSave) }
        written.complete(Unit)

        // then
        saved.size shouldBe 1
        verify(exactly = 1) { nav.back() }
    }

    @Test
    fun `without an amount, it's entered each time`() {
        // given
        newQuickAdd(amount = null)

        // when
        viewModel.runTest(events = listOf(EditQuickAddEvent.OnSave)) {
            amount shouldBe 0.0
        }

        // then
        saved.single().amount shouldBe null
    }

    @Test
    fun `an amount set back to nothing is entered each time`() {
        // given
        newQuickAdd()

        // when
        viewModel.runTest(events = listOf(EditQuickAddEvent.OnAmountChanged(0.0), EditQuickAddEvent.OnSave)) {}

        // then
        saved.single().amount shouldBe null
    }

    @Test
    fun `a transfer goes to an account other than its own, and Add says so`() {
        // given
        newQuickAdd(type = TransactionType.TRANSFER)
        val save = EditQuickAddEvent.OnSave

        // when: none to go to
        viewModel.runTest(events = listOf(save)) { canSave shouldBe true }

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_select_account_to_transfer) }

        // when: its own
        viewModel.runTest(events = listOf(EditQuickAddEvent.OnToAccountChanged(bank), save)) { canSave shouldBe true }

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_source_account_destination_account_same_for_transfer) }
        verify(exactly = 2) { saveHaptics.ended(saved = false) }
        saved shouldBe emptyList()
        verify(exactly = 0) { nav.back() }

        // when: another one
        viewModel.runTest(events = listOf(EditQuickAddEvent.OnToAccountChanged(savings), save)) {}

        // then
        saved.single().toAccount shouldBe savings.id
    }

    @Test
    fun `a saved one turned into a transfer waits for the account it goes to, and only Save says so`() {
        // when
        openCoffee(EditQuickAddEvent.OnTypeChanged(TransactionType.TRANSFER)) {}

        // then
        verify { toaster wasNot Called }
        verify { saveHaptics wasNot Called }

        // when
        viewModel.runTest(events = listOf(EditQuickAddEvent.OnSave)) { canSave shouldBe true }

        // then
        coVerify(exactly = 1) { toaster.show(R.string.msg_select_account_to_transfer) }
        saved shouldBe emptyList()
        verify(exactly = 0) { nav.back() }
    }

    @Test
    fun `an account and its card chosen together pay the quick add, and a saved one is saved once`() {
        // given
        newQuickAdd()

        // when
        viewModel.runTest(
            events = listOf(EditQuickAddEvent.OnPayWithChanged(bank, visaCard), EditQuickAddEvent.OnSave)
        ) {
            // then
            account shouldBe bank
            creditCard shouldBe visaCard
        }
        saved.single().account shouldBe bank.id
        saved.single().creditCard shouldBe visaCard.id

        // when: a saved one is moved to an account without a card
        saved.clear()
        openCoffee(EditQuickAddEvent.OnPayWithChanged(savings, creditCard = null)) {
            // then
            account shouldBe savings
            creditCard shouldBe null
        }
        saved.single() shouldBe coffee.copy(account = savings.id)
    }

    @Test
    fun `turned into an income, it has no card`() {
        // given
        newQuickAdd()

        // when
        viewModel.runTest(
            events = listOf(
                EditQuickAddEvent.OnPayWithChanged(bank, visaCard),
                EditQuickAddEvent.OnTypeChanged(TransactionType.INCOME),
                EditQuickAddEvent.OnSave,
            )
        ) {
            // then
            creditCard shouldBe null
            accountChoices.flatMap { it.cards } shouldBe emptyList()
        }
        saved.single().creditCard shouldBe null
    }

    @Test
    fun `filled in from a transaction paid with a card, it's paid with it too`() {
        // when
        viewModel.start(
            EditQuickAddScreen(
                quickAddId = null,
                type = TransactionType.EXPENSE,
                amount = 2.2,
                accountId = bank.id.value,
                creditCardId = visaCard.id.value,
            )
        )
        viewModel.runTest(events = listOf(EditQuickAddEvent.OnSave)) {
            creditCard shouldBe visaCard
        }

        // then
        saved.single().creditCard shouldBe visaCard.id
    }

    @Test
    fun `one already saved is saved on every change, and the editor stays open`() {
        // given
        openCoffee()

        // when
        viewModel.runTest(events = listOf(EditQuickAddEvent.OnTitleChanged("Espresso"))) {
            initialTitle shouldBe "Coffee"
        }

        // then
        saved.single() shouldBe coffee.copy(title = NotBlankTrimmedString.unsafe("Espresso"))
        verify(exactly = 0) { nav.back() }
    }

    @Test
    fun `deleting it deletes it, to be undone, and closes the editor, once for two taps`() {
        // given
        openCoffee()

        // when
        viewModel.runTest(events = listOf(EditQuickAddEvent.OnDelete, EditQuickAddEvent.OnDelete)) {}

        // then
        coVerifyOrder {
            deleteWithUndo.quickAdd(coffee.id)
            nav.back()
        }
        verify(exactly = 1) { nav.back() }
        coVerify(exactly = 0) { quickAddRepository.save(any()) }
    }

    @Test
    fun `a change still being saved is saved before it's deleted, not after it`() {
        // given: a slow phone
        val written = CompletableDeferred<Unit>()
        coEvery { quickAddRepository.save(any()) } coAnswers { written.await() }
        openCoffee()

        // when
        viewModel.onEvent(EditQuickAddEvent.OnTitleChanged("Espresso"))
        viewModel.onEvent(EditQuickAddEvent.OnDelete)

        // then
        coVerify(exactly = 0) { deleteWithUndo.quickAdd(any()) }

        // when
        written.complete(Unit)

        // then
        coVerifyOrder {
            quickAddRepository.save(any())
            deleteWithUndo.quickAdd(coffee.id)
        }
    }

    @Test
    fun `the phone clicks once for a quick add its button saves`() {
        // given
        newQuickAdd()

        // when
        viewModel.runTest(events = listOf(EditQuickAddEvent.OnSave)) {}

        // then
        verify(exactly = 1) { saveHaptics.ended(saved = true) }
    }

    @Test
    fun `one saved as it changes, then deleted, is silent`() {
        // given
        openCoffee()

        // when
        viewModel.runTest(events = listOf(EditQuickAddEvent.OnTitleChanged("Espresso"), EditQuickAddEvent.OnDelete)) {}

        // then
        saved.size shouldBe 1
        verify { saveHaptics wasNot Called }
    }

    private fun account(name: String, type: AccountType) = Account(
        id = AccountId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        asset = AssetCode.unsafe("EUR"),
        color = ColorInt(0),
        icon = null,
        includeInBalance = true,
        type = type,
        archived = false,
        orderNum = 0.0,
    )
}
