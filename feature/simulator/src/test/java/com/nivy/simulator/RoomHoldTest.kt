package com.nivy.simulator

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test

/** A finger held on the line of "How much it can cost". */
class RoomHoldTest : FingerTest() {
    // A laptop of 1,400, its panel alone on the page.
    private val state = SimulatorSample.state(items = listOf(SimulatorSample.Laptop))

    @Test
    fun `it tries the price it's on, and lifted the panel is back at the laptop's own`() {
        // given: the prices the panel says the risk at, in turn
        val read = mutableListOf(Own)

        // when: held over the 12,000 written under the line
        touch({
            NivyPreview(timeProvider = SimulatorSample.November9) { ExploredRoom(state, {}, rememberScrollState()) }
            LaunchedEffect(Unit) {
                while (true) {
                    withFrameNanos { listOf(Own, Tried).single(::reads).let { if (it != read.last()) read += it } }
                }
            }
        }) { List(2) { part("12,000").topCenter - Offset(0f, AboveAxis) } }

        // then
        read shouldBe listOf(Own, Tried, Own)
    }

    private fun reads(text: String): Boolean = runCatching { part(text) }.isSuccess

    private companion object {
        const val Own = "At 1,400 EUR, the risk is under\u00A01%"
        const val Tried = "At 12,000 EUR, the risk is 40%"

        // Halfway up the line, at 2 pixels a dp.
        const val AboveAxis = 150f
    }
}
