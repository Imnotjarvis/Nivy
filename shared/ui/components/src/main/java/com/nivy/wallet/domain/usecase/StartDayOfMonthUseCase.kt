package com.nivy.wallet.domain.usecase

import com.nivy.data.preferences.AppPreferences
import com.nivy.wallet.PeriodState
import javax.inject.Inject

/** The day of the month the app's months start on, kept in the preferences and in [PeriodState]. */
class StartDayOfMonthUseCase @Inject constructor(
    private val appPreferences: AppPreferences,
    private val periodState: PeriodState
) {
    suspend fun startDay(): Int {
        val startDay = appPreferences.startDayOfMonth()
        periodState.setStartDayOfMonth(startDay)
        return startDay
    }

    /** Saves a new first day for the app's months, and selects the current one, counted from it. */
    suspend fun setStartDay(startDay: Int) {
        appPreferences.setStartDayOfMonth(startDay)
        periodState.setStartDayOfMonth(startDay)
        periodState.initSelected(startDayOfMonth = startDay, force = true)
    }
}
