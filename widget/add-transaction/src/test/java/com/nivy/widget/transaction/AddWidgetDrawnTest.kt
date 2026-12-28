package com.nivy.widget.transaction

import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.nivy.ui.testing.all
import com.nivy.ui.testing.inArabic
import com.nivy.ui.testing.layOut
import com.nivy.ui.testing.pixels
import com.nivy.ui.testing.placeOf
import com.nivy.ui.testing.read
import io.kotest.assertions.withClue
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test

/** The add widget's three buttons where a launcher draws them, in pixels, and as TalkBack reads them. */
class AddWidgetDrawnTest {
    // A launcher inflates the framework's views; RemoteViews refuse AppCompat's. It lays them out from right to
    // left where the phone reads so, unlike the app.
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6_PRO, appCompatEnabled = false, supportsRtl = true)

    @Test
    fun `the buttons are evenly spaced, however long their words, and a tap has all of the widget`() =
        onEachPhone { phone ->
            paparazzi.unsafeUpdateConfig(deviceConfig = phone)
            buttonsAreEvenlySpaced(fromLeft = Names)
        }

    // The launcher begins at the right there: the expense's button is the first from that side.
    @Test
    fun `on a phone that reads from right to left they are as evenly spaced, the other way round`() =
        onEachPhone { phone ->
            paparazzi.inArabic(phone) { buttonsAreEvenlySpaced(fromLeft = Names.reversed()) }
        }

    @Test
    fun `from 144 dp wide a finger has 48 dp for each, though a block is narrower`() {
        // when
        val widget = laidOut(DpSize(144.dp, 102.dp))

        // then
        Names.forEach { name ->
            widget.third(name).width shouldBeGreaterThanOrEqual paparazzi.pixels(48.dp)
            widget.block(name).width shouldBeLessThanOrEqual paparazzi.pixels(48.dp)
        }
    }

    @Test
    fun `TalkBack reads each third by what a tap on it adds, once, with its word or without`() {
        for (width in listOf(172, 360)) {
            withClue("$width dp") {
                val widget = laidOut(DpSize(width.dp, 102.dp))
                widget.read() shouldBe Names
            }
        }
    }

    // A tap on a gap adds something too, so what it adds has to show.
    @Test
    fun `a press anywhere in a third shows on its block, and on nothing else`() {
        // given
        val widget = laidOut(DpSize(360.dp, 102.dp))
        val third = widget.third("Add income")
        fun View.presses() =
            all().filterIsInstance<ImageView>().filter { it.isPressed && it.drawable is RippleDrawable }

        // when
        third.isPressed = true

        // then
        val press = widget.presses().single()
        widget.placeOf(press) shouldBe widget.placeOf(widget.block("Add income"))

        // when
        third.isPressed = false

        // then
        widget.presses() shouldBe emptyList()
    }

    private fun onEachPhone(check: (DeviceConfig) -> Unit) =
        listOf(DeviceConfig.PIXEL_6_PRO, DeviceConfig.PIXEL_5, DeviceConfig.PIXEL).forEach { phone ->
            withClue(phone.density) { check(phone) }
        }

    private fun buttonsAreEvenlySpaced(fromLeft: List<String>) {
        for (width in listOf(130, 144, 172, 203, 276, 360, 361)) {
            withClue("$width dp") {
                // when
                val widget = laidOut(DpSize(width.dp, 102.dp))
                val thirds = fromLeft.map { widget.placeOf(widget.third(it)) }
                val blocks = fromLeft.map { widget.placeOf(widget.block(it)) }

                // then: the thirds are the whole widget, and as wide as each other
                thirds.first().left shouldBe 0
                thirds.zipWithNext { third, next -> next.left shouldBe third.right }
                thirds.last().right shouldBe widget.width
                thirds.forEach { (it.top to it.bottom) shouldBe (0 to widget.height) }
                (thirds.maxOf { it.width() } - thirds.minOf { it.width() }) shouldBeLessThanOrEqual 1

                // and so are the blocks in them, with one gap between them and one around them
                (blocks.maxOf { it.width() } - blocks.minOf { it.width() }) shouldBeLessThanOrEqual 1
                val (before, after) = blocks.zipWithNext { block, next -> next.left - block.right }
                before shouldBe after
                blocks.first().left shouldBe widget.width - blocks.last().right
                blocks.forEach { block ->
                    block.top shouldBe blocks.first().left
                    widget.height - block.bottom shouldBe blocks.first().left
                }
            }
        }
    }

    private fun laidOut(size: DpSize): View = paparazzi.addWidget(size).also { paparazzi.layOut(it, size) }

    // Glance puts what a box has for a background, and its press, beside the box, in one around them all.
    private fun View.third(name: String): View = named(name).parent as View

    private fun View.block(name: String): View = named(name).getChildAt(0)

    private fun View.named(name: String): ViewGroup = all().single { it.contentDescription == name } as ViewGroup

    private companion object {
        val Names = listOf("Add expense", "Add income", "Add transfer")
    }
}
