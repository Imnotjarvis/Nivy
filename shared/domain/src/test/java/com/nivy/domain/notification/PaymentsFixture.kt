package com.nivy.domain.notification

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.DataObserver
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.fake.FakeCategoryDao
import com.nivy.data.db.dao.fake.FakeCreditCardDao
import com.nivy.data.db.dao.fake.FakeKnownShopDao
import com.nivy.data.db.dao.fake.FakePaymentNotificationDao
import com.nivy.data.db.dao.fake.FakePaymentSourceDao
import com.nivy.data.db.entity.AccountEntity
import com.nivy.data.db.entity.CategoryEntity
import com.nivy.data.db.entity.CreditCardEntity
import com.nivy.data.db.entity.PaymentNotificationEntity
import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Transaction
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.PaymentNotificationRepository
import com.nivy.data.repository.fake.fakeRepositoryMemoFactory
import com.nivy.data.repository.mapper.CategoryMapper
import com.nivy.data.repository.mapper.CreditCardMapper
import com.nivy.domain.UndoOffers
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.paymentreader.Handed
import com.nivy.paymentreader.NotificationText
import com.nivy.paymentreader.PaymentNotificationReader
import com.nivy.paymentreader.Reading
import com.nivy.wallet.domain.logic.SmartTitleSuggestionsLogic
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import java.time.Instant
import java.util.UUID

/**
 * The real use cases of payments from notifications, over in-memory DAOs, with euros as the base
 * currency. [now] is the clock, which a test can move.
 */
internal class PaymentsFixture {
    var now: Instant = Noon
    val numbers = HomeNumbers()
    val dataObserver = DataObserver()
    val preferences = AppPreferences(InMemoryDataStore()).also { runBlocking { it.setBaseCurrency("EUR") } }
    val rows = FakePaymentNotificationDao()
    val sources = FakePaymentSourceDao()
    val shops = FakeKnownShopDao()
    val phone = FakeReaderOnPhone()
    val undoOffers = UndoOffers(dataObserver)

    /** How many transactions, notifications kept and known shops there were as each database transaction ended. */
    val landed = mutableListOf<Triple<Int, Int, Int>>()

    /** What else happens just before the next database transaction starts. */
    var asOneStarts: (() -> Unit)? = null

    private val cardDao = FakeCreditCardDao()
    private val categoryDao = FakeCategoryDao()
    private val timeProvider = mockk<TimeProvider> { every { utcNow() } answers { now } }
    private val repository = PaymentNotificationRepository(
        paymentNotificationDao = rows,
        writePaymentNotificationDao = rows,
        paymentSourceDao = sources,
        writePaymentSourceDao = sources,
        knownShopDao = shops,
        writeKnownShopDao = shops,
        dispatchersProvider = TestDispatchersProvider,
    )
    private val creditCards = CreditCardRepository(
        creditCardDao = cardDao,
        writeCreditCardDao = cardDao,
        mapper = CreditCardMapper(),
        dispatchersProvider = TestDispatchersProvider,
    )
    private val databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R {
            // As a real one lets something else run before it starts.
            yield()
            asOneStarts?.also { asOneStarts = null }?.invoke()
            return block().also { landed += Triple(transactions().size, kept().size, shops.findAll().size) }
        }
    }
    val categories = CategoryRepository(
        mapper = CategoryMapper(),
        writeCategoryDao = categoryDao,
        categoryDao = categoryDao,
        dispatchersProvider = TestDispatchersProvider,
        memoFactory = fakeRepositoryMemoFactory(),
    )
    val knownShops = KnownShops(
        repository = repository,
        transactionRepository = numbers.transactions,
        categoryRepository = categories,
        titleSuggestions = SmartTitleSuggestionsLogic(numbers.transactionDao, categories),
    )
    val keptNotifications = KeptNotifications(repository, numbers.transactions, timeProvider)
    private val paysFrom = PaysFromUseCase(
        accountRepository = numbers.accounts,
        creditCardRepository = creditCards,
        transactionRepository = numbers.transactions,
        timeProvider = timeProvider,
        dispatchers = TestDispatchersProvider,
    )
    private val notificationTransactions = NotificationTransactions(
        transactionRepository = numbers.transactions,
        creditCardChargeUseCase = CreditCardChargeUseCase(creditCards, TestTimeConverter()),
        exchangeUseCase = numbers.exchange,
    )
    private val oneAtATime = OneAtATime()

    val reader = PaymentReader(phone, repository, preferences, dataObserver, timeProvider)
    val capture = CapturePaymentNotificationUseCase(
        repository = repository,
        keptNotifications = keptNotifications,
        paysFromUseCase = paysFrom,
        paymentInNivyUseCase = PaymentInNivyUseCase(numbers.transactions, timeProvider, TestTimeConverter()),
        transactions = notificationTransactions,
        knownShops = knownShops,
        accountRepository = numbers.accounts,
        appPreferences = preferences,
        databaseTransaction = databaseTransaction,
        oneAtATime = oneAtATime,
        dataObserver = dataObserver,
        timeProvider = timeProvider,
    )
    val actions = PaymentNotificationActions(
        repository = repository,
        keptNotifications = keptNotifications,
        paysFromUseCase = paysFrom,
        transactions = notificationTransactions,
        transactionRepository = numbers.transactions,
        accountRepository = numbers.accounts,
        currencyRepository = CurrencyRepository(preferences, TestDispatchersProvider),
        knownShops = knownShops,
        appPreferences = preferences,
        paymentReader = reader,
        undoOffers = undoOffers,
        databaseTransaction = databaseTransaction,
        oneAtATime = oneAtATime,
        dataObserver = dataObserver,
        timeProvider = timeProvider,
    )
    val list = PaymentNotificationListUseCase(keptNotifications, timeProvider)
    val paymentSources = PaymentSourcesUseCase(repository, paysFrom, timeProvider)

    suspend fun transactions(): List<Transaction> = numbers.transactions.findAll()

    /** What's kept of the notifications, the newest first. */
    suspend fun kept(): List<PaymentNotificationEntity> = rows.findSince(Instant.EPOCH)

    /** An app chosen and given [account], or still on it by a guess, with reading on. */
    suspend fun chosen(app: String, account: Account, creditCard: CreditCardId? = null, guessed: Boolean = false) {
        preferences.setPaymentsFromNotifications(true)
        sources.save(
            PaymentSourceEntity(
                kind = PaymentSourceEntity.App,
                id = app,
                name = nameOf(app),
                accountId = account.id.value,
                creditCardId = creditCard?.value,
                guessed = guessed,
            )
        )
    }

    suspend fun creditCardAccount(name: String): Account {
        val entity = AccountEntity(name = name, currency = "EUR", color = 0, type = AccountType.CREDIT_CARD)
        numbers.accountDao.save(entity)
        return checkNotNull(numbers.accounts.findById(AccountId(entity.id)))
    }

    /** A card of [account]'s whose month ends with the month, and that's charged on [chargeDay]. */
    suspend fun creditCard(account: Account, name: String, chargeDay: Int): CreditCardId {
        val card = CreditCardEntity(
            accountId = account.id.value,
            name = name,
            chargeDay = chargeDay,
            statementClosingDay = null,
            creditLimit = null,
            id = UUID.randomUUID(),
        )
        cardDao.saveMany(listOf(card))
        return CreditCardId(card.id)
    }

    /** A category that [shops]' transactions are in, one long ago each. */
    suspend fun category(name: String, account: Account, vararg shops: String): UUID {
        val category = CategoryEntity(name = name, color = 0)
        categoryDao.save(category)
        val longAgo = expense(account, 1.0, Instant.parse("2025-01-01T10:00:00Z"))
        shops.forEach { shop ->
            numbers.transactionDao.save(longAgo.copy(id = UUID.randomUUID(), title = shop, categoryId = category.id))
        }
        return category.id
    }

    fun expense(account: Account, amount: Double, at: Instant) = TransactionEntity(
        accountId = account.id.value,
        type = TransactionType.EXPENSE,
        amount = amount,
        dateTime = at,
    )

    /** What [app] posted, as the reader hands it over. */
    suspend fun capture(
        app: String,
        text: String,
        title: String = nameOf(app),
        at: Instant = now,
        key: String = "$app|$title|$text|$at",
    ): PaymentAdded? = capture.capture(handed(app, text, title, at, key))

    fun handed(app: String, text: String, title: String = nameOf(app), at: Instant = now, key: String = "$at"): Handed {
        val said = NotificationText(app, nameOf(app), title, text)
        return when (val reading = PaymentNotificationReader.read(said, HiddenText)) {
            is Reading.Ignored -> Handed.NotAdded(app, at, key.hashCode(), reading.why)
            is Reading.Money ->
                Handed.Payment(app, at, key.hashCode(), "$title\n$text".hashCode() and Short.MAX_VALUE.toInt(), reading)
        }
    }

    companion object {
        val Noon: Instant = Instant.parse("2026-11-27T12:00:00Z")
        const val HiddenText = "Sensitive notification content hidden"
        const val IntesaApp = "test.bank.intesa"
        const val RevolutApp = "test.bank.revolut"
        const val Wallet = PaymentNotificationReader.GoogleWallet
        const val PayPal = "com.paypal.android.p2pmobile"

        fun nameOf(app: String) = when (app) {
            IntesaApp -> "Intesa Sanpaolo"
            RevolutApp -> "Revolut"
            Wallet -> "Google Wallet"
            PayPal -> "PayPal"
            else -> app
        }
    }
}

/** A phone from Android 11 that lets the reader read, and does nothing by itself. */
internal class FakeReaderOnPhone : ReaderOnPhone {
    override var available = true
    var lets = true
    var toldApps = 0
    var startedAgain = 0

    /** What the reader does when it's asked whether it's listening, and when it's started again. */
    var onPing: () -> Unit = {}
    var onStartAgain: () -> Unit = {}

    override fun allowed(): Boolean = lets

    override fun tellAppsChanged() {
        toldApps++
    }

    override fun ping() = onPing()

    override fun startAgain() {
        startedAgain++
        onStartAgain()
    }
}

private class InMemoryDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())

    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        transform(state.value).also { state.value = it }
}
