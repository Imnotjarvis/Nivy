package com.nivy.paymentnotifications

import java.util.UUID

/** A phone that shows Nivy's notifications of payments, and counts how often its widget is drawn again. */
internal class FakePaymentsOnPhone : PaymentsOnPhone {
    var showsThem = true
    var widgetDrawn = 0

    /** The payments' notifications, each its title over its text. */
    val payments = mutableMapOf<UUID, String>()

    /** The made-up payment's notification while it's there, and how many there were. */
    var madeUp: String? = null
    var madeUpShown = 0

    /** What happens as the made-up payment is posted. */
    var onMadeUp: () -> Unit = {}

    override val ownApp = "com.ivy.wallet.offline"

    override fun showsNotifications() = showsThem

    override fun show(id: UUID, title: String, text: String) {
        payments[id] = "$title\n$text"
    }

    override fun shown(): Set<UUID> = payments.keys.toSet()

    override fun takeAway(id: UUID) {
        payments -= id
    }

    override fun showMadeUp(title: String, text: String) {
        madeUp = "$title\n$text"
        madeUpShown++
        onMadeUp()
    }

    override fun takeAwayMadeUp() {
        madeUp = null
    }

    override fun redrawBalanceWidget() {
        widgetDrawn++
    }
}
