package com.nivy.domain.notification

import com.nivy.base.model.TransactionType
import com.nivy.base.time.TimeProvider
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.entity.PaymentNotificationEntity
import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.CategoryId
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.TransactionId
import com.nivy.data.model.getFromValue
import com.nivy.data.model.pickable
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.PaymentNotificationRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import com.nivy.paymentreader.MoneyWay
import com.nivy.paymentreader.inCents
import com.nivy.wallet.domain.pure.account.startingAccount
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/** What came of adding by hand a payment that wasn't added by itself. */
sealed interface AddResult {
    /** It's added, or was already. */
    data object Added : AddResult

    /**
     * It lacks something only the person knows: the transaction editor starts with what there is, and
     * saves it ([PaymentNotificationActions.addedAs]) for the notification [id], posted at [time].
     *
     * @property account the one the editor starts on when the app has none to pay from any more; null
     * without any.
     * @property amount in the account's currency; null when the notification had none, or in another one.
     */
    data class FillIn(
        val id: UUID,
        val time: Instant,
        val type: TransactionType,
        val account: AccountId?,
        val creditCard: CreditCardId?,
        val amount: Double?,
        val title: String?,
        val category: CategoryId?,
    ) : AddResult

    /** There's nothing to add: it was refused or is on hold, or it's gone from what's kept. */
    data object Nothing : AddResult
}

/**
 * What a person does with the payments read from notifications: takes one back, adds one that wasn't,
 * says what an app or a card pays from, chooses the apps, and turns reading them on and off.
 */
class PaymentNotificationActions @Inject constructor(
    private val repository: PaymentNotificationRepository,
    private val keptNotifications: KeptNotifications,
    private val paysFromUseCase: PaysFromUseCase,
    private val transactions: NotificationTransactions,
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val currencyRepository: CurrencyRepository,
    private val knownShops: KnownShops,
    private val appPreferences: AppPreferences,
    private val paymentReader: PaymentReader,
    private val undoOffers: UndoOffers,
    private val databaseTransaction: DatabaseTransaction,
    private val oneAtATime: OneAtATime,
    private val dataObserver: DataObserver,
    private val timeProvider: TimeProvider,
) {
    /**
     * Deletes the transaction the notification [id] added. It's kept as undone, for its repeats and the
     * other app's copy to stay out too, and [add] adds it again.
     */
    suspend fun undo(id: UUID) {
        val undone = alone {
            val added = keptNotifications.findById(id)?.takeIf { it.outcome == Outcome.Added }
            if (added != null) {
                added.transaction?.let { transactionRepository.deleteById(it.id) }
                repository.save(added.row.copy(outcome = Outcome.Undone.name, transactionId = null))
            }
            added != null
        }
        if (undone) tell(transactionsChanged = true)
    }

    /**
     * Adds the payment of the notification [id] that wasn't, or was taken back: money received as an
     * income, money spent or sent as an expense, from another currency at the day's rate. One that
     * lacks something is for the editor to fill in, and nothing changes until it's saved.
     */
    suspend fun add(id: UUID): AddResult {
        val result = alone {
            val kept = keptNotifications.findById(id)
            when {
                kept == null || kept.outcome == Outcome.SamePayment -> AddResult.Nothing
                // A second tap.
                kept.outcome == Outcome.Added -> AddResult.Added
                kept.outcome == Outcome.NotAdded && kept.why in NotPaid -> AddResult.Nothing
                else -> add(kept.row)
            }
        }
        if (result == AddResult.Added) tell(transactionsChanged = true)
        return result
    }

    private suspend fun add(row: PaymentNotificationEntity): AddResult {
        val from = paysFromUseCase.find(repository.findSources(), row.packageName, row.card)
        val account = from?.account ?: editorStartsOn()
        val asset = account?.asset ?: currencyRepository.getBaseCurrency()
        val money = row.money()
        val value = money?.let { transactions.valueIn(asset, it) }
        val way = money?.way
        val income = way == MoneyWay.Received
        val shop = row.merchant?.let { knownShops.titleOf(it, row.wrongMatch(), income) }
        if (from == null || value == null || way !in AddedAtOnce) {
            return AddResult.FillIn(
                id = row.id,
                time = row.postTime,
                type = when (way) {
                    MoneyWay.Received -> TransactionType.INCOME
                    MoneyWay.Cash -> TransactionType.TRANSFER
                    MoneyWay.Spent, MoneyWay.Sent, null -> TransactionType.EXPENSE
                },
                account = account?.id,
                creditCard = from?.creditCard?.id.takeUnless { income },
                amount = value?.amount?.value,
                title = shop?.title,
                category = shop?.category,
            )
        }
        val transaction = transactions.add(value, shop, row.postTime, from, income)
        saveAdded(row.copy(guessedAccount = from.account.id.value.takeIf { from.guessed }), transaction.id)
        return AddResult.Added
    }

    // As a new transaction does without an account given: the amount has to be in its currency.
    private suspend fun editorStartsOn(): Account? {
        val accounts = accountRepository.findAll()
        return accounts.pickable().ifEmpty { accounts }
            .startingAccount(appPreferences.lastSelectedAccountId()?.let(UUID::fromString))
    }

    /**
     * Runs [save], with which the editor that [AddResult.FillIn] opened for the notification [id] saves it as
     * [transactionId]. The other app's notification may have added the payment by itself meanwhile: the
     * person's stays, alone.
     */
    suspend fun addedAs(id: UUID, transactionId: TransactionId, save: suspend () -> Unit) {
        val deleted = alone {
            save()
            val kept = keptNotifications.findById(id)?.takeIf { it.outcome != Outcome.Added } ?: return@alone null
            val listed = if (kept.outcome == Outcome.SamePayment) listedFor(kept) else kept
            val automatic = listed?.transaction?.takeIf { it.id != transactionId }
            automatic?.let { transactionRepository.deleteById(it.id) }
            listed?.let { saveAdded(it.row.withAmountOf(transactionId).copy(guessedAccount = null), transactionId) }
            automatic != null
        }
        if (deleted != null) tell(transactionsChanged = deleted)
    }

    private suspend fun listedFor(kept: KeptNotification) = kept.row.about?.let { keptNotifications.findById(it) }

    private suspend fun saveAdded(row: PaymentNotificationEntity, transactionId: TransactionId) {
        // Deleted a moment ago, it could still be brought back beside this one.
        undoOffers.current.value
            ?.takeIf { (it.done as? Undoable.DeletedTransaction)?.transaction?.id?.value == row.transactionId }
            ?.let(undoOffers::withdraw)
        repository.save(
            row.copy(outcome = Outcome.Added.name, why = null, about = null, transactionId = transactionId.value)
        )
        knownShops.learnFrom(row.id, row.wrongMatch())
    }

    // The transaction entered by hand it was taken for, wrongly, as a person adds it after all.
    private fun PaymentNotificationEntity.wrongMatch(): UUID? = transactionId.takeIf { why == Why.AddedByHand.name }

    // The amount the person gave to one that came without, or in another currency: the other app's
    // notification of the same payment is known by it, or by the one it came with.
    private suspend fun PaymentNotificationEntity.withAmountOf(id: TransactionId): PaymentNotificationEntity {
        val value = transactionRepository.findById(id)?.getFromValue()
        return if (value == null || value.asset.code == currency || counterpartCents != null) {
            this
        } else {
            copy(
                cents = value.amount.value.inCents(),
                currency = value.asset.code,
                counterpartCents = cents,
                counterpartCurrency = currency,
            )
        }
    }

    /**
     * Pays the payments of the app [packageName] from [account], or its [creditCard]: from now on, and
     * those of the last 30 days whose account was a guess.
     */
    suspend fun setAppAccount(packageName: String, account: AccountId, creditCard: CreditCardId?) {
        val moved = alone {
            repository.findSources().find { it.kind == PaymentSourceEntity.App && it.id == packageName }
                ?.let { payFrom(it.copy(accountId = account.value, creditCardId = creditCard?.value, guessed = false)) }
        }
        if (moved != null) tell(transactionsChanged = moved)
    }

    /**
     * Pays the payments made with [card], by its last four digits, from [account], or its [creditCard]:
     * from now on, and those of the last 30 days whose account was a guess.
     */
    suspend fun setCardAccount(card: String, account: AccountId, creditCard: CreditCardId?) {
        val moved = alone {
            val before = repository.findSources().find { it.kind == PaymentSourceEntity.Card && it.id == card }
            val seen = repository.findSince(timeProvider.utcNow() - PaymentsKeptFor)
                .firstOrNull { it.card == card && isWallet(it.packageName) }
            payFrom(
                PaymentSourceEntity(
                    kind = PaymentSourceEntity.Card,
                    id = card,
                    name = seen?.appName ?: before?.name,
                    accountId = account.value,
                    creditCardId = creditCard?.value,
                )
            )
        }
        tell(transactionsChanged = moved)
    }

    // Saves the [source], and moves to what it pays from the payments it tells of that are still where a
    // guess put them. True when any moved. A later change of mind moves them again: they stay guesses.
    private suspend fun payFrom(source: PaymentSourceEntity): Boolean {
        repository.saveSource(source)
        val sources = repository.findSources()
        val from = paysFromUseCase.find(source, guessed = false) ?: return false
        val kept = keptNotifications.findSince(timeProvider.utcNow() - PaymentsKeptFor)
        return kept.filter { it.transaction != null && source == sources.sourceOf(it, kept) }
            .filter { transactions.move(it, from) }
            .onEach { repository.save(it.row.copy(guessedAccount = source.accountId)) }
            .isNotEmpty()
    }

    // What says where the [payment] is paid from: its own app or card, or the other app's that told of it
    // too, whichever a person has given an account; else its own guess.
    private fun List<PaymentSourceEntity>.sourceOf(
        payment: KeptNotification,
        kept: List<KeptNotification>,
    ): PaymentSourceEntity? {
        val copies = kept.filter { it.outcome == Outcome.SamePayment && it.row.about == payment.row.id }
        return (listOf(payment) + copies).firstNotNullOfOrNull { knownSource(it.row.packageName, it.row.card) }
            ?: sourceOf(payment.row.packageName, payment.row.card)
    }

    /**
     * Reads the payments of [apps] alone, by package name, each with its name. Those chosen before keep
     * their account, and a new one starts on what the person pays with most. The wallets' cards go with
     * the last wallet. Without any app, reading is turned off.
     */
    suspend fun choose(apps: Map<String, String>) {
        val sources = repository.findSources()
        val (cards, chosen) = sources.partition { it.kind == PaymentSourceEntity.Card }
        val leftOut = chosen.filter { it.id !in apps } + if (apps.keys.any(::isWallet)) emptyList() else cards
        val new = apps - chosen.mapTo(HashSet()) { it.id }
        val usual = if (new.isEmpty()) null else paysFromUseCase.usual()
        databaseTransaction.run {
            leftOut.forEach { repository.deleteSource(it.kind, it.id) }
            chosen.forEach { app -> apps[app.id]?.let { repository.saveSource(app.copy(name = it)) } }
            new.forEach { (packageName, name) ->
                repository.saveSource(
                    PaymentSourceEntity(
                        kind = PaymentSourceEntity.App,
                        id = packageName,
                        name = name,
                        // Without any account yet, one that isn't there: its page asks for one.
                        accountId = usual?.account?.id?.value ?: UUID.randomUUID(),
                        creditCardId = usual?.creditCard?.id?.value,
                        guessed = true,
                    )
                )
            }
        }
        if (apps.isEmpty()) {
            turnOff()
        } else {
            readAgain()
            tell(transactionsChanged = false)
        }
    }

    /** Starts reading the chosen apps' notifications, if any is chosen: it still needs Android's access. */
    suspend fun turnOn() {
        if (repository.findSources().none { it.kind == PaymentSourceEntity.App }) return
        appPreferences.setPaymentsFromNotifications(true)
        readAgain()
        tell(transactionsChanged = false)
    }

    /** Stops reading them. The apps stay chosen, and the last 30 days' payments listed. */
    suspend fun turnOff() {
        appPreferences.setPaymentsFromNotifications(false)
        keptNotifications.deleteOld()
        paymentReader.appsChanged()
        tell(transactionsChanged = false)
    }

    // Started again first: one that stopped by itself doesn't hear that the apps changed.
    private fun readAgain() {
        paymentReader.listenAgain()
        paymentReader.appsChanged()
    }

    // A payment and what's kept of its notification change together, or neither does.
    private suspend fun <T> alone(change: suspend () -> T): T = oneAtATime.run { databaseTransaction.run(change) }

    private suspend fun tell(transactionsChanged: Boolean) {
        dataObserver.post(DataWriteEvent.PaymentNotificationsChanged)
        if (transactionsChanged) dataObserver.post(DataWriteEvent.TransactionsChanged)
    }

    private companion object {
        val NotPaid = setOf(Why.Hold, Why.Declined)

        // Cash goes to another account, which only the person knows.
        val AddedAtOnce = setOf(MoneyWay.Spent, MoneyWay.Received, MoneyWay.Sent)
    }
}
