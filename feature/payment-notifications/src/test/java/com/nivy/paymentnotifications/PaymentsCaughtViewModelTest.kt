package com.nivy.paymentnotifications

import android.database.sqlite.SQLiteException
import androidx.lifecycle.viewModelScope
import com.nivy.base.SaveHaptics
import com.nivy.base.Toaster
import com.nivy.base.model.TransactionType
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import com.nivy.domain.UserWrites
import com.nivy.domain.notification.AddResult
import com.nivy.domain.notification.AddedFromNotification
import com.nivy.domain.notification.NotAddedFromNotification
import com.nivy.domain.notification.PaymentNotificationActions
import com.nivy.domain.notification.PaymentNotificationListUseCase
import com.nivy.domain.notification.PaymentsFromNotifications
import com.nivy.domain.notification.Why
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.PaymentsCaughtScreen
import com.nivy.navigation.SettingsScreen
import com.nivy.paymentnotifications.PaymentsCaughtEvent.Add
import com.nivy.paymentreader.MoneyWay
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** What the last 30 days say of each payment, and what adding one that wasn't comes to. */
@OptIn(ExperimentalCoroutinesApi::class)
class PaymentsCaughtViewModelTest {
    private val time = Instant.parse("2026-12-23T18:20:00Z")
    private var payments = PaymentsFromNotifications(added = emptyList(), notAdded = emptyList())

    private val dataObserver = DataObserver()
    private val actions = mockk<PaymentNotificationActions>(relaxUnitFun = true)
    private val undoOffers = UndoOffers(dataObserver)
    private val toaster = mockk<Toaster>(relaxed = true)
    private val haptics = mockk<SaveHaptics>(relaxed = true)
    private val nav = Navigation().apply {
        navigateTo(SettingsScreen)
        navigateTo(PaymentsCaughtScreen)
    }
    private lateinit var viewModel: PaymentsCaughtViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = PaymentsCaughtViewModel(
            paymentNotificationListUseCase = mockk<PaymentNotificationListUseCase> {
                coEvery { load() } answers { payments }
            },
            paymentNotificationActions = actions,
            undoOffers = undoOffers,
            userWrites = UserWrites(toaster, haptics),
            saveHaptics = haptics,
            nav = nav,
            dataObserver = dataObserver,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `each reason a payment wasn't added for has words of its own, and one without any was taken back`() {
        payments = payments.copy(notAdded = Why.entries.map { notAdded(why = it) } + notAdded(why = null))

        page {
            notAdded.map { it.why.name } shouldBe Why.entries.map { it.name } + WhyNotAdded.TakenBack.name
            notAdded.map { it.why }.distinct().size shouldBe WhyNotAdded.entries.size
        }
    }

    @Test
    fun `one that wasn't added says what the notification did`() {
        payments = payments.copy(
            notAdded = listOf(
                notAdded(Why.MoneyIn, 25.0, "EUR", "Mario Rossi", MoneyWay.Received),
                notAdded(Why.SentToPerson, 25.0, "EUR", "Mario Rossi", MoneyWay.Sent),
                // A sign that several currencies share.
                notAdded(Why.OtherCurrency, 50.0, "$", "Apple", MoneyWay.Spent),
                notAdded(Why.NoAmount),
            )
        )

        page {
            notAdded.map { it.party } shouldBe listOf(Party.Sender, Party.Receiver, Party.Shop, Party.Shop)
            notAdded.map { it.amount } shouldBe listOf(25.0, 25.0, 50.0, null)
            notAdded.map { it.currency } shouldBe listOf("EUR", "EUR", "$", null)
            notAdded.map { it.shop } shouldBe listOf("Mario Rossi", "Mario Rossi", "Apple", null)
        }
    }

    @Test
    fun `one that was added shows as its transaction is now, below zero but for an income`() {
        val expense = expense()
        payments = payments.copy(
            added = listOf(
                added(expense, otherApp = "Intesa Sanpaolo"),
                added(income()),
                added(cash()),
            )
        )

        page {
            added.first() shouldBe AddedPayment(
                id = expense.id.value,
                transactionId = expense.id.value,
                shop = "Esselunga",
                app = "Google Wallet",
                otherApp = "Intesa Sanpaolo",
                time = time,
                amount = -23.4,
                currency = "EUR",
            )
            added.map { it.amount } shouldBe listOf(-23.4, 23.4, -23.4)
            added.last().shop shouldBe null
        }
    }

    @Test
    fun `one that was added goes by the shop its notification named, whatever its title is now`() {
        val titled = expense()
        payments = payments.copy(
            added = listOf(
                added(titled, shop = "The Lion Pub"),
                added(titled.copy(title = null), shop = "The Lion Pub"),
                added(titled, shop = null),
            )
        )

        page {
            added.map { it.shop } shouldBe listOf("The Lion Pub", "The Lion Pub", "Esselunga")
        }
    }

    @Test
    fun `a payment that comes in while the page is open shows`() = page({
        payments = payments.copy(added = listOf(added(expense())))
        post(DataWriteEvent.PaymentNotificationsChanged)
    }) {
        added.size shouldBe 1
    }

    @Test
    fun `one added moves among those added, and can be undone`() {
        // given
        val refused = notAdded(Why.LikelyRepeat, 23.4, "EUR", "Esselunga", MoneyWay.Spent)
        val transaction = expense()
        payments = payments.copy(notAdded = listOf(refused))
        coEvery { actions.add(refused.id) } coAnswers {
            payments = PaymentsFromNotifications(listOf(added(transaction, id = refused.id)), notAdded = emptyList())
            dataObserver.post(DataWriteEvent.PaymentNotificationsChanged)
            AddResult.Added
        }

        // when
        page({ viewModel.onEvent(Add(refused.id)) }) {
            // then
            notAdded.size shouldBe 0
            added.map { it.id } shouldBe listOf(refused.id)
        }
        verify(exactly = 1) { haptics.ended(saved = true) }
        val offer = undoOffers.current.value.shouldNotBeNull()
        offer.done shouldBe Undoable.QuickAdded(transaction)

        // when
        page({ viewModel.viewModelScope.launch { undoOffers.accept(offer) } }) {}

        // then
        coVerify(exactly = 1) { actions.undo(refused.id) }
    }

    @Test
    fun `one that lacks something opens the editor filled in, at its time, and adds nothing yet`() {
        // given
        val food = CategoryId(UUID.randomUUID())
        val fillIn = AddResult.FillIn(
            id = UUID.randomUUID(),
            time = time,
            type = TransactionType.EXPENSE,
            account = PaymentsSample.Checking.id,
            creditCard = PaymentsSample.Card.id,
            amount = null,
            title = "Apple",
            category = food,
        )
        coEvery { actions.add(fillIn.id) } returns fillIn

        // when
        page({ viewModel.onEvent(Add(fillIn.id)) }) {}

        // then
        nav.currentScreen shouldBe EditTransactionScreen(
            initialTransactionId = null,
            type = TransactionType.EXPENSE,
            accountId = PaymentsSample.Checking.id.value,
            categoryId = food.value,
            title = "Apple",
            amount = null,
            creditCardId = PaymentsSample.Card.id.value,
            time = time,
            paymentNotificationId = fillIn.id,
        )
        verify(exactly = 0) { haptics.ended(any()) }
        undoOffers.current.value.shouldBeNull()
    }

    @Test
    fun `the editor doesn't open over the page the person has gone to meanwhile`() {
        // given
        val read = CompletableDeferred<AddResult>()
        coEvery { actions.add(any()) } coAnswers { read.await() }
        val id = UUID.randomUUID()

        // when
        page({ viewModel.onEvent(Add(id)) }, { nav.back() }, {
            read.complete(AddResult.FillIn(id, time, TransactionType.EXPENSE, null, null, null, null, null))
        }) {}

        // then
        nav.currentScreen shouldBe SettingsScreen
    }

    @Test
    fun `one that's gone meanwhile leaves the page`() {
        // given
        val gone = notAdded(Why.NoAmount)
        payments = payments.copy(notAdded = listOf(gone))
        coEvery { actions.add(gone.id) } coAnswers {
            payments = payments.copy(notAdded = emptyList())
            AddResult.Nothing
        }

        // when
        page({ viewModel.onEvent(Add(gone.id)) }) {
            // then
            notAdded.size shouldBe 0
        }
        nav.currentScreen shouldBe PaymentsCaughtScreen
    }

    @Test
    fun `one the database can't take says so, and offers no undo`() {
        // given
        val repeat = notAdded(Why.LikelyRepeat)
        payments = payments.copy(notAdded = listOf(repeat))
        coEvery { actions.add(repeat.id) } throws SQLiteException("database or disk is full")

        // when
        page({ viewModel.onEvent(Add(repeat.id)) }) {
            // then
            notAdded.map { it.id } shouldBe listOf(repeat.id)
        }
        coVerify(exactly = 1) { toaster.show(R.string.msg_change_not_saved, any()) }
        verify(exactly = 1) { haptics.ended(saved = false) }
        undoOffers.current.value.shouldBeNull()
    }

    @Test
    fun `tapped twice it's added once, and to its end though the page is left`() {
        // given
        val transaction = expense()
        val id = transaction.id.value
        val written = CompletableDeferred<Unit>()
        coEvery { actions.add(id) } coAnswers {
            written.await()
            payments = payments.copy(added = listOf(added(transaction)))
            AddResult.Added
        }

        // when
        page(
            { viewModel.onEvent(Add(id)) },
            { viewModel.onEvent(Add(id)) },
            { viewModel.viewModelScope.cancel() },
            { written.complete(Unit) },
        ) {}

        // then
        coVerify(exactly = 1) { actions.add(id) }
        verify(exactly = 1) { haptics.ended(saved = true) }
        undoOffers.current.value?.done shouldBe Undoable.QuickAdded(transaction)
    }

    private fun post(event: DataWriteEvent) {
        viewModel.viewModelScope.launch { dataObserver.post(event) }
    }

    /** Does [steps] in turn on the page, which then [says] what's expected. */
    private fun page(vararg steps: () -> Unit, says: CaughtPage.() -> Unit) =
        runComposeTest({ viewModel.uiState() }, actions = { steps.forEach { it() } }) { page.shouldNotBeNull().says() }

    private fun notAdded(
        why: Why?,
        amount: Double? = null,
        currency: String? = null,
        shop: String? = null,
        way: MoneyWay? = null,
    ) = NotAddedFromNotification(UUID.randomUUID(), why, app = "Postepay", time, amount, currency, shop, way)

    private fun added(
        transaction: Transaction,
        id: UUID = transaction.id.value,
        otherApp: String? = null,
        shop: String? = null,
    ) = AddedFromNotification(id, app = "Google Wallet", otherApp, time, shop, transaction)

    private val value = PositiveValue(PositiveDouble.unsafe(23.4), AssetCode.EUR)
    private val metadata = TransactionMetadata(
        recurringRuleId = null,
        paidForDateTime = null,
        loanRecordId = null,
        purchaseDateTime = null,
    )

    private fun expense() = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = NotBlankTrimmedString.unsafe("Esselunga"),
        description = null,
        category = null,
        time = time,
        settled = true,
        metadata = metadata,
        value = value,
        account = PaymentsSample.Checking.id,
    )

    private fun income() = Income(
        id = TransactionId(UUID.randomUUID()),
        title = NotBlankTrimmedString.unsafe("Mario Rossi"),
        description = null,
        category = null,
        time = time,
        settled = true,
        metadata = metadata,
        value = value,
        account = PaymentsSample.Checking.id,
    )

    private fun cash() = Transfer(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = time,
        settled = true,
        metadata = metadata,
        fromAccount = PaymentsSample.Checking.id,
        fromValue = value,
        toAccount = PaymentsSample.PayPal.id,
        toValue = value,
    )
}
