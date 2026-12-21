package com.nivy.wallet.ui.component

import androidx.compose.runtime.withCompositionLocals
import app.cash.paparazzi.Paparazzi
import com.nivy.base.resource.TestResourceProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.time.DateFormatState
import com.nivy.ui.time.DevicePreferences
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.ui.time.impl.NivyTimeFormatter
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/** How an answer worked out on November 15, 2026 names that day, read then and later. */
class TodayLabelTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `the day it was asked on is today only on that day, and its date from the next one on`() {
        read(LocalDateTime.of(2026, 11, 15, 23, 55)) shouldBe "Today"
        read(LocalDateTime.of(2026, 11, 16, 0, 5)) shouldBe "Nov 15"
        read(LocalDateTime.of(2027, 1, 3, 9, 0)) shouldBe "Nov 15, 2026"
    }

    // What the label says [at] this time.
    private fun read(at: LocalDateTime): String {
        val now = FixedTimeProvider(at)
        val formatter = NivyTimeFormatter(
            resourceProvider = TestResourceProvider(),
            timeProvider = now,
            converter = TestTimeConverter(),
            devicePreferences = object : DevicePreferences {
                override fun is24HourFormat() = true
            },
            dateFormatState = DateFormatState(),
        )
        var said = ""
        runComposeTest(
            present = {
                withCompositionLocals(LocalTimeProvider provides now, LocalTimeFormatter provides formatter) {
                    todayLabel(LocalDate.of(2026, 11, 15))
                }
            },
            context = paparazzi.context,
        ) { said = this }
        return said
    }
}
