package com.nivy.domain.notification

import com.nivy.base.model.TransactionType
import com.nivy.data.db.entity.PaymentNotificationEntity
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.transaction.newTransaction
import com.nivy.paymentreader.Reading
import com.nivy.paymentreader.fromCents
import com.nivy.paymentreader.inCents
import java.time.Instant
import javax.inject.Inject

/** The transactions of the payments read from notifications. It posts nothing: whoever changes them does. */
class NotificationTransactions @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val creditCardChargeUseCase: CreditCardChargeUseCase,
    private val exchangeUseCase: ExchangeUseCase,
) {
    /**
     * Saves a payment made at [time] as a paid expense, or an [income], of [value], titled as its [shop]
     * is and in its category, on its card's charge date when it's paid with one.
     */
    suspend fun add(
        value: PositiveValue,
        shop: ShopTitle?,
        time: Instant,
        from: PaysFrom,
        income: Boolean,
    ): Transaction {
        val transaction = newTransaction(
            type = if (income) TransactionType.INCOME else TransactionType.EXPENSE,
            account = from.account.id,
            value = value,
            title = shop?.asTitle(),
            category = shop?.category,
            time = time,
            settled = true,
            metadata = TransactionMetadata(
                recurringRuleId = null,
                paidForDateTime = null,
                loanRecordId = null,
                purchaseDateTime = null,
                creditCard = from.creditCard?.id.takeUnless { income },
            ),
        )
        return creditCardChargeUseCase.dated(transaction).also { transactionRepository.save(it) }
    }

    /** [money] as [asset]'s, at the day's rate when it's in another currency: null without a rate. */
    suspend fun valueIn(asset: AssetCode, money: Reading.Money): PositiveValue? {
        val counted = money.inCurrency(asset.code)
        val value = PositiveDouble.from(counted.cents.fromCents()).getOrNull()
        val currency = AssetCode.from(counted.currency).getOrNull()
        return if (value == null || currency == null) {
            null
        } else {
            exchangeUseCase.convert(PositiveValue(value, currency), to = asset).getOrNull()
        }
    }

    /** Titles a [payment]'s expense as its [shop] is, in its category. False when it has no expense. */
    suspend fun titleAs(shop: ShopTitle, payment: KeptNotification): Boolean {
        val expense = payment.transaction?.let { transactionRepository.findById(it.id) } as? Expense ?: return false
        transactionRepository.save(expense.copy(title = shop.asTitle(), category = shop.category))
        return true
    }

    /**
     * Moves a [payment]'s transaction from the account it was put on by a guess to what it's paid [from],
     * as if it had been added there; the rest of it stays as it is. False when a person has moved it since,
     * or when it can't be, without a rate between the two accounts' currencies.
     */
    suspend fun move(payment: KeptNotification, from: PaysFrom): Boolean {
        val moved = payment.transaction?.takeIf { it.getFromAccount().value == payment.row.guessedAccount }
            ?.let { moved(it, payment.row, from) }
        if (moved != null) transactionRepository.save(creditCardChargeUseCase.dated(moved))
        return moved != null
    }

    private suspend fun moved(now: Transaction, notification: PaymentNotificationEntity, from: PaysFrom): Transaction? {
        val asset = from.account.asset
        val account = from.account.id
        return when (now) {
            is Income -> valueOf(now.value, notification, asset)?.let { now.copy(value = it, account = account) }
            is Expense -> valueOf(now.value, notification, asset)?.let {
                val metadata = now.metadata.copy(
                    creditCard = from.creditCard?.id,
                    purchaseDateTime = null,
                    // Months moved from the usual charge of the card it's no longer paid with.
                    chargeShift = if (now.metadata.creditCard == from.creditCard?.id) now.metadata.chargeShift else 0,
                )
                val time = now.metadata.purchaseDateTime ?: now.time
                now.copy(value = it, account = account, time = time, metadata = metadata)
            }

            // Made into one since.
            is Transfer -> null
        }
    }

    // What [notification]'s transaction, of [value] now, is in [asset]: as the notification had it, if that's
    // one of its currencies and no person changed the amount since.
    private suspend fun valueOf(
        value: PositiveValue,
        notification: PaymentNotificationEntity,
        asset: AssetCode,
    ): PositiveValue? {
        if (value.asset == asset) return value
        val added = notification.money()?.inCurrency(value.asset.code)
        val changed = added?.currency == value.asset.code && added.cents != value.amount.value.inCents()
        val told = notification.money()?.inCurrency(asset.code)?.takeIf { it.currency == asset.code && !changed }
        return if (told == null) exchangeUseCase.convert(value, to = asset).getOrNull() else valueIn(asset, told)
    }

    private fun ShopTitle.asTitle(): NotBlankTrimmedString? = NotBlankTrimmedString.from(title).getOrNull()
}
