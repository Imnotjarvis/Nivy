package com.nivy.wallet.ui.insights

import com.nivy.base.kotlinxserilzation.KSerializerYearMonth
import com.nivy.data.insights.PanelKind
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test
import java.time.YearMonth

class ScreenPanelTest {
    @Test
    fun `a panel keeps all it shows, and what it kept draws`() = runTest {
        // given
        val ready = Pace.ready(PaceShown(YearMonth.of(2026, 11), 1_570.0))

        // when
        val kept = ready.data(PanelInput())

        // then
        ready.kind shouldBe PanelKind.Pace
        kept shouldBe PaceKept
        Pace.drawing(PaceKept).shouldNotBeNull()
    }

    @Test
    fun `a panel for the answer's own month shows that month's, or nothing where there's nothing to show`() = runTest {
        // given a month that only November has something in
        val ready = Pace.readyFor { input ->
            input.month?.takeIf { it.monthValue == 11 }?.let { PaceShown(it, 1_570.0) }
        }

        // then
        ready.kind shouldBe PanelKind.Pace
        ready.data(PanelInput(month = YearMonth.of(2026, 11))) shouldBe PaceKept
        ready.data(PanelInput(month = YearMonth.of(2026, 10))).shouldBeNull()
        ready.data(PanelInput()).shouldBeNull()
    }

    @Test
    fun `what a later version kept draws with what this one knows of it`() {
        val later = buildJsonObject {
            put("month", "2026-11")
            put("likely", 1_570.0)
            put("shade", "accent")
        }

        Pace.drawing(later).shouldNotBeNull()
    }

    @Test
    fun `what doesn't read as the panel's own isn't drawn`() {
        val withoutLikely = buildJsonObject { put("month", "2026-11") }
        val noMonth = buildJsonObject {
            put("month", "November")
            put("likely", 1_570.0)
        }
        val failsItsCheck = buildJsonObject {
            put("month", "2026-11")
            put("likely", -1.0)
        }

        listOf(withoutLikely, noMonth, failsItsCheck, JsonNull, JsonPrimitive("2026-11")).forEach { kept ->
            Pace.drawing(kept).shouldBeNull()
        }
    }

    @Serializable
    private data class PaceShown(
        @Serializable(with = KSerializerYearMonth::class) val month: YearMonth,
        val likely: Double,
    ) {
        init {
            require(likely >= 0) { "Spending can't be below zero: $likely" }
        }
    }

    private companion object {
        val Pace = ScreenPanel(PanelKind.Pace, PaceShown.serializer()) {}

        val PaceKept = buildJsonObject {
            put("month", "2026-11")
            put("likely", 1_570.0)
        }
    }
}
