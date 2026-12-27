package com.nivy.wallet.ui.component.transaction

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.LocalOutsideChanges
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import org.junit.Test
import java.time.LocalDate

/** A page still open when the app is back the next day: what it lists is the same, what it calls it isn't. */
class HistoryDateDividerNextDayTest : PageTapTest() {
    private var today = Friday
    private var outsideChanges by mutableIntStateOf(0)

    private val clock = object : TimeProvider by FixedTimeProvider(Friday.atTime(12, 0)) {
        override fun localDateNow() = today
    }

    @Test
    fun `today's transactions are yesterday's the next day`() {
        // when
        tapThrough({ backTheNextDay() }) { Page() }

        // then
        read.first() shouldContain "Today"
        words shouldContain "Yesterday"
        words shouldNotContain "Today"
    }

    private fun backTheNextDay() {
        today = Friday.plusDays(1)
        outsideChanges++
    }

    @Composable
    private fun Page() = NivyPreview(timeProvider = clock) {
        CompositionLocalProvider(LocalOutsideChanges provides outsideChanges) {
            LazyColumn {
                item { HistoryDateDivider(Friday, "EUR", income = 0.0, expenses = 12.5, AmountKind.Spending) }
            }
        }
    }

    private companion object {
        val Friday: LocalDate = LocalDate.of(2026, 11, 6)
    }
}
