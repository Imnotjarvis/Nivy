package com.nivy.settings

import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.Theme

data class SettingsState(
    val currencyCode: String,
    val currentTheme: Theme,
    val lockApp: Boolean,
    val lockDelay: AppLockDelay,
    val showNotifications: Boolean,
    val hideCurrentBalance: Boolean,
    val hideIncome: Boolean,
    val treatTransfersAsIncomeExpense: Boolean,
    val startDateOfMonth: Int,
    val dateFormat: DateDisplayFormat,
    val progressState: Boolean,
    // This showing of Settings has read them: before, it shows what's left of the last one, filling
    // in as they're read.
    val loaded: Boolean,
)
