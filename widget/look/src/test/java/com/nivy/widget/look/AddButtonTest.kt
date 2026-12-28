package com.nivy.widget.look

import android.content.Intent
import android.view.View
import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Column
import androidx.glance.layout.size
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.ui.testing.all
import com.nivy.ui.testing.inflated
import com.nivy.ui.testing.layOut
import com.nivy.ui.testing.pixels
import com.nivy.ui.testing.read
import com.nivy.widget.look.WidgetTextSize.Sp12
import com.nivy.widget.look.WidgetTextSize.Sp14
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test

class AddButtonTest {
    // A launcher inflates the framework's views; RemoteViews refuse AppCompat's.
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6_PRO, appCompatEnabled = false)

    @Test
    fun `the buttons are in one order, the expense's first`() {
        WidgetAdd.entries.map { it.type } shouldContainExactly
            listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER)
    }

    @Test
    fun `TalkBack reads each button by what a tap on it adds, once, whatever it shows and however it's drawn`() {
        for (fill in AddFill.entries) {
            for (form in listOf(AddForm.Glyph, AddForm.Beside("Expense", Sp14), AddForm.Over("Expense", Sp12))) {
                withClue("$fill, $form") {
                    // when
                    val view = paparazzi.inflated(
                        paparazzi.remoteViews {
                            Column { WidgetAdd.entries.forEach { Button(it, form, fill) } }
                        },
                    )

                    // then
                    view.read() shouldBe listOf("Add expense", "Add income", "Add transfer")
                }
            }
        }
    }

    @Test
    fun `what a button shows takes the room the ruler says`() {
        // given
        val ruler = WidgetTypesetter(paparazzi.context)
        ruler.sizeOf(AddForm.Glyph) shouldBe DpSize(24.dp, 24.dp)
        ruler.sizeOf(AddForm.SmallGlyph(16.dp)) shouldBe DpSize(16.dp, 16.dp)

        for (size in listOf(Sp14, Sp12)) {
            for (form in listOf(AddForm.Beside("Expense", size), AddForm.Over("Expense", size))) {
                withClue(form) {
                    // when
                    val view = paparazzi.inflated(
                        paparazzi.remoteViews(Room) { Button(WidgetAdd.EXPENSE, form, AddFill.Accent, Room) },
                    )
                    paparazzi.layOut(view, Room)

                    // then: around the glyph and the word, neither as wide as the button's fill
                    val (glyph, word) = view.all().filterIsInstance<ImageView>().filter { it.width < view.width }
                    val shown = glyph.parent as View
                    word.width shouldBe paparazzi.pixels(ruler.width("Expense", size, WidgetWeight.Semibold))
                    shown.width shouldBeCloseTo paparazzi.pixels(ruler.sizeOf(form).width)
                    shown.height shouldBeCloseTo paparazzi.pixels(ruler.sizeOf(form).height)
                }
            }
        }
    }

    // To the pixel, each of a button's parts rounded to a whole one.
    private infix fun Int.shouldBeCloseTo(pixels: Int) = this shouldBeInRange pixels - 1..pixels + 1

    @Composable
    private fun Button(add: WidgetAdd, form: AddForm, fill: AddFill, size: DpSize = DpSize(160.dp, 48.dp)) {
        val look = WidgetLook(Theme.LIGHT, ColorPalette.NIVY, minimal = false, cornerRadius = 28.dp)
        AddButton(
            add = add,
            form = form,
            fill = fill,
            colors = look.colors(),
            corners = look.corners(DpSize(360.dp, 220.dp)),
            modifier = GlanceModifier
                .size(size.width, size.height)
                .adds(add, LocalContext.current, actionStartActivity(Intent())),
        )
    }

    private companion object {
        val Room = DpSize(160.dp, 80.dp)
    }
}
