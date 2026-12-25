package com.nivy.paymentnotifications

import android.database.sqlite.SQLiteException
import androidx.lifecycle.viewModelScope
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.RootScreen
import com.nivy.domain.UserWrites
import com.nivy.domain.notification.NotAddedFromNotification
import com.nivy.domain.notification.PaymentNotificationActions
import com.nivy.domain.notification.PaymentNotificationListUseCase
import com.nivy.domain.notification.PaymentReader
import com.nivy.domain.notification.PaymentSource
import com.nivy.domain.notification.PaymentSourcesUseCase
import com.nivy.domain.notification.PaymentsFromNotifications
import com.nivy.domain.notification.PaysFrom
import com.nivy.domain.notification.Why
import com.nivy.domain.usecase.account.ShownBalancesUseCase
import com.nivy.paymentnotifications.PaymentNotificationsEvent.ChooseAccount
import com.nivy.paymentnotifications.PaymentNotificationsEvent.CreateAccount
import com.nivy.paymentnotifications.PaymentNotificationsEvent.KeepAwake
import com.nivy.paymentnotifications.PaymentNotificationsEvent.OpenAccess
import com.nivy.paymentnotifications.PaymentNotificationsEvent.OpenAppInfo
import com.nivy.paymentnotifications.PaymentNotificationsEvent.SetOn
import com.nivy.paymentnotifications.PaymentNotificationsEvent.SetTellEachTime
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.ui.edit.core.AccountChoice
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** What the page says of the switch, of Android's access and of the reader, as each of them changes. */
@OptIn(ExperimentalCoroutinesApi::class)
class PaymentNotificationsViewModelTest {
    private val checking = PaymentsSample.Checking
    private val payPal = PaymentsSample.PayPal
    private val creditCard = PaymentsSample.Card

    // What's stored, and what the phone allows.
    private val on = MutableStateFlow(true)
    private var tell = true
    private var heardAt: Instant? = Instant.parse("2026-12-24T21:41:00Z")
    private var sources = listOf(
        PaymentSource("bank", "Intesa Sanpaolo Mobile", card = null, PaysFrom(checking, null, guessed = true)),
        PaymentSource("wallet", "Google Wallet", card = "0932", PaysFrom(checking, creditCard, guessed = false)),
    )
    private var payments = PaymentsFromNotifications(added = emptyList(), notAdded = listOf(noAmount()))
    private var accounts = listOf(checking, payPal)
    private var access = true

    // Each time it's asked whether it's listening, for the test to answer.
    private val questions = mutableListOf<CompletableDeferred<Boolean>>()

    private val dataObserver = DataObserver()
    private val toaster = mockk<Toaster>(relaxed = true)
    private val phone = Phone()
    private val rootScreen = mockk<RootScreen>(relaxed = true)
    private val tryItOut = mockk<TryItOut> { coEvery { run() } returns TryIt.Read }
    private val actions = mockk<PaymentNotificationActions>(relaxUnitFun = true) {
        coEvery { turnOn() } coAnswers {
            on.value = true
            dataObserver.post(DataWriteEvent.PaymentNotificationsChanged)
        }
        coEvery { turnOff() } coAnswers {
            on.value = false
            dataObserver.post(DataWriteEvent.PaymentNotificationsChanged)
        }
    }
    private val accountCreator = mockk<AccountCreator>()
    private lateinit var viewModel: PaymentNotificationsViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val appPreferences = mockk<AppPreferences> {
            every { paymentsFromNotifications } returns on
            coEvery { tellPayments() } answers { tell }
            coEvery { setTellPayments(any()) } answers { tell = firstArg() }
            coEvery { paymentsHeardAt() } answers { heardAt }
        }
        val paymentReader = mockk<PaymentReader> {
            every { allowed() } answers { access }
            coEvery { isListening() } coAnswers { CompletableDeferred<Boolean>().also { questions += it }.await() }
        }
        viewModel = PaymentNotificationsViewModel(
            paymentsPageUseCase = PaymentsPageUseCase(
                paymentSourcesUseCase = mockk<PaymentSourcesUseCase> { coEvery { load() } answers { sources } },
                paymentNotificationListUseCase = mockk<PaymentNotificationListUseCase> {
                    coEvery { load() } answers { payments }
                },
                paymentReader = paymentReader,
                appPreferences = appPreferences,
                accountRepository = mockk<AccountRepository> { coEvery { findAll() } answers { accounts } },
                creditCardRepository = mockk<CreditCardRepository> {
                    coEvery { findAll() } returns persistentListOf(creditCard)
                },
                currencyRepository = mockk<CurrencyRepository> {
                    coEvery { getBaseCurrency() } returns AssetCode.EUR
                },
                phonePages = phone.pages,
                dispatchers = TestDispatchersProvider,
            ),
            shownBalancesUseCase = mockk<ShownBalancesUseCase> {
                coEvery { shownBalances(any()) } answers { firstArg<List<Account>>().associate { it.id to 10.0 } }
            },
            paymentNotificationActions = actions,
            paymentReader = paymentReader,
            tryItOut = tryItOut,
            phonePages = phone.pages,
            appPreferences = appPreferences,
            accountCreator = accountCreator,
            userWrites = UserWrites(toaster, mockk(relaxed = true)),
            dataObserver = dataObserver,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `before any app is chosen it says what it does`() {
        sources = emptyList()

        runComposeTest({ viewModel.uiState() }, actions = viewModel::onShown) {
            page shouldBe PaymentsPage.FirstTime
        }
        questions.shouldBeEmpty()
    }

    @Test
    fun `once they are, it's how it's going, with what each app or card pays from`() = page(viewModel::onShown) {
        on shouldBe true
        access shouldBe true
        added shouldBe 0
        notAdded shouldBe 1
        tellEachTime shouldBe true
        sources shouldBe this@PaymentNotificationsViewModelTest.sources
        accounts shouldContainExactly listOf(
            AccountChoice(checking, balance = 10.0, cards = persistentListOf(creditCard)),
            AccountChoice(payPal, balance = 10.0),
        )
        baseCurrency shouldBe "EUR"
    }

    @Test
    fun `an app whose account is gone is still there, to choose another`() {
        sources = listOf(PaymentSource("bank", "Bank", card = null, paidFrom = null))

        page {
            sources shouldBe this@PaymentNotificationsViewModelTest.sources
            accounts.map { it.account } shouldBe listOf(checking, payPal)
        }
    }

    @Test
    fun `an archived account isn't there to choose, unless something is paid from it`() {
        accounts = listOf(checking.copy(archived = true), payPal.copy(archived = true))
        sources = listOf(PaymentSource("bank", "Bank", null, PaysFrom(accounts[0], null, guessed = false)))
        // Every one is archived: there's still something to choose.
        page { this.accounts.map { it.account.id } shouldBe listOf(checking.id, payPal.id) }

        val inUse = payPal.copy(id = AccountId(UUID.randomUUID()))
        accounts = accounts + inUse
        page(viewModel::onShown) { this.accounts.map { it.account.id } shouldBe listOf(checking.id, inUse.id) }
    }

    @Test
    fun `whether it's listening is asked once the page is at the front, and it's checking meanwhile`() {
        // when: the page is behind another, as Back is held on that
        page { listening shouldBe null }
        questions.shouldBeEmpty()

        // when
        page(viewModel::onShown) { listening shouldBe null }

        // then
        questions.size shouldBe 1
        heardAt = Instant.parse("2026-12-24T21:49:00Z")
        page({ questions.last().complete(true) }) {
            listening shouldBe true
            heardAt shouldBe Instant.parse("2026-12-24T21:49:00Z")
        }
    }

    @Test
    fun `off, or not allowed by Android, it isn't asked`() {
        on.value = false
        page(viewModel::onShown) { on shouldBe false }

        on.value = true
        access = false
        page(viewModel::onShown) { access shouldBe false }

        questions.shouldBeEmpty()
    }

    @Test
    fun `back from Android's page, the access given there shows and it's asked`() {
        access = false
        page(viewModel::onShown, { click(OpenAccess) }, viewModel::onHidden, { access = true }, viewModel::onShown) {
            access shouldBe true
        }

        phone.opened shouldBe listOf("access")
        questions.size shouldBe 1
    }

    @Test
    fun `turned on, it's asked, and turned off and on again too`() {
        on.value = false
        page(viewModel::onShown, { click(SetOn(true)) }) { on shouldBe true }
        questions.size shouldBe 1

        page({ questions.last().complete(true) }, { click(SetOn(false)) }, { click(SetOn(true)) }) {
            on shouldBe true
            listening shouldBe null
        }
        questions.size shouldBe 2
    }

    @Test
    fun `back at the front it's asked again, and what it said last shows until it answers`() {
        page(viewModel::onShown, { questions.last().complete(false) }, viewModel::onHidden, viewModel::onShown) {
            listening shouldBe false
        }
        questions.size shouldBe 2

        page({ questions.last().complete(true) }) { listening shouldBe true }
    }

    @Test
    fun `left while it's being asked, it's asked again once it's back`() {
        page(viewModel::onShown, viewModel::onHidden) { listening shouldBe null }
        questions.size shouldBe 1

        page(viewModel::onShown, { questions.last().complete(true) }) { listening shouldBe true }
        questions.size shouldBe 2
    }

    @Test
    fun `a payment that comes in while the page is open is counted, and nothing is asked again`() {
        page(
            viewModel::onShown,
            { questions.last().complete(true) },
            { payments = payments.copy(notAdded = listOf(noAmount(), noAmount())) },
            { post(DataWriteEvent.PaymentNotificationsChanged) },
        ) {
            notAdded shouldBe 2
            listening shouldBe true
        }
        questions.size shouldBe 1
    }

    @Test
    fun `a payment that comes in after it said it wasn't listening has it asked again`() {
        page(
            viewModel::onShown,
            { questions.last().complete(false) },
            { post(DataWriteEvent.PaymentNotificationsChanged) },
            // Another while it's being asked changes nothing.
            { post(DataWriteEvent.TransactionsChanged) },
        ) {
            listening shouldBe false
        }
        questions.size shouldBe 2

        page({ questions.last().complete(true) }) { listening shouldBe true }
    }

    @Test
    fun `it tells each time only while Android lets Nivy notify`() {
        phone.canNotify = false
        page(viewModel::onShown) { tellEachTime shouldBe false }

        // when
        page({ click(SetTellEachTime(true)) }) { tellEachTime shouldBe false }
        verify(exactly = 1) { rootScreen.askToNotify() }

        // when: the person allows it
        page(viewModel::onHidden, { phone.canNotify = true }, viewModel::onShown) { tellEachTime shouldBe true }

        // when
        page({ click(SetTellEachTime(false)) }) { tellEachTime shouldBe false }
        page({ click(SetTellEachTime(true)) }) { tellEachTime shouldBe true }
        verify(exactly = 1) { rootScreen.askToNotify() }
    }

    @Test
    fun `a try says how it's going, one at a time, then it's asked whether it's listening`() {
        val arrives = CompletableDeferred<Unit>()
        coEvery { tryItOut.run() } coAnswers {
            arrives.await()
            TryIt.Read
        }
        page(viewModel::onShown, { questions.last().complete(false) }) { tryIt shouldBe null }

        page({ click(PaymentNotificationsEvent.TryIt) }, { click(PaymentNotificationsEvent.TryIt) }) {
            tryIt shouldBe TryIt.Waiting
        }
        coVerify(exactly = 1) { tryItOut.run() }

        page({ arrives.complete(Unit) }, { questions.last().complete(true) }) {
            tryIt shouldBe TryIt.Read
            listening shouldBe true
        }
        questions.size shouldBe 2
    }

    @Test
    fun `a try cut short by the switch is over, and there can be another`() {
        coEvery { tryItOut.run() } coAnswers { awaitCancellation() }
        page(viewModel::onShown, { click(PaymentNotificationsEvent.TryIt) }) { tryIt shouldBe TryIt.Waiting }

        page({ click(SetOn(false)) }, { click(SetOn(true)) }) { tryIt shouldBe null }

        page({ click(PaymentNotificationsEvent.TryIt) }) { tryIt shouldBe TryIt.Waiting }
        coVerify(exactly = 2) { tryItOut.run() }
    }

    @Test
    fun `what came of a try isn't told once the page was left, nor by one opened later`() {
        page(viewModel::onShown, { click(PaymentNotificationsEvent.TryIt) }) { tryIt shouldBe TryIt.Read }
        page(viewModel::onHidden, viewModel::onShown) { tryIt shouldBe null }

        setup()
        page(viewModel::onShown) { tryIt shouldBe null }
    }

    @Test
    fun `a try that needs the permission asks for it, and goes on once it's given`() {
        phone.canNotify = false
        page(viewModel::onShown, { click(PaymentNotificationsEvent.TryIt) }) { tryIt shouldBe TryIt.NeedsPermission }
        verify(exactly = 1) { rootScreen.askToNotify() }

        page(viewModel::onHidden, viewModel::onShown) { tryIt shouldBe TryIt.NeedsPermission }
        coVerify(exactly = 0) { tryItOut.run() }

        page(viewModel::onHidden, { phone.canNotify = true }, viewModel::onShown) { tryIt shouldBe TryIt.Read }
        coVerify(exactly = 1) { tryItOut.run() }
    }

    @Test
    fun `the permission given for something else tries nothing`() {
        phone.canNotify = false
        page(
            viewModel::onShown,
            { click(PaymentNotificationsEvent.TryIt) },
            { click(SetTellEachTime(true)) },
            viewModel::onHidden,
            { phone.canNotify = true },
            viewModel::onShown,
        ) {
            tryIt shouldBe null
            tellEachTime shouldBe true
        }
        coVerify(exactly = 0) { tryItOut.run() }
    }

    @Test
    fun `an app's account and a card's are kept as each one's own`() {
        page(
            { click(ChooseAccount(sources[0], payPal, creditCard = null)) },
            { click(ChooseAccount(sources[1], checking, creditCard)) },
        ) {}

        coVerify(exactly = 1) { actions.setAppAccount("bank", payPal.id, null) }
        coVerify(exactly = 1) { actions.setCardAccount("0932", checking.id, creditCard.id) }
    }

    @Test
    fun `an account made for it is there to choose`() {
        val made = payPal.copy(id = AccountId(UUID.randomUUID()))
        coEvery { accountCreator.createAccount(any(), any()) } coAnswers {
            accounts = accounts + made
            secondArg<suspend () -> Unit>()()
        }

        page({ click(CreateAccount(mockk())) }) { this.accounts.last().account shouldBe made }
    }

    @Test
    fun `each row that leads to the phone's own pages opens its own`() {
        page({ click(OpenAccess) }, { click(OpenAppInfo) }, { click(KeepAwake) }) {}

        phone.opened shouldBe listOf("access", "app info", "battery")
    }

    @Test
    fun `a change the database can't take says so, and the page stays as it was`() {
        coEvery { actions.turnOff() } throws SQLiteException("database or disk is full")

        page(viewModel::onShown, { click(SetOn(false)) }) { on shouldBe true }

        coVerify { toaster.show(R.string.msg_change_not_saved, any()) }
    }

    @Test
    fun `turned off as the page is left, it's turned off whole`() {
        val halfway = CompletableDeferred<Unit>()
        var told = false
        coEvery { actions.turnOff() } coAnswers {
            halfway.await()
            told = true
        }

        page({ click(SetOn(false)) }, { viewModel.viewModelScope.cancel() }, { halfway.complete(Unit) }) {}

        told shouldBe true
    }

    private fun click(event: PaymentNotificationsEvent) = viewModel.onEvent(PaymentsPageEvent(rootScreen, event))

    private fun post(event: DataWriteEvent) {
        viewModel.viewModelScope.launch { dataObserver.post(event) }
    }

    /** Does [steps] in turn on the page that's set up, which then [says] what's expected. */
    private fun page(vararg steps: () -> Unit, says: PaymentsPage.SetUp.() -> Unit) =
        runComposeTest({ viewModel.uiState() }, actions = { steps.forEach { it() } }) {
            page.shouldBeInstanceOf<PaymentsPage.SetUp>().says()
        }

    private fun noAmount() = NotAddedFromNotification(
        id = UUID.randomUUID(),
        why = Why.NoAmount,
        app = "Postepay",
        time = Instant.parse("2026-12-22T18:20:00Z"),
        amount = null,
        currency = null,
        shop = null,
    )

    private class Phone {
        var canNotify = true
        val opened = mutableListOf<String>()
        val pages = mockk<PhonePages> {
            every { samsung } returns true
            every { fromFile } returns false
            every { canNotify() } answers { canNotify }
            every { openAccess(any()) } answers { opened += "access" }
            every { openAppInfo(any()) } answers { opened += "app info" }
            every { openBattery(any()) } answers { opened += "battery" }
        }
    }
}
