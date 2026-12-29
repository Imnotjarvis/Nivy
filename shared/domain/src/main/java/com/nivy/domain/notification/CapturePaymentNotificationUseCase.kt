package com.nivy.domain.notification

import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.entity.PaymentNotificationEntity
import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.data.model.Expense
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.TransactionId
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.PaymentNotificationRepository
import com.nivy.paymentreader.Handed
import com.nivy.paymentreader.Reading
import com.nivy.paymentreader.fromCents
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/**
 * A payment to tell the person of: [id] takes it back, and it was paid from the account, or the credit card,
 * called [paidFrom]. It was just added when it [isNew]; else it was told before, and another app's
 * notification has named its shop since, or moved it to the account it's paid from.
 */
data class PaymentAdded(
    val id: UUID,
    val transactionId: TransactionId,
    val amount: PositiveValue,
    val shop: String?,
    val paidFrom: String,
    val isNew: Boolean = true,
)

/**
 * Adds the payment a chosen app's notification told of, or keeps why it wasn't added, as
 * [NotificationDecisions] says.
 */
class CapturePaymentNotificationUseCase @Inject constructor(
    private val repository: PaymentNotificationRepository,
    private val keptNotifications: KeptNotifications,
    private val paysFromUseCase: PaysFromUseCase,
    private val paymentInNivyUseCase: PaymentInNivyUseCase,
    private val transactions: NotificationTransactions,
    private val knownShops: KnownShops,
    private val accountRepository: AccountRepository,
    private val appPreferences: AppPreferences,
    private val databaseTransaction: DatabaseTransaction,
    private val oneAtATime: OneAtATime,
    private val dataObserver: DataObserver,
) {
    /**
     * Takes in what the reader [handed] over, and says what to tell the person: null when no payment was
     * added or changed, or they don't want to be told. The same one handed over again changes nothing.
     */
    suspend fun capture(handed: Handed): PaymentAdded? {
        // All of it in one database transaction: an account, or everything, can be deleted meanwhile.
        val kept = oneAtATime.run {
            databaseTransaction.run {
                val sources = repository.findSources()
                val chosen = sources.any { it.kind == PaymentSourceEntity.App && it.id == handed.app }
                if (chosen && appPreferences.paymentsFromNotifications.first()) read(handed, sources) else null
            }
        } ?: return null
        keptNotifications.deleteOld()
        dataObserver.post(DataWriteEvent.PaymentNotificationsChanged)
        if (kept.changed) dataObserver.post(DataWriteEvent.TransactionsChanged)
        return kept.payment?.takeIf { appPreferences.tellPayments() }
    }

    // What came of keeping it: whether a transaction was added or [changed], and the payment to tell of.
    private data class Kept(val payment: PaymentAdded? = null, val changed: Boolean = payment != null)

    private suspend fun read(handed: Handed, sources: List<PaymentSourceEntity>): Kept? {
        // It can stay in the shade for longer than what became of it is kept: it would be added again.
        if (handed.time < keptNotifications.oldest) return null
        val earlier = keptNotifications.findAll()
        val new = newRow(handed, appName = sources.nameOf(handed.app))
        return when (handed) {
            is Handed.NotAdded -> readNotAdded(handed, new, earlier.map { it.asEarlier(sources) })
            is Handed.Payment -> readPayment(handed, new, sources, earlier)
        }
    }

    private suspend fun readNotAdded(
        handed: Handed.NotAdded,
        new: PaymentNotificationEntity,
        earlier: List<Earlier>,
    ): Kept? {
        val why = handed.why.asWhy()
        if (why == null || NotificationDecisions.isKept(handed, earlier)) return null
        repository.save(new.copy(why = why.name))
        return Kept()
    }

    private suspend fun readPayment(
        handed: Handed.Payment,
        new: PaymentNotificationEntity,
        sources: List<PaymentSourceEntity>,
        earlier: List<KeptNotification>,
    ): Kept? {
        val from = paysFromUseCase.find(sources, handed.app, handed.money.card)
        // As its account counts it: "50 $ (47,10 €)" is 47.10 EUR for one in euros.
        val posted =
            if (from == null) handed else handed.copy(money = handed.money.inCurrency(from.account.asset.code))
        val decision = NotificationDecisions.decide(
            posted = posted,
            from = from,
            earlier = earlier.map { it.asEarlier(sources) },
            inNivy = from?.let { inNivy(posted, it, earlier) },
        )
        if (decision !is Decision.Keep) return null
        // What it says of the one that's listed for the same payment.
        val first = earlier.find { decision.outcome == Outcome.SamePayment && it.row.id == decision.about }
        val told = if (first == null) emptyList() else earlier.map { it.row }.toldOf(first.row.id).map { it.toldBy }
        val completed = first != null && complete(first, posted, told, sources)
        val added = keep(posted, new, from, decision, earlier)
        learnCards(first?.row?.id ?: new.id, sources)
        return if (completed) Kept(tellAgain(first.row.id), changed = true) else Kept(added)
    }

    // The same payment entered by hand or planned, unless it was matched with another notification. While
    // the account isn't certain, it can be on any of them.
    private suspend fun inNivy(posted: Handed.Payment, from: PaysFrom, earlier: List<KeptNotification>): InNivy? {
        if (posted.money.currency != from.account.asset.code) return null
        val accounts = if (from.isCertain) listOf(from.account) else accountRepository.findAll()
        return paymentInNivyUseCase.find(
            accounts = accounts.filter { it.asset == from.account.asset }.map { it.id },
            cents = posted.money.cents,
            at = posted.time,
            matched = earlier.mapNotNullTo(HashSet()) { it.row.transactionId },
        )
    }

    private suspend fun keep(
        posted: Handed.Payment,
        new: PaymentNotificationEntity,
        from: PaysFrom?,
        decision: Decision.Keep,
        earlier: List<KeptNotification>,
    ): PaymentAdded? {
        // One it takes the place of can have named the shop, where this one doesn't.
        val shop = posted.money.merchant
            ?: earlier.filter { it.row.id in decision.replaces }.firstNotNullOfOrNull { it.row.merchant }
        val money = posted.money.copy(merchant = shop)
        val added = from?.takeIf { decision.outcome == Outcome.Added }?.let { add(new.id, money, posted.time, it) }
        repository.save(
            new.copy(
                textMark = posted.textMark,
                outcome = decision.outcome.name,
                why = decision.why?.name,
                way = money.way?.name,
                cents = money.cents,
                currency = money.currency,
                counterpartCents = money.counterpart?.cents,
                counterpartCurrency = money.counterpart?.currency,
                merchant = money.merchant,
                card = money.card,
                transactionId = (added?.transactionId ?: decision.matches)?.value,
                about = decision.about,
                guessedAccount = from?.takeIf { added != null }?.guess(),
            )
        )
        // What was the same payment as one replaced is the same as this one.
        val listed = decision.about.takeIf { decision.outcome == Outcome.SamePayment }
        earlier.filter { it.row.id in decision.replaces || it.isAbout(decision.replaces) }.forEach {
            repository.save(it.row.copy(outcome = Outcome.SamePayment.name, why = null, about = listed ?: new.id))
        }
        knownShops.learnFrom(listed ?: new.id)
        return added
    }

    private suspend fun add(id: UUID, money: Reading.Money, time: Instant, from: PaysFrom): PaymentAdded {
        val value = PositiveValue(PositiveDouble.unsafe(money.cents.fromCents()), from.account.asset)
        val shop = money.merchant?.let { knownShops.titleOf(it) }
        val transaction = transactions.add(value, shop, time, from, income = false)
        return PaymentAdded(id, transaction.id, value, money.merchant, from.name)
    }

    // Another app can say what the [first], and those that [told] of its payment since, didn't know: the shop,
    // and what it's paid from. The payment takes both, unless a person has changed them by then. True when
    // its transaction changed.
    private suspend fun complete(
        first: KeptNotification,
        posted: Handed.Payment,
        told: List<ToldBy>,
        sources: List<PaymentSourceEntity>,
    ): Boolean {
        val shop = posted.money.merchant
        val named = first.row.merchant == null && shop != null
        val from = paysFromUseCase.find(sources, told + ToldBy(posted.app, posted.money.card))
            ?.takeIf { first.isWhereItWasPut(paysFromUseCase.find(sources, told)) }
        val isThere = from != null && first.isPaidFrom(from)
        val moved = from != null && !isThere && transactions.move(first, from)
        repository.save(
            first.row.copy(
                merchant = if (named) shop else first.row.merchant,
                guessedAccount = if (isThere || moved) from.guess() else first.row.guessedAccount,
            )
        )
        val title = if (shop == null) null else knownShops.titleOnceNamed(first, shop)
        val titled = title != null && transactions.titleAs(title, first)
        return moved || titled
    }

    // Remembers what the wallets' cards that paid the payment [id] pay from, once its bank has told of it too:
    // their next payment starts there, and what the bank tells of then can change it. A card that a person gave
    // an account keeps it.
    private suspend fun learnCards(id: UUID, sources: List<PaymentSourceEntity>) {
        val told = repository.findSince(keptNotifications.oldest).toldOf(id)
        val source = sources.sourceOf(told.map { it.toldBy })?.takeIf { it.isCertain } ?: return
        told.filter { isWallet(it.packageName) && sources.sourceOf(listOf(it.toldBy))?.isCertain == false }
            .forEach { row ->
                val card = row.card ?: return@forEach
                repository.saveSource(
                    PaymentSourceEntity(
                        kind = PaymentSourceEntity.Card,
                        id = card,
                        name = row.appName,
                        accountId = source.accountId,
                        creditCardId = source.creditCardId,
                        guessed = true,
                    )
                )
            }
    }

    private suspend fun tellAgain(id: UUID): PaymentAdded? {
        val payment = keptNotifications.findById(id)
        val expense = payment?.transaction as? Expense ?: return null
        return paysFromUseCase.find(expense.account, expense.metadata.creditCard)?.let { from ->
            PaymentAdded(id, expense.id, expense.value, payment.row.merchant, from.name, isNew = false)
        }
    }

    // The account a payment is put on, while that's a guess.
    private fun PaysFrom.guess(): UUID? = account.id.value.takeIf { guessed }

    private fun KeptNotification.isAbout(replaced: Set<UUID>) =
        outcome == Outcome.SamePayment && row.about in replaced

    private fun List<PaymentSourceEntity>.nameOf(app: String): String? =
        find { it.kind == PaymentSourceEntity.App && it.id == app }?.name

    private fun newRow(handed: Handed, appName: String?) = PaymentNotificationEntity(
        id = UUID.randomUUID(),
        packageName = handed.app,
        appName = appName,
        postTime = handed.time,
        keyMark = handed.keyMark,
        textMark = null,
        outcome = Outcome.NotAdded.name,
        why = null,
        way = null,
        cents = null,
        currency = null,
        counterpartCents = null,
        counterpartCurrency = null,
        merchant = null,
        card = null,
        transactionId = null,
        about = null,
        guessedAccount = null,
    )
}
