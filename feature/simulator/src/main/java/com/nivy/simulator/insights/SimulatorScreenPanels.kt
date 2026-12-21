package com.nivy.simulator.insights

import com.nivy.base.time.TimeProvider
import com.nivy.data.insights.PanelKind
import com.nivy.data.model.primitive.AssetCode
import com.nivy.simulator.usecase.SimulatorUseCase
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.insights.ReadyPanel
import com.nivy.wallet.ui.insights.ScreenPanel
import com.nivy.wallet.ui.insights.ScreenPanels
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject
import kotlin.random.Random

/**
 * The simulator's panels in Insights' answers, over the year ahead, in the base currency: the savings and
 * the money pressure with the change in each month's spending the answer tries, and how much one purchase
 * can cost, at the price and with the floor it gives.
 */
class SimulatorScreenPanels @Inject constructor(
    private val simulatorUseCase: SimulatorUseCase,
    private val timeProvider: TimeProvider,
) : ScreenPanels {
    override val panels: List<ScreenPanel<*>> = listOf(Savings, MoneyPressure, Room)

    /**
     * All of them, once there's enough of the past to go by, the money pressure only when money comes in
     * most months. The months ahead are read once, and simulated as the answer asks for each: with the
     * day's draws, as in the simulator, so that both have the same figures.
     */
    override suspend fun ready(asked: PanelsAsked): List<ReadyPanel> {
        val currency = asked.currency
        val ahead = simulatorUseCase.monthsAhead(asked.startDayOfMonth, AssetCode.unsafe(currency))
        if (ahead.months == null) return emptyList()
        val today = timeProvider.localDateNow().toEpochDay()
        return listOfNotNull(
            Savings.readyFor { whatIfSavingsShown(ahead, it.change, currency, Random(today)) },
            if (ahead.bringsMoneyIn) {
                MoneyPressure.readyFor { pressureShown(ahead, it.change, currency, Random(today)) }
            } else {
                null
            },
            Room.readyFor { roomShown(ahead, price = it.change, floor = it.against, currency, Random(today)) },
        )
    }

    private companion object {
        val Savings = ScreenPanel(PanelKind.WhatIfSavings, WhatIfSavingsShown.serializer()) { LentWhatIfSavings(it) }
        val MoneyPressure = ScreenPanel(PanelKind.Pressure, PressureShown.serializer()) { LentPressure(it) }
        val Room = ScreenPanel(PanelKind.Room, RoomShown.serializer()) { LentRoom(it) }
    }
}

/** The simulator's panels, among those the screens lend Insights. */
@Module
@InstallIn(SingletonComponent::class)
interface SimulatorScreenPanelsModule {
    @Binds
    @IntoSet
    fun bindScreenPanels(panels: SimulatorScreenPanels): ScreenPanels
}
