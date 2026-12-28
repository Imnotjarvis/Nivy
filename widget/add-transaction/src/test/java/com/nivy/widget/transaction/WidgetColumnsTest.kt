package com.nivy.widget.transaction

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import com.nivy.ui.testing.measuringPaparazzi
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

/** The wide widget's three buttons, where a launcher draws them. In pixels. */
class WidgetColumnsTest {
    @get:Rule
    val paparazzi = measuringPaparazzi {}

    @Test
    fun `the buttons are evenly spaced, however long their words`() {
        // given
        val widget = paparazzi.inflate<View>(R.layout.widget_add_transaction)
        // Android Studio's alone, but drawn here too.
        widget.background = null

        // when
        paparazzi.snapshot(widget)

        // then: to the pixel, each rounded to a whole one
        val bar = widget.findViewById<ViewGroup>(R.id.widgetBar)
        val (income, expense, transfer) = listOf(R.id.ivIncome, R.id.ivExpense, R.id.ivTransfer).map { id ->
            val button = widget.findViewById<View>(id)
            Rect(0, 0, button.width, button.height)
                .also { bar.offsetDescendantRectToMyCoords(button, it) }
                .centerX()
        }
        abs(expense - bar.width / 2) shouldBeLessThanOrEqual 1
        abs((expense - income) - (transfer - expense)) shouldBeLessThanOrEqual 1
    }
}
