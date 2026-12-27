package com.nivy.settings

import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableSet

/**
 * Settings once they're read: in euros, the lock and every feature off, every amount to hide, no Insights
 * key added, and payments from notifications offered, as from Android 11, and off.
 */
internal val SampleSettingsState = SettingsState(
    currencyCode = "EUR",
    currentTheme = Theme.LIGHT,
    lockApp = false,
    lockDelay = AppLockDelay.Default,
    showNotifications = true,
    hideAmounts = false,
    amountsToHide = AmountGroup.All.toImmutableSet(),
    treatTransfersAsIncomeExpense = false,
    startDateOfMonth = 1,
    dateFormat = DateDisplayFormat.Default,
    numberFormat = NumberDisplayFormat.Default,
    progressState = false,
    featuresOn = persistentSetOf(),
    loaded = true,
    paymentsFromNotifications = PaymentsFromNotifications.Off,
)
