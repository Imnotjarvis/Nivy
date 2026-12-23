package com.nivy.insights

import androidx.compose.ui.unit.dp
import com.nivy.data.insights.InsightsSettings
import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import org.junit.Test

/** Insights' arrow and title sit where every page's do. */
class InsightsHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `the header is where every page has it`() = assertHeader {
        NivyPreview {
            InsightsUi(
                state = InsightsState(
                    period = InsightsViewModel.DefaultPeriod,
                    payload = InsightsSample.Payload,
                    question = "",
                    before = emptyList(),
                    shows = InsightsShows.NothingAsked,
                    model = InsightsSettings.DefaultModel,
                    choosePeriod = null,
                    showingSent = false,
                ),
                lent = lentBy(),
                onEvent = {},
                bottomInset = 0.dp,
            )
        }
    }
}
