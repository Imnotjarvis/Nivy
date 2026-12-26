package com.nivy.paymentnotifications

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet

/** @property page the apps to choose from, null until they're read. */
@Immutable
data class PaymentAppsState(val page: AppsPage?)

/**
 * @property listed the banks and wallets on the phone, and what was picked besides them.
 * @property all every app on the phone with an icon on its home screen, by name.
 * @property chosen the package names of those ticked.
 * @property changing whether apps were chosen before.
 */
@Immutable
data class AppsPage(
    val listed: ImmutableList<PhoneApp>,
    val all: ImmutableList<PhoneApp>,
    val chosen: ImmutableSet<String>,
    val changing: Boolean,
)

@Immutable
data class PhoneApp(val packageName: String, val name: String)

sealed interface PaymentAppsEvent {
    /** Ticks an app, or unticks it. One of [AppsPage.all] that isn't listed joins the list. */
    data class Choose(val packageName: String, val chosen: Boolean) : PaymentAppsEvent

    /** Keeps the apps ticked and leaves the page. */
    data object Save : PaymentAppsEvent
}
