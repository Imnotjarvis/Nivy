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
                val earlier = keptNotifications.findAll()
                val sources = Sources(repository.findSources(), earlier.map { it.row })
                val app = sources.app(handed.app)
                if (app != null && appPreferences.paymentsFromNotifications.first()) {
                    read(handed, app, sources, earlier)
                } else {
                    null
                }
            }
        } ?: return null
        keptNotifications.deleteOld()
        dataObserver.post(DataWriteEvent.PaymentNotificationsChanged)
        if (kept.changed) dataObserver.post(DataWriteEvent.TransactionsChanged)
        return kept.payment?.takeIf { appPreferences.tellPayments() }
    }

    // What came of keeping it: whether a transaction was added or [changed], and the payment to tell of.
    private data class Kept(val payment: PaymentAdded? = null, val changed: Boolean = payment != null)

    private suspend fun read(
        handed: Handed,
        app: PaymentSourceEntity,
        sources: Sources,
        earlier: List<KeptNotification>,
    ): Kept? {
        // It can stay in the shade for longer than what became of it is kept: it would be added again.
        if (handed.time < keptNotifications.oldest) return null
        val new = newRow(handed, appName = app.name)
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
        sources: Sources,
        earlier: List<KeptNotification>,
    ): Kept? {
        val from = handed.paidFrom(sources)
        val posted = handed.countedBy(from)
        val before = earlier.map { it.asEarlier(sources) }
        val byItself = NotificationDecisions.decide(posted, from, before, from?.let { inNivy(posted, it, earlier) })
        if (byItself !is Decision.Keep) return null
        // Those that it takes the place of told of it too. One by hand is then looked for on the account they all say.
        val told = earlier.map { it.row }.filter { it.id in byItself.replaces || it.isAbout(byItself.replaces) }
            .takeIf { byItself.outcome == Outcome.Added || byItself.matches != null }.orEmpty()
        val together = handed.paidFrom(sources, told.map { it.toldBy })?.takeIf { handed.isCountedBy(it) } ?: from
        val counted = handed.countedBy(together)
        val decision = together.takeIf { byItself.matches != null }
            ?.let { NotificationDecisions.decide(posted, from, before, inNivy(counted, it, earlier)) as? Decision.Keep }
            ?: byItself
        // What it says of the one that's listed for the same payment.
        val first = earlier.find { decision.outcome == Outcome.SamePayment && it.row.id == decision.about }
        val completed = first != null && complete(first, posted, sources, earlier)
        val added = keep(counted, new, together, decision, earlier)
        return if (completed) Kept(tellAgain(first.row.id), changed = true) else Kept(added)
    }

    // What it's paid from, as it says and those that [told] of it before. What only the bank of its card said is
    // left out when that's an account in another currency: the bank tells what it makes of it there.
    private suspend fun Handed.Payment.paidFrom(sources: Sources, told: List<ToldBy> = emptyList()): PaysFrom? {
        val all = told + ToldBy(app, money.card)
        return paysFromUseCase.find(sources, all)?.takeIf { isCountedBy(it) }
            ?: paysFromUseCase.find(sources.asGiven, all)
    }

    // As its account counts it: "50 $ (47,10 €)" is 47.10 EUR for one in euros.
    private fun Handed.Payment.countedBy(from: PaysFrom?): Handed.Payment =
        if (from == null) this else copy(money = money.inCurrency(from.account.asset.code))

    private fun Handed.Payment.isCountedBy(from: PaysFrom): Boolean =
        countedBy(from).money.currency == from.account.asset.code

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
        val replaced = earlier.map { it.row }.filter { it.id in decision.replaces }
        // One it takes the place of can have named the shop, where this one doesn't.
        val shop = posted.money.merchant ?: replaced.firstNotNullOfOrNull { it.merchant }
        val money = posted.money.copy(merchant = shop)
        val wrongMatch = replaced.firstNotNullOfOrNull { it.wrongMatch() }
        val added = from?.takeIf { decision.outcome == Outcome.Added }
            ?.let { add(new.id, money, posted.time, it, wrongMatch) }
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
                guessedAccount = from?.guess.takeIf { added != null },
            )
        )
        // What was the same payment as one replaced is the same as this one.
        val listed = decision.about.takeIf { decision.outcome == Outcome.SamePayment }
        (replaced + earlier.map { it.row }.filter { it.isAbout(decision.replaces) }).forEach {
            val same = it.copy(
                outcome = Outcome.SamePayment.name,
                why = null,
                about = listed ?: new.id,
                transactionId = null,
            )
            repository.save(same)
        }
        knownShops.learnFrom(listed ?: new.id, wrongMatch)
        return added
    }

    private suspend fun add(
        id: UUID,
        money: Reading.Money,
        time: Instant,
        from: PaysFrom,
        wrongMatch: UUID?,
    ): PaymentAdded {
        val value = PositiveValue(PositiveDouble.unsafe(money.cents.fromCents()), from.account.asset)
        val shop = money.merchant?.let { knownShops.titleOf(it, wrongMatch) }
        val transaction = transactions.add(value, shop, time, from, income = false)
        return PaymentAdded(id, transaction.id, value, money.merchant, from.name)
    }

    // Another app can say what those that told of the [first]'s payment before didn't know: the shop, and what
    // it's paid from. The payment takes both, unless a person has changed them by then. True when its
    // transaction changed.
    private suspend fun complete(
        first: KeptNotification,
        posted: Handed.Payment,
        sources: Sources,
        earlier: List<KeptNotification>,
    ): Boolean {
        val shop = posted.money.merchant
        val named = first.row.merchant == null && shop != null
        val told = earlier.map { it.row }.toldOf(first.row.id).map { it.toldBy }
        val from = paysFromUseCase.find(sources, told + ToldBy(posted.app, posted.money.card))
            ?.takeIf { first.isWhereItWasPut(paysFromUseCase.findPut(sources, told)) }
        val isThere = from != null && first.isPaidFrom(from)
        val moved = from != null && !isThere && transactions.move(first, from)
        repository.save(
            first.row.copy(
                merchant = if (named) shop else first.row.merchant,
                guessedAccount = if (isThere || moved) from.guess else first.row.guessedAccount,
            )
        )
        val title = if (shop == null) null else knownShops.titleOnceNamed(first, shop)
        val titled = title != null && transactions.titleAs(title, first)
        return moved || titled
    }

    private suspend fun tellAgain(id: UUID): PaymentAdded? {
        val payment = keptNotifications.findById(id)
        val expense = payment?.transaction as? Expense ?: return null
        return paysFromUseCase.find(expense.account, expense.metadata.creditCard)?.let { from ->
            PaymentAdded(id, expense.id, expense.value, payment.row.merchant, from.name, isNew = false)
        }
    }

    private fun PaymentNotificationEntity.isAbout(replaced: Set<UUID>) =
        outcome == Outcome.SamePayment.name && about in replaced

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
