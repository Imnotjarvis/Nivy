package com.nivy.settings

import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.data.backup.WeeklyBackup
import com.nivy.data.insights.InsightsSettings
import kotlinx.collections.immutable.ImmutableSet
import java.time.Instant

data class SettingsState(
    val currencyCode: String,
    val currentTheme: Theme,
    val lockApp: Boolean,
    val lockDelay: AppLockDelay,
    val showNotifications: Boolean,
    val hideAmounts: Boolean,
    // Which amounts it hides while it's on: never none.
    val amountsToHide: ImmutableSet<AmountGroup>,
    val treatTransfersAsIncomeExpense: Boolean,
    val startDateOfMonth: Int,
    val dateFormat: DateDisplayFormat,
    val numberFormat: NumberDisplayFormat,
    val progressState: Boolean,
    val featuresOn: ImmutableSet<SettingFeature>,
    // This showing of Settings has read them: before, it shows what's left of the last one, filling
    // in as they're read.
    val loaded: Boolean,
    // Whether an OpenRouter key is kept for Insights, and the id of the model it asks.
    val insightsKeyAdded: Boolean = false,
    val insightsModel: String = InsightsSettings.DefaultModel,
    // What that key was charged this month.
    val insightsSpent: InsightsSpent = InsightsSpent.NoKey,
    // The weekly backup, while it's on, and when the last backup was saved, by hand or the weekly one.
    val weeklyBackup: WeeklyBackup? = null,
    val lastBackupAt: Instant? = null,
    // Null where the phone can't have it, before Android 11: Settings leaves it out then.
    val paymentsFromNotifications: PaymentsFromNotifications? = null,
    // Whether the phone has a screen lock: without one, Lock app doesn't ask.
    val hasScreenLock: Boolean = true,
    // Whether Android shows the daily reminder: without that it doesn't come, though it's on.
    val showsReminder: Boolean = true,
)

/** What Insights' key was charged this month, as far as Settings knows. */
sealed interface InsightsSpent {
    /** There's no key, so nothing to say. */
    data object NoKey : InsightsSpent

    /** OpenRouter hasn't said yet. */
    data object Asked : InsightsSpent

    /** OpenRouter couldn't be reached, or didn't say. */
    data object NotKnown : InsightsSpent

    /** All the key was charged, in US [dollars]. */
    data class Known(val dollars: Double) : InsightsSpent
}

/** Whether payments are added from notifications. [Stopped]: it's on, but Android no longer lets Nivy read them. */
enum class PaymentsFromNotifications { Off, On, Stopped }

/**
 * The settings kept as feature flags ([com.nivy.domain.features.Features]), each on or off, as
 * Settings names them: the total above the accounts is on where its flag, which hides it, is off.
 */
enum class SettingFeature {
    CompactAccounts,
    CompactCategories,
    CompactTransactions,
    AccountColors,
    TotalAboveAccounts,
    LeftADayOnHome,
    CategorySearch,
    PhoneKeypad,
    TitleSuggestions,
}
