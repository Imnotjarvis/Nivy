package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.time.impl.AndroidDateTimePicker
import io.mockk.mockk
import org.junit.Test
import java.time.LocalDate

/** With the phone's largest text, the date picker still says the whole date at its top, the year too. */
class DatePickerLargeTextPaparazziTest : PaparazziScreenshotTest() {
    private val pickers = AndroidDateTimePicker(timeProvider = mockk(), timeConverter = mockk())

    @Test
    fun `snapshot a date to pick`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(fontScale = 2f))
        pickers.pickDate(initialDate = LocalDate.of(2026, 11, 24), minDate = null, maxDate = null) {}
        snapshot(PaparazziTheme.Light) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                pickers.Content()
            }
        }
    }
}
