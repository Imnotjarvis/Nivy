package com.nivy.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainInOrder
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableSet
import org.junit.Test

/** Settings' row for which amounts Hide amounts hides, and the sheet it opens to choose them. */
class AmountsToHideTest : PageTapTest() {
    private var state by mutableStateOf(SampleSettingsState)
    private val saved = mutableListOf<Set<AmountGroup>>()

    @Test
    fun `the row says what's hidden, in words`() {
        val said = mapOf(
            AmountGroup.All to "Everything",
            setOf(BALANCES) to "Balances",
            setOf(INCOME) to "Income",
            setOf(SPENDING) to "Spending",
            setOf(INCOME, SPENDING) to "All but balances",
            setOf(BALANCES, SPENDING) to "All but income",
            setOf(BALANCES, INCOME) to "All but spending",
        )
        for ((groups, words) in said) {
            withClue(groups) {
                // when
                onSettings(groups)

                // then
                this.words shouldContainInOrder listOf("What it hides", words)
            }
        }
    }

    @Test
    fun `each switch is saved as it's turned, with the sheet still open`() {
        // when
        onSettings(AmountGroup.All, tap(Row), tap("Income"), tap("Spending"), tap("Income"))

        // then
        saved shouldBe listOf(setOf(BALANCES, SPENDING), setOf(BALANCES), setOf(BALANCES, INCOME))
        words shouldContain Title
        words shouldContain "All but spending"
    }

    @Test
    fun `the last one on is disabled, so that something is always hidden`() {
        for (group in AmountGroup.entries) {
            withClue(group) {
                // given
                saved.clear()
                val name = group.name.lowercase().replaceFirstChar { it.uppercase() }

                // when: a tap on a disabled switch does nothing
                onSettings(setOf(group), tap(Row), tap(name))

                // then
                saved shouldBe emptyList()
                words shouldContain Title
            }
        }

        // when: another one is on, it's no longer the last
        onSettings(setOf(BALANCES), tap(Row), tap("Income"), tap("Balances"))

        // then
        saved shouldBe listOf(setOf(BALANCES, INCOME), setOf(INCOME))
    }

    @Test
    fun `under the switches, one note says what still tells an amount, or hides with them`() {
        // when: everything is hidden
        onSettings(AmountGroup.All, tap(Row))

        // then
        words shouldContain Title
        words shouldNotContain BalancesShow
        words shouldNotContain PercentagesToo

        // when: income shows
        onSettings(AmountGroup.All, tap(Row), tap("Income"))

        // then
        words shouldContain PercentagesToo
        words shouldNotContain BalancesShow

        // when: balances do too
        onSettings(AmountGroup.All, tap(Row), tap("Income"), tap("Balances"))

        // then
        words shouldContain BalancesShow
        words shouldNotContain PercentagesToo
    }

    // Settings with [groups] to hide, each change saved to it, and [steps] done on it.
    private fun onSettings(groups: Set<AmountGroup>, vararg steps: () -> Unit) {
        state = SampleSettingsState.copy(hideAmounts = true, amountsToHide = groups.toImmutableSet())
        tapThrough(*steps, phone = phoneAt2x(height = WholePage)) {
            NivyPreview {
                val box = this
                CompositionLocalProvider(LocalContext provides ActivityStandIn(LocalContext.current)) {
                    box.UI(
                        state = state,
                        onEvent = { event ->
                            if (event is SettingsEvent.SetAmountsToHide) {
                                saved += event.groups
                                state = state.copy(amountsToHide = event.groups.toImmutableSet())
                            }
                        },
                    )
                }
            }
        }
    }

    private companion object {
        const val WholePage = 6_700

        const val Row = "What it hides"
        const val Title = "What the eye hides"
        const val BalancesShow = "Balances still show, and how they change tells what comes in and goes out."
        const val PercentagesToo = "Percentages and charts that would tell a hidden amount hide too. " +
            "AI Insights and What if hide every amount."
    }
}
