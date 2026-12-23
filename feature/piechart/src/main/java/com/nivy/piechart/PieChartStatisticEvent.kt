package com.nivy.piechart

import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.Breakdown

sealed interface PieChartStatisticEvent {
    /** The page opens, or, not [opening], what it shows changed from outside it: what's picked stays. */
    data class OnStart(val screen: PieChartStatisticScreen, val opening: Boolean = true) : PieChartStatisticEvent
    data object OnSelectNextMonth : PieChartStatisticEvent
    data object OnSelectPreviousMonth : PieChartStatisticEvent
    data class OnSetPeriod(val timePeriod: TimePeriod) : PieChartStatisticEvent
    data class OnShowMonthModal(val timePeriod: TimePeriod?) : PieChartStatisticEvent
    data class OnBreakdownSelected(val breakdown: Breakdown) : PieChartStatisticEvent
}
