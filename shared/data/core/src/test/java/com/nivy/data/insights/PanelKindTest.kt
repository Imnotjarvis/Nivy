package com.nivy.data.insights

import com.nivy.data.insights.PanelSlot.Against
import com.nivy.data.insights.PanelSlot.Change
import com.nivy.data.insights.PanelSlot.Highlight
import com.nivy.data.insights.PanelSlot.Items
import com.nivy.data.insights.PanelSlot.Month
import com.nivy.data.insights.PanelSlot.Rate
import com.nivy.data.insights.PanelSlot.Series
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test

class PanelKindTest {
    @Test
    fun `the catalog has 32 kinds, in order, each with its key and the slots it fills`() {
        PanelKind.entries.map { it.key to it.slots } shouldBe listOf(
            "finding" to emptySet(),
            "tiles" to setOf(Items),
            "bars" to setOf(Series, Items, Highlight),
            "shares" to setOf(Items, Highlight, Against),
            "rows" to setOf(Items),
            "split" to setOf(Rate),
            "budgets" to setOf(Series, Highlight),
            "progress" to setOf(Items, Against),
            "line" to setOf(Series, Highlight),
            "pairedBars" to setOf(Series, Highlight),
            "savedBars" to setOf(Series, Highlight),
            "rateLine" to setOf(Series, Highlight),
            "stackedBars" to setOf(Series, Highlight),
            "stackedArea" to setOf(Series, Highlight),
            "shift" to setOf(Series),
            "punchCard" to emptySet(),
            "calendar" to emptySet(),
            "outlook" to setOf(Against),
            "monthBalance" to setOf(Month),
            "dailyBars" to setOf(Series, Highlight),
            "pace" to setOf(Month),
            "spendingLeft" to emptySet(),
            "bucketsBar" to emptySet(),
            "salaryBars" to setOf(Highlight),
            "budgetTrack" to setOf(Series, Highlight),
            "bucketsHeld" to setOf(Highlight),
            "addedUp" to setOf(Series),
            "nextDays" to emptySet(),
            "accountValue" to emptySet(),
            "whatIfSavings" to setOf(Change),
            "pressure" to setOf(Change),
            "room" to setOf(Against),
        )
    }

    @Test
    fun `each key is one kind's, and of finds a kind by its key and by nothing else`() {
        PanelKind.entries.map { it.key }.toSet() shouldHaveSize 32
        PanelKind.entries.forEach { kind -> PanelKind.of(kind.key) shouldBe kind }
        listOf("", "pie", "Finding", "BARS", " bars", "bars ", "stacked_bars").forEach { key ->
            PanelKind.of(key).shouldBeNull()
        }
    }

    @Test
    fun `the shared components' kinds are the catalog's first 8`() {
        PanelKind.InSharedComponents shouldBe PanelKind.entries.take(8).toSet()
        PanelKind.InSharedComponents.map { it.key } shouldBe
            listOf("finding", "tiles", "bars", "shares", "rows", "split", "budgets", "progress")
    }
}
