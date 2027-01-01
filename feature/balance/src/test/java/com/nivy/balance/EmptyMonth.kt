package com.nivy.balance

import com.nivy.balance.detail.Holdings
import com.nivy.balance.detail.MonthDetail
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import java.time.Instant
import java.time.LocalDate

/** A month with nothing in it, not even days: a test fills in what it looks at. */
internal val EmptyMonth = MonthDetail(
    range = ClosedTimeRange(Instant.EPOCH, Instant.EPOCH),
    days = persistentListOf(),
    step = ChartStep.Day,
    points = persistentListOf(),
    today = null,
    balances = persistentListOf(),
    actualPoints = 0,
    sinceStart = null,
    lowest = null,
    plannedAmount = 0.0,
    plannedBy = LocalDate.EPOCH,
    freeToSpend = null,
    comingUp = persistentListOf(),
    moreComingUp = 0,
    spentByPoint = persistentListOf(),
    spentKindByPoint = persistentListOf(),
    plannedDays = persistentSetOf(),
    pace = null,
    habits = null,
    holdings = Holdings(persistentListOf(), persistentListOf(), 0.0),
    runway = null,
)
