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
    fun `the 14 kinds the model fills come first, in order, each with its key and the slots it fills`() {
        PanelKind.entries.take(14).map { it.filledBy }.distinct() shouldBe listOf(PanelFiller.Model)
        PanelKind.entries.take(14).map { it.key to it.slots } shouldBe listOf(
            "finding" to emptySet(),
            "tiles" to setOf(Items),
            "bars" to setOf(Series, Items, Highlight),
            "shares" to setOf(Items, Highlight, Against),
            "rows" to setOf(Items),
            "split" to setOf(Rate),
            "budgets" to setOf(Series, Highlight),
            "progress" to setOf(Items, Against),
            "pairedBars" to setOf(Highlight),
            "savedBars" to setOf(Highlight),
            "rateLine" to setOf(Highlight),
            "stackedBars" to setOf(Series, Highlight),
            "budgetTrack" to setOf(Series),
            "addedUp" to emptySet(),
        )
    }

    @Test
    fun `the 17 kinds Nivy fills come after them, given a month or a What if's amounts at most`() {
        PanelKind.entries.drop(14).map { it.filledBy }.distinct() shouldBe listOf(PanelFiller.Nivy)
        PanelKind.entries.drop(14).map { it.key to it.slots } shouldBe listOf(
            "line" to emptySet(),
            "stackedArea" to emptySet(),
            "shift" to emptySet(),
            "punchCard" to emptySet(),
            "calendar" to emptySet(),
            "outlook" to emptySet(),
            "monthBalance" to setOf(Month),
            "dailyBars" to setOf(Month),
            "pace" to setOf(Month),
            "spendingLeft" to emptySet(),
            "salaryBars" to emptySet(),
            "bucketsHeld" to emptySet(),
            "nextDays" to emptySet(),
            "accountValue" to emptySet(),
            "whatIfSavings" to setOf(Change),
            "pressure" to setOf(Change),
            "room" to setOf(Against, Change),
        )
    }

    @Test
    fun `each key is one kind's, and of finds a kind by its key and by nothing else`() {
        PanelKind.entries.map { it.key }.toSet() shouldHaveSize 31
        PanelKind.entries.forEach { kind -> PanelKind.of(kind.key) shouldBe kind }
        listOf("", "pie", "Finding", "BARS", " bars", "bars ", "stacked_bars").forEach { key ->
            PanelKind.of(key).shouldBeNull()
        }
    }
}
