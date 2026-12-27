package com.nivy.paymentnotifications

import com.nivy.base.di.AppCoroutineScope
import com.nivy.base.model.AmountGroup
import com.nivy.base.resource.ResourceProvider
import com.nivy.data.preferences.AppPreferences
import com.nivy.domain.notification.KeptNotifications
import com.nivy.domain.notification.Outcome
import com.nivy.domain.notification.PaymentAdded
import com.nivy.domain.notification.PaymentNotificationActions
import com.nivy.ui.R
import com.nivy.wallet.utils.formatAlways
import com.nivy.wallet.utils.unbroken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/** The silent notification that tells of a payment as it's added, with Undo. */
class PaymentAddedNotification @Inject constructor(
    private val phone: PaymentsOnPhone,
    private val actions: PaymentNotificationActions,
    private val keptNotifications: KeptNotifications,
    private val appPreferences: AppPreferences,
    private val resourceProvider: ResourceProvider,
    @param:AppCoroutineScope private val appScope: CoroutineScope,
) {
    // A payment's amount is spending, so it's hidden with that alone. Behind its lock, Nivy shows no amount
    // until it's unlocked: outside it, the balance widget neither.
    private val hidesAmounts = combine(
        appPreferences.hideAmounts,
        appPreferences.amountsToHide,
        appPreferences.appLockEnabled,
    ) { hidden, groups, locked ->
        hidden && AmountGroup.SPENDING in groups || locked
    }.distinctUntilChanged()

    /**
     * Tells of [payment], as "12.50 EUR at Esselunga" over "Added to Intesa Sanpaolo". One told before that
     * changed takes the place of its notification, unless the person has swiped that away.
     */
    suspend fun tell(payment: PaymentAdded) {
        if (!payment.isNew && payment.id !in phone.shown()) return
        phone.show(
            id = payment.id,
            title = title(payment),
            text = resourceProvider.getString(R.string.payments_added_to, payment.paidFrom),
        )
    }

    private suspend fun title(payment: PaymentAdded): String {
        val shop = payment.shop
        val amount = with(payment.amount) { appPreferences.written(amount.value, asset.code) }
            .takeUnless { hidesAmounts.first() }
        return when {
            amount != null && shop != null -> resourceProvider.getString(R.string.payments_amount_at, amount, shop)
            shop != null -> resourceProvider.getString(R.string.payments_payment_at, shop)
            else -> amount ?: resourceProvider.getString(R.string.payments_payment_added)
        }
    }

    /** Takes the payment [id] back, then its notification away, which stays for another try if that fails. */
    suspend fun undo(id: UUID) {
        actions.undo(id)
        phone.takeAway(id)
        phone.redrawBalanceWidget()
    }

    /**
     * Each time Hide amounts, what it hides or the lock starts to hide them, takes away the notifications
     * still there, as they show one. Those told while they were hidden already have none, and stay, also as
     * the app opens. The payments stay too, and the last 30 days list them.
     */
    suspend fun takeAwayOnceHidden() {
        hidesAmounts.drop(1).filter { it }.collect { phone.shown().forEach(phone::takeAway) }
    }

    /** Takes away the notifications of the payments that were undone, or deleted, in the app meanwhile. */
    fun takeAwayUndone() {
        appScope.launch {
            orLogged("Looking for undone payments") {
                phone.shown().filter { keptNotifications.findById(it)?.outcome != Outcome.Added }
                    .forEach(phone::takeAway)
            }
        }
    }
}

/**
 * [amount] and its [currency] in the format the settings choose, never hidden. It's read from the settings, as
 * what the app's screens go by isn't set in a process that was started for a payment alone.
 */
internal suspend fun AppPreferences.written(amount: Double, currency: String): String =
    "${amount.formatAlways(currency, numberFormat.first())} $currency".unbroken()
