package com.nivy.insights

import androidx.compose.runtime.Composable
import app.cash.paparazzi.Paparazzi
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.domain.usecase.insights.MonthsOver
import com.nivy.ui.testing.wordsOn
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import java.time.YearMonth

/** What What's sent says of the months it counts, in the app's words. */
class WhatsSentTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Test
    fun `one month that went over is named, and several from the first to the last`() {
        // given
        val november = YearMonth.of(2026, 11)
        val one = MonthsOver(amount = 100.0, first = november, last = november, name = "November")
        val several = one.copy(first = YearMonth.of(2026, 6), name = "June to November")

        // then
        words { overTitle(one) } shouldBe "Over in November"
        words { overTitle(several) } shouldBe "Over from June to November"
    }

    private fun words(text: @Composable () -> String): String =
        wordsOn(FixedTimeProvider(InsightsSample.Now), paparazzi.context, text)
}
