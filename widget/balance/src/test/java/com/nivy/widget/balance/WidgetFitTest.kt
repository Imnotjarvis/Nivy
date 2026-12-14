package com.nivy.widget.balance

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.kotest.matchers.shouldBe
import org.junit.Test

class WidgetFitTest {
    @Test
    fun `Glance draws the widget at three sizes, the ones its pictures show`() {
        WidgetFit.sizes shouldBe setOf(DpSize(240.dp, 120.dp), DpSize(240.dp, 200.dp), DpSize(320.dp, 200.dp))
    }

    @Test
    fun `each look is the one for its own size`() {
        WidgetFit.entries.forEach { fit -> WidgetFit.of(fit.size) shouldBe fit }
    }

    @Test
    fun `less than 200 dp tall, the buttons give way, however wide the widget is`() {
        WidgetFit.of(DpSize(240.dp, 120.dp)) shouldBe WidgetFit.Short
        WidgetFit.of(DpSize(400.dp, 199.dp)) shouldBe WidgetFit.Short
    }

    @Test
    fun `less than 320 dp wide, the figures take two lines, however tall the widget is`() {
        WidgetFit.of(DpSize(240.dp, 200.dp)) shouldBe WidgetFit.Narrow
        WidgetFit.of(DpSize(319.dp, 400.dp)) shouldBe WidgetFit.Narrow
    }

    @Test
    fun `from 320 by 200 dp the figures are side by side`() {
        WidgetFit.of(DpSize(320.dp, 200.dp)) shouldBe WidgetFit.Wide
        WidgetFit.of(DpSize(360.dp, 220.dp)) shouldBe WidgetFit.Wide
    }

    @Test
    fun `smaller than every look, the widget shows the smallest, as a launcher does`() {
        WidgetFit.of(DpSize(200.dp, 100.dp)) shouldBe WidgetFit.Short
    }
}
