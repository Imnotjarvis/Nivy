package com.nivy.simulator.insights

import com.nivy.data.insights.PanelFiller
import com.nivy.data.insights.PanelKind
import com.nivy.data.model.primitive.AssetCode
import com.nivy.simulator.RoomScale
import com.nivy.simulator.SimulatorSample
import com.nivy.simulator.usecase.SimulatorUseCase
import com.nivy.wallet.ui.insights.PanelInput
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.insights.ReadyPanel
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * The panels the simulator lends Insights' answers, asked for on November 9th, 2026: which are ready with
 * the months ahead of the sample's person, and what each has for the amounts the answer gives.
 */
class SimulatorScreenPanelsTest {
    private var ahead = SimulatorSample.Ahead
    private val simulatorUseCase = mockk<SimulatorUseCase> {
        coEvery { monthsAhead(any(), any()) } answers { ahead }
    }
    private val panels = SimulatorScreenPanels(simulatorUseCase, SimulatorSample.November9)

    @Test
    fun `it lends the savings, the money pressure and how much a purchase can cost, each filled by Nivy`() {
        panels.panels.map { it.kind } shouldBe Lent
        panels.panels.forEach { it.kind.filledBy shouldBe PanelFiller.Nivy }
    }

    @Test
    fun `all of them are ready with a past to go by, over months ahead read once, as the question has them`() =
        runTest {
            // when a question in dollars, its months from the 25th on, gets each panel
            val ready = panels.ready(asked(startDayOfMonth = 25, currency = "USD"))
            val savings = ready.savings(change = 250.0).shouldNotBeNull()
            val pressure = ready.pressure(change = 250.0).shouldNotBeNull()
            val room = ready.room(price = 1_400.0, floor = 3_000.0).shouldNotBeNull()

            // then
            ready.map { it.kind } shouldBe Lent
            listOf(savings.currency, pressure.currency, room.currency) shouldBe listOf("USD", "USD", "USD")
            coVerify(exactly = 1) { simulatorUseCase.monthsAhead(any(), any()) }
            coVerify(exactly = 1) { simulatorUseCase.monthsAhead(25, AssetCode.unsafe("USD")) }
        }

    @Test
    fun `each shows what the answer tries, a change in a month's spending or a price and a floor`() = runTest {
        // when
        val ready = panels.ready(asked())
        val more = ready.savings(change = 250.0).shouldNotBeNull()
        val less = ready.pressure(change = -250.0).shouldNotBeNull()
        val room = ready.room(price = 1_400.0, floor = 3_000.0).shouldNotBeNull()

        // then 10,589.55 at December's end, less the 250: likely, the draws move it by less than a euro
        more.change shouldBe 250.0
        more.with.first().likely shouldBe (10_339.55 plusOrMinus 1.0)
        // 750 left of the 1,980 most months
        less.change shouldBe -250.0
        less.saved shouldBe (750.0 plusOrMinus Cent)
        room.asked.shouldNotBeNull().price shouldBe 1_400.0
        room.floor shouldBe 3_000.0
        room.largest shouldBe 7_350.0
    }

    @Test
    fun `without an amount only a purchase has something to show, and none has with one that can't be tried`() =
        runTest {
            // when
            val ready = panels.ready(asked())

            // then
            ready.savings().shouldBeNull()
            ready.pressure().shouldBeNull()
            ready.room().shouldNotBeNull().asked.shouldBeNull()
            // Nothing, or more off a month than the 1,480 it spends
            listOf(0.0, -1_500.0).forEach { change ->
                ready.savings(change).shouldBeNull()
                ready.pressure(change).shouldBeNull()
                ready.room(price = change).shouldBeNull()
            }
            ready.room(price = 1_400.0, floor = -1.0).shouldBeNull()
        }

    @Test
    fun `a question asked again the same day has the same figures`() = runTest {
        // given
        val gives = PanelInput(change = 250.0, against = 3_000.0)

        // when each panel is worked out twice over one reading, and once over another
        val ready = panels.ready(asked())
        val once = ready.map { it.data(gives).shouldNotBeNull() }
        val twice = ready.map { it.data(gives).shouldNotBeNull() }
        val again = panels.ready(asked()).map { it.data(gives).shouldNotBeNull() }

        // then
        twice shouldBe once
        again shouldBe once
    }

    @Test
    fun `none is ready with too little of the past`() = runTest {
        // given
        ahead = SimulatorSample.Ahead.copy(months = null, past = SimulatorSample.Ahead.past.takeLast(2))

        // then
        panels.ready(asked()).shouldBeEmpty()
    }

    @Test
    fun `the money pressure isn't ready while most months bring no money in`() = runTest {
        // given nothing planned to come in
        ahead = SimulatorSample.Ahead.copy(months = SimulatorSample.Ahead.months?.map { it.copy(plannedIncome = 0.0) })

        // when
        val ready = panels.ready(asked())

        // then
        ready.map { it.kind } shouldBe listOf(PanelKind.WhatIfSavings, PanelKind.Room)
        // 8,109.55 less 12 months of 1,480 and of 250 more
        ready.savings(change = 250.0).shouldNotBeNull().with.last().likely shouldBe (-12_650.45 plusOrMinus 100.0)
    }

    @Test
    fun `what an answer keeps of each panel draws, with more, less, or no price`() = runTest {
        // when
        val ready = panels.ready(asked())

        // then
        val kept = listOf(
            PanelKind.WhatIfSavings to PanelInput(change = 250.0),
            PanelKind.WhatIfSavings to PanelInput(change = -250.0),
            PanelKind.Pressure to PanelInput(change = 250.0),
            PanelKind.Pressure to PanelInput(change = -250.0),
            PanelKind.Room to PanelInput(change = 1_400.0, against = 3_000.0),
            PanelKind.Room to PanelInput(),
        )
        kept.forEach { (kind, input) ->
            val data = ready.first { it.kind == kind }.data(input).shouldNotBeNull()
            panels.panels.first { it.kind == kind }.drawing(data).shouldNotBeNull()
        }
    }

    @Test
    fun `how much a purchase can cost is kept as this, and so a kept answer still draws`() {
        // given
        val shown = RoomShown(
            currency = "EUR",
            month = YearMonth.of(2026, 12),
            floor = 3_000.0,
            scale = RoomScale(from = 0.0, step = 5_000.0, stops = 2, labelStep = 2_500.0),
            under = listOf(0, 0, 1_996),
            runs = 2_000,
            largest = 7_350.0,
            asked = PriceShown(price = 1_400.0, under = 3),
        )
        val kept = buildJsonObject {
            put("currency", "EUR")
            put("month", "2026-12")
            put("floor", 3_000.0)
            putJsonObject("scale") {
                put("from", 0.0)
                put("step", 5_000.0)
                put("stops", 2)
                put("labelStep", 2_500.0)
            }
            putJsonArray("under") {
                add(0)
                add(0)
                add(1_996)
            }
            put("runs", 2_000)
            put("largest", 7_350.0)
            putJsonObject("asked") {
                put("price", 1_400.0)
                put("under", 3)
            }
        }

        // then
        Json.encodeToJsonElement(RoomShown.serializer(), shown) shouldBe kept
        panels.panels.first { it.kind == PanelKind.Room }.drawing(kept).shouldNotBeNull()
    }

    private suspend fun List<ReadyPanel>.savings(change: Double? = null): WhatIfSavingsShown? =
        shown(PanelKind.WhatIfSavings, WhatIfSavingsShown.serializer(), PanelInput(change = change))

    private suspend fun List<ReadyPanel>.pressure(change: Double? = null): PressureShown? =
        shown(PanelKind.Pressure, PressureShown.serializer(), PanelInput(change = change))

    private suspend fun List<ReadyPanel>.room(price: Double? = null, floor: Double? = null): RoomShown? =
        shown(PanelKind.Room, RoomShown.serializer(), PanelInput(change = price, against = floor))

    // What the answer keeps of the ready panel of a [kind], for what it [gives], read back.
    private suspend fun <T> List<ReadyPanel>.shown(kind: PanelKind, serializer: KSerializer<T>, gives: PanelInput): T? =
        first { it.kind == kind }.data(gives)?.let { Json.decodeFromJsonElement(serializer, it) }

    private fun asked(startDayOfMonth: Int = 1, currency: String = "EUR") = PanelsAsked(
        days = LocalDate.of(2026, 9, 1)..LocalDate.of(2026, 11, 9),
        startDayOfMonth = startDayOfMonth,
        currency = currency,
    )

    private companion object {
        const val Cent = 0.01
        val Lent = listOf(PanelKind.WhatIfSavings, PanelKind.Pressure, PanelKind.Room)
    }
}
