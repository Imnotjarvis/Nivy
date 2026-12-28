package com.nivy.widget.look

import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.layout.absolutePadding
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.nivy.ui.testing.inArabic
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test

class WidgetDirectionTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6_PRO)

    // By the side itself: which one a widget's own start is, Glance works out from the app's language.
    @Test
    fun `padding at the start is on the side the launcher begins a row at`() {
        fun padding() = GlanceModifier.paddingBySide(start = 20.dp, top = 12.dp, end = 8.dp, bottom = 4.dp)

        padding() shouldBe GlanceModifier.absolutePadding(left = 20.dp, top = 12.dp, right = 8.dp, bottom = 4.dp)
        paparazzi.inArabic { padding() } shouldBe
            GlanceModifier.absolutePadding(left = 8.dp, top = 12.dp, right = 20.dp, bottom = 4.dp)
    }
}
