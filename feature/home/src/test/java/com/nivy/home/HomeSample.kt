package com.nivy.home

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.Composable
import com.nivy.base.model.Theme
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import kotlinx.collections.immutable.persistentListOf
import java.math.BigDecimal

/** Home with the month's [stats], nothing by default. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalAnimationApi::class)
@Composable
fun HomeUiTest(isDark: Boolean, stats: IncomeExpensePair = IncomeExpensePair.zero()) {
    NivyPreview(if (isDark) Theme.DARK else Theme.LIGHT) {
        NivyMaterial3Preview(isDark) {
            HomeUi(uiState = SampleHomeState.copy(stats = stats), onEvent = {})
        }
    }
}

/** Home in January 2023 with nothing in it. */
internal val SampleHomeState = HomeState(
    baseData = AppBaseData(
        baseCurrency = "",
        accounts = persistentListOf(),
        categories = persistentListOf()
    ),
    balance = BigDecimal.ZERO,
    balanceLoaded = true,
    customerJourneyCards = persistentListOf(),
    history = persistentListOf(),
    historyLoaded = true,
    stats = IncomeExpensePair.zero(),
    statsLoaded = true,
    upcoming = DueSection(
        trns = persistentListOf(),
        stats = IncomeExpensePair.zero(),
        expanded = false,
    ),
    overdue = DueSection(
        trns = persistentListOf(),
        stats = IncomeExpensePair.zero(),
        expanded = false,
    ),
    period = TimePeriod(month = Month.monthsList().first(), year = 2023),
    contentPeriod = TimePeriod(month = Month.monthsList().first(), year = 2023),
    hideBalance = false,
    hideIncome = false,
    shouldShowAccountSpecificColorInTransactions = false
)
