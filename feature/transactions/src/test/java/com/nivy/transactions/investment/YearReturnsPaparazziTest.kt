package com.nivy.transactions.investment

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.transactions.investment.GraphSample.entries
import com.nivy.transactions.investment.HistorySample.Utc
import com.nivy.transactions.valueEntries
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.utils.AmountPrivacy
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

/** What an investment returned each year, and the list of its updates, as its page has them. */
@RunWith(TestParameterInjector::class)
class YearReturnsPaparazziTest : InvestmentPaparazziTest() {
    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
    }

    @Test
    fun `snapshot years with a loss, years told together, and one updates stopped in`(
        @TestParameter theme: PaparazziTheme,
        @TestParameter colors: Colors,
    ) = list(theme, colors, height = 1_000) {
        years(YearsSample.EachYear)
        years(YearsSample.Joined)
        years(YearsSample.Stopped)
    }

    @Test
    fun `snapshot updates from the first on, with money in and out and a loss, and the latest four of many`(
        @TestParameter theme: PaparazziTheme,
    ) = list(theme, height = 900) {
        updates(YearsSample.FiveUpdates)
        updates(GraphSample.Losing)
    }

    @Test
    fun `snapshot years and updates with amounts hidden`() {
        AmountPrivacy.hidden = true
        list(height = 900) {
            years(YearsSample.EachYear)
            updates(YearsSample.FiveUpdates)
        }
    }

    @Test
    fun `snapshot large amounts on a narrow phone, in large text`() =
        list(width = 360, height = 2_050, textSize = 2f) {
            years(YearsSample.Joined)
            years(YearsSample.Stopped)
            updates(GraphSample.LargeLosing)
        }

    private fun LazyListScope.years(account: ValueHistory) = item {
        Spacer(Modifier.height(16.dp))
        YearReturnsPanel(account.yearReturns(Utc), "EUR")
    }

    private fun LazyListScope.updates(account: ValueHistory) {
        item { Spacer(Modifier.height(4.dp)) }
        valueEntries(account.entries(), "EUR", whole = false, onShowAll = {}, onOpen = {})
    }

    private fun list(
        theme: PaparazziTheme = PaparazziTheme.Light,
        colors: Colors = Colors.Default,
        width: Int = 411,
        height: Int,
        textSize: Float = 1f,
        content: LazyListScope.() -> Unit,
    ) = page(theme, colors, width, height, textSize) { LazyColumn(content = content) }
}
