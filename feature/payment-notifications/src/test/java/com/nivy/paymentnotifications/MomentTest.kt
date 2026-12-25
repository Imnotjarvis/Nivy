package com.nivy.paymentnotifications

import androidx.compose.runtime.Composable
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.wordsOn
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/** When a payment was and when the apps were last heard from, as read on December 24, 2026, at 21:50. */
class MomentTest {
    // For the app's words.
    @get:Rule
    val paparazzi = measuringPaparazzi {}

    @Test
    fun `a payment's day is named while it's near, and its year said once it's another`() {
        words { momentText(Instant.parse("2026-12-24T21:41:00Z")) } shouldBe "Today at 21:41"
        words { momentText(Instant.parse("2026-12-23T09:05:00Z")) } shouldBe "Yesterday at 09:05"
        words { momentText(Instant.parse("2026-12-22T18:20:00Z")) } shouldBe "Dec 22 at 18:20"
        words { momentText(Instant.parse("2025-12-22T18:20:00Z")) } shouldBe "Dec 22, 2025 at 18:20"
    }

    @Test
    fun `it says when it last heard from the apps, or that it hasn't yet`() {
        words { heardText(Instant.parse("2026-12-24T21:41:00Z")) } shouldBe
            "Last heard from your apps today at 21:41"
        words { heardText(Instant.parse("2026-12-23T21:41:00Z")) } shouldBe
            "Last heard from your apps yesterday at 21:41"
        words { heardText(Instant.parse("2026-12-21T20:03:00Z")) } shouldBe
            "Last heard from your apps Dec 21 at 20:03"
        words { heardText(null) } shouldBe "Nothing heard from your apps yet"
    }

    // Its no-break spaces written as spaces.
    private fun words(text: @Composable () -> String): String =
        wordsOn(PaymentsSample.Now, paparazzi.context, text).replace('\u00A0', ' ')
}
