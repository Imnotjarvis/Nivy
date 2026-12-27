package com.nivy.insights

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import org.junit.Test

/** Insights' arrow and title sit where every page's do. */
class InsightsHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `the header is where every page has it`() = assertHeader { Page(pageState()) }

    @Test
    fun `and so it is with Clear at its end`() =
        assertHeader { Page(pageState(shows = InsightsShows.Answer(InsightsSample.Answer))) }

    @Composable
    private fun Page(state: InsightsState) {
        NivyPreview {
            InsightsUi(
                state = state,
                lent = lentBy(),
                onEvent = {},
                bottomInset = 0.dp,
            )
        }
    }
}
