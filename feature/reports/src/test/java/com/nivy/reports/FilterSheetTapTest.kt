package com.nivy.reports

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import java.time.LocalDate

/** The filter's sheet and its keyword dialog stay as they were left while they fade out. */
class FilterSheetTapTest : PageTapTest() {
    private var open by mutableStateOf(true)
    private var filter by mutableStateOf<ReportFilter?>(null)

    private var today = LocalDate.of(2026, 11, 30)
    private val clock = object : TimeProvider by FixedTimeProvider(today.atTime(12, 0)) {
        override fun localDateNow() = today
    }

    private val close = { open = false }
    private val openAgain = { open = true }

    @Test
    fun `a new filter applied as it opened has nothing to clear until the sheet opens again`() {
        // when
        on({ Sheet() }, tap("Apply filter"), openAgain)

        // then
        lastOf("Filter") shouldNotContain "Clear filter"
        words shouldContain "Clear filter"
    }

    @Test
    fun `opened again once another month began, a new filter starts on it`() {
        // when
        on({ Sheet() }, closeSheet(), { today = LocalDate.of(2026, 12, 1) }, openAgain)

        // then
        lastOf("Filter") shouldContain "November"
        words shouldContain "December"
    }

    @Test
    fun `a keyword stays until its dialog's gone, and isn't there the next time`() {
        // when
        on({ KeywordDialog() }, type("rent", field = 0), tap("Add"), openAgain)

        // then
        lastOf("Add a keyword") shouldContain "rent"
        words shouldNotContain "rent"
    }

    @Composable
    private fun BoxWithConstraintsScope.Sheet() = FilterSheet(
        visible = open,
        baseCurrency = "EUR",
        accounts = listOf(Bank),
        categories = listOf(Food),
        allTags = persistentListOf(),
        filter = filter,
        onClose = close,
        onSetFilter = { filter = it },
        onTagSearch = {},
    )

    @Composable
    private fun BoxWithConstraintsScope.KeywordDialog() =
        AddKeywordModal(visible = open, dismiss = close, onKeywordChanged = {})

    private fun on(dialog: @Composable BoxWithConstraintsScope.() -> Unit, vararg steps: () -> Unit) =
        tapThrough(*steps) { NivyPreview(timeProvider = clock, content = dialog) }

    private companion object {
        val Bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR")
        val Food = previewCategory("Food")
    }
}
