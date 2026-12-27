package com.nivy.insights.scene.draw

import com.nivy.base.model.AmountGroup
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test

/** A model's panels while the app hides amounts: none can be read on them, nor heard. */
class ScenePanelsHiddenTest : HiddenAmountsTest() {
    @After
    fun restoreFormat() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    @Test
    fun `the sample chat's panels hide theirs`() {
        // when
        val left = amountsLeftOn { DrawnPanels(sampleChats()) }

        // then
        left shouldBe emptySet()
        said shouldContainAll listOf(
            // the streams, the steps and the lines, as TalkBack reads them
            "Income ****\u00A0EUR splits into Spent ****\u00A0EUR, Saved ****\u00A0EUR. Spent ****\u00A0EUR " +
                "splits into Rent ****\u00A0EUR, Shopping ****\u00A0EUR, Groceries ****\u00A0EUR, " +
                "The rest ****\u00A0EUR",
            "October ****\u00A0EUR, Shopping +****\u00A0EUR, The rest +****\u00A0EUR, Groceries -****\u00A0EUR, " +
                "November ****\u00A0EUR, +****\u00A0EUR",
            "With the cap and the trip: ****\u00A0EUR by December 2027. As now: ****\u00A0EUR by December 2027. " +
                "Trip: -****\u00A0EUR in March 2027",
            // and in words
            "Steps start from October, ****\u00A0EUR",
            "**** EUR less than with no change",
            "Shopping at ****\u00A0EUR",
            "****\u00A0EUR in October",
        )
        // what isn't an amount stays
        said shouldContainAll listOf("62", "59 in October", "Shopping took 17.7% of it")
    }

    @Test
    fun `the other parts hide theirs, and Nivy's own panels too`() {
        // when: "of every 100 EUR" is no amount of the person's
        val left = amountsLeftOn(mayStay = setOf("100 EUR")) { DrawnPanels(twoViews() + listOf(bike(), yearInParts())) }

        // then
        left shouldBe emptySet()
        said shouldContainAll listOf(
            "37 of every 100\u00A0EUR",
            "+**** EUR",
            "October ****\u00A0EUR, November ****\u00A0EUR",
            "The same",
        )
        said shouldContain "Spending stayed below income in every tracked month, with income highest in September at " +
            "****\u00A0EUR"
    }

    @Test
    fun `amounts written with a decimal comma are hidden too`() {
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA
        amountsLeftOn(mayStay = setOf("100 EUR")) { DrawnPanels(sampleChats() + twoViews()) } shouldBe emptySet()
        said shouldContainAll
            listOf("Shopping at ****\u00A0EUR", "****\u00A0EUR in October", "Shopping took 17,7% of it")
    }

    @Test
    fun `while only some amounts are hidden, all of theirs are, without a sign, and their shares`() {
        val some = AmountGroup.entries.map { setOf(it) } + setOf(setOf(AmountGroup.BALANCES, AmountGroup.INCOME))
        some.forEach { hiding ->
            // when: "of every 100 EUR" isn't said either
            val left = amountsLeftOn(hiding = hiding, shares = true) {
                DrawnPanels(sampleChats() + twoViews() + listOf(bike(), yearInParts(), longAndLarge()))
            }

            // then
            withClue("hiding $hiding") {
                left shouldBe emptySet()
                said shouldContainAll listOf(
                    "October ****\u00A0EUR, Shopping ****\u00A0EUR, The rest ****\u00A0EUR, Groceries ****\u00A0EUR, " +
                        "November ****\u00A0EUR, ****\u00A0EUR",
                    "**** EUR",
                    "****",
                    "Shopping took **** of it",
                )
                // what counts something stays
                said shouldContainAll listOf("62", "59 in October")
            }
        }
    }

    @Test
    fun `what happens now is said to, and its amount is hidden`() {
        // when
        val left = amountsLeftOn { DrawnPanels(listOf(boughtNow())) }

        // then
        left shouldBe emptySet()
        said shouldContain "With the laptop: ****\u00A0EUR by December 2027. As now: ****\u00A0EUR by December 2027. " +
            "Laptop: -****\u00A0EUR now"
    }

    @Test
    fun `figures, a course and a flow of seven digits hide theirs`() {
        amountsLeftOn(mayStay = setOf("100 EUR")) { DrawnPanels(listOf(longAndLarge())) } shouldBe emptySet()
        said shouldContain "Under 1 of every 100\u00A0EUR"
    }
}
