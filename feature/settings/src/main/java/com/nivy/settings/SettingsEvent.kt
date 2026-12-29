package com.nivy.settings

import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.ColorStrength
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.domain.RootScreen

sealed interface SettingsEvent {
    data class SetCurrency(val newCurrency: String) : SettingsEvent
    data class ExportToCsv(val rootScreen: RootScreen) : SettingsEvent
    data class BackupData(val rootScreen: RootScreen) : SettingsEvent

    /** Turns the weekly backup on, to a folder picked first, or off. */
    data class SetWeeklyBackup(val on: Boolean, val rootScreen: RootScreen) : SettingsEvent
    data class SetTheme(val theme: Theme) : SettingsEvent
    data class SetLockApp(val lockApp: Boolean) : SettingsEvent

    /** Opens the phone's page to set a screen lock, without which Lock app asks for nothing. */
    data class OpenScreenLock(val rootScreen: RootScreen) : SettingsEvent
    data class SetLockDelay(val delay: AppLockDelay) : SettingsEvent

    /** Turns the daily reminder on, asking for what Android needs to show it, or off. */
    data class SetShowNotifications(val showNotifications: Boolean, val rootScreen: RootScreen) : SettingsEvent

    /** Lets the daily reminder show, which Android blocks: it asks, or its page opens. */
    data class AllowReminder(val rootScreen: RootScreen) : SettingsEvent
    data class SetHideAmounts(val hide: Boolean) : SettingsEvent

    /** Which amounts Hide amounts hides: never none. */
    data class SetAmountsToHide(val groups: Set<AmountGroup>) : SettingsEvent
    data class SetTransfersAsIncomeExpense(val treatTransfersAsIncomeExpense: Boolean) :
        SettingsEvent

    data class SetStartDateOfMonth(val startDate: Int) : SettingsEvent
    data class SetDateFormat(val format: DateDisplayFormat) : SettingsEvent
    data class SetNumberFormat(val format: NumberDisplayFormat) : SettingsEvent

    /** A radius in dp, or null to match the phone's screen corners. */
    data class SetCornerRadius(val dp: Int?) : SettingsEvent
    data object SetMinimalColors : SettingsEvent
    data class SetColorPalette(val palette: ColorPalette) : SettingsEvent
    data class SetColorStrength(val strength: ColorStrength) : SettingsEvent
    data class SetBottomBarStyle(val style: BottomBarStyle) : SettingsEvent

    /** Turns [feature] on or off. */
    data class SetFeature(val feature: SettingFeature, val on: Boolean) : SettingsEvent

    /** Keeps [key] as Insights' OpenRouter key, in place of any kept before; a blank one isn't kept. */
    data class SaveInsightsKey(val key: String) : SettingsEvent

    /** Forgets Insights' OpenRouter key, which takes Insights out of quick access. */
    data object RemoveInsightsKey : SettingsEvent

    /** Asks the OpenRouter model [id] from now on; the default once it's blank. */
    data class SetInsightsModel(val id: String) : SettingsEvent
    data object DeleteAllUserData : SettingsEvent
}
