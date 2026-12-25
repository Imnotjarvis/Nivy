package com.nivy.settings

import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import kotlinx.collections.immutable.persistentSetOf

/** Settings once they're read: in euros, the lock and every feature off, no Insights key added. */
internal val SampleSettingsState = SettingsState(
    currencyCode = "EUR",
    currentTheme = Theme.LIGHT,
    lockApp = false,
    lockDelay = AppLockDelay.Default,
    showNotifications = true,
    hideAmounts = false,
    treatTransfersAsIncomeExpense = false,
    startDateOfMonth = 1,
    dateFormat = DateDisplayFormat.Default,
    numberFormat = NumberDisplayFormat.Default,
    progressState = false,
    featuresOn = persistentSetOf(),
    loaded = true,
)
