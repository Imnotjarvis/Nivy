package com.nivy.piechart

import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.Breakdown

sealed interface PieChartStatisticEvent {
    data class OnStart(val screen: PieChartStatisticScreen) : PieChartStatisticEvent
    data object OnSelectNextMonth : PieChartStatisticEvent
    data object OnSelectPreviousMonth : PieChartStatisticEvent
    data class OnSetPeriod(val timePeriod: TimePeriod) : PieChartStatisticEvent
    data class OnShowMonthModal(val timePeriod: TimePeriod?) : PieChartStatisticEvent
    data class OnBreakdownSelected(val breakdown: Breakdown) : PieChartStatisticEvent
}
