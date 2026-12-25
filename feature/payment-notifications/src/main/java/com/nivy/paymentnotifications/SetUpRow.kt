package com.nivy.paymentnotifications

/** The rows of the first panel once the apps are chosen, in their order. */
internal enum class SetUpRow { AddPayments, AllowIt, GreySwitch, KeepAwake, Access, TellEachTime, TryIt }

/**
 * Which rows there are now: under the switch comes what to do for it to listen, or, with it off, where
 * to take Android's access back. Trying it makes sense only once it can read notifications.
 */
internal fun PaymentsPage.SetUp.rows(): List<SetUpRow> = buildList {
    add(SetUpRow.AddPayments)
    when {
        on && !access -> {
            add(SetUpRow.AllowIt)
            if (fromFile) add(SetUpRow.GreySwitch)
        }

        on && listening == false -> add(SetUpRow.KeepAwake)
        !on && access -> add(SetUpRow.Access)
    }
    add(SetUpRow.TellEachTime)
    if (on && access) add(SetUpRow.TryIt)
}
