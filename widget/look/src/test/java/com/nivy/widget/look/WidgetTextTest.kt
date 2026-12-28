package com.nivy.widget.look

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.TypedValue.COMPLEX_UNIT_SP
import android.util.TypedValue.applyDimension
import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.glance.GlanceModifier
import androidx.glance.layout.fillMaxWidth
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.colors
import com.nivy.design.system.typography.NivyTypography
import com.nivy.ui.testing.all
import com.nivy.ui.testing.inArabic
import com.nivy.ui.testing.inflated
import com.nivy.ui.testing.layOut
import com.nivy.ui.testing.read
import com.nivy.widget.look.WidgetWeight.Regular
import com.nivy.widget.look.WidgetWeight.Semibold
import io.kotest.assertions.withClue
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import kotlin.math.roundToInt

class WidgetTextTest {
    // A launcher inflates the framework's views; RemoteViews refuse AppCompat's. It lays them out from right to
    // left where the phone reads so, unlike the app.
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6_PRO, appCompatEnabled = false, supportsRtl = true)

    private val colors = widgetColors(Theme.LIGHT, ColorPalette.NIVY.colors(), minimal = false)

    @Test
    fun `at the usual font size a line is as tall as the app's, and each character 0,6 of its size wide`() {
        // given: the app's lines by their text's size, the larger ones to a whole sp, as they're in parts of the text
        val app = with(NivyTypography) {
            listOf(headlineMedium, headlineSmall, titleLarge, bodyLarge, bodyMedium, bodySmall)
        }.associate { style ->
            val line = if (style.lineHeight.isEm) style.fontSize * style.lineHeight.value else style.lineHeight
            style.fontSize.value.toInt() to line.value.roundToInt()
        }
        val ruler = WidgetTypesetter(paparazzi.context)

        for (size in WidgetTextSize.entries) {
            for (weight in WidgetWeight.entries) {
                withClue("$size, $weight") {
                    // then: a line to the pixel, and a character too, as Android sets it
                    size.line shouldBe app[size.size]
                    ruler.lineHeight(size).value shouldBe (size.line.toFloat() plusOrMinus HalfPixel)
                    ruler.width("4,812.35 EUR", size, weight).value / 12 shouldBe
                        (0.6f * size.size plusOrMinus Pixel)
                }
            }
        }
    }

    @Test
    fun `a line grows as much as the text on it with the phone's font size`() {
        FontScales.forEach { fontScale ->
            // given
            val context = phoneAt(fontScale)
            val ruler = WidgetTypesetter(context)

            for (size in WidgetTextSize.entries) {
                withClue("$size at $fontScale") {
                    // when: Android makes large text grow less than small text, or not at all
                    val metrics = context.resources.displayMetrics
                    val text = applyDimension(COMPLEX_UNIT_SP, size.size.toFloat(), metrics) / metrics.density

                    // then
                    ruler.width("0", size).value shouldBe (0.6f * text plusOrMinus Pixel)
                    ruler.lineHeight(size).value shouldBe (text * size.line / size.size plusOrMinus HalfPixel)
                }
            }
            ruler.lineHeight(WidgetTextSize.Sp12).value shouldBe (16 * fontScale plusOrMinus HalfPixel)
        }
    }

    @Test
    fun `a line is drawn as large as it's measured, pixel for pixel, whatever room it's given`() {
        // given
        val ruler = WidgetTypesetter(paparazzi.context)
        val runs = listOf(WidgetRun("4,812.35", colors.text, Semibold), WidgetRun(" EUR", colors.text))

        // when
        val image = pictures { WidgetText(runs, WidgetTextSize.Sp32, GlanceModifier.fillMaxWidth()) }.single()

        // then
        val bitmap = image.bitmap()
        image.width shouldBe bitmap.width
        image.height shouldBe bitmap.height
        dp(bitmap.width).value shouldBe (ruler.width("4,812.35 EUR", WidgetTextSize.Sp32).value plusOrMinus Rounding)
        dp(bitmap.height) shouldBe ruler.lineHeight(WidgetTextSize.Sp32)
    }

    @Test
    fun `runs of one color are one picture, and those of others a picture each, no wider than their runs`() {
        // given
        val ruler = WidgetTypesetter(paparazzi.context)
        val amount = listOf(WidgetRun("1,187", colors.text, Semibold), WidgetRun(".65 EUR", colors.text))
        val runs = listOf(WidgetRun("Spent ", colors.gray)) + amount + WidgetRun(" in Dec", colors.gray)

        // when
        val images = pictures { WidgetText(runs, WidgetTextSize.Sp12) }

        // then
        images.size shouldBe 3
        images.zipWithNext { before, after -> after.left shouldBe before.right }
        val measured = runs.map { ruler.width(it.text, WidgetTextSize.Sp12, it.weight).value }.sum()
        (dp(images.sumOf { it.width }).value <= measured + Rounding) shouldBe true
    }

    @Test
    fun `on a phone that reads from right to left a line goes on from left to right, and is read once`() {
        // given
        val runs = listOf(
            WidgetRun("Spent ", colors.gray),
            WidgetRun("1,187.65 EUR", colors.text),
            WidgetRun(" in Dec", colors.gray),
        )
        val usual = pictures { WidgetText(runs, WidgetTextSize.Sp12) }

        // when
        val line = paparazzi.inArabic { pictures { WidgetText(runs, WidgetTextSize.Sp12) } }.sortedBy { it.left }

        // then
        line.size shouldBe usual.size
        line.zip(usual) { picture, same -> picture.bitmap().sameAs(same.bitmap()) } shouldBe List(3) { true }
        line.zipWithNext { before, after -> after.left shouldBe before.right }
        line.map { it.contentDescription } shouldBe listOf("Spent 1,187.65 EUR in Dec", null, null)
    }

    @Test
    fun `TalkBack reads a line once, whole, and not at all where something else says it`() {
        // given
        val runs = listOf(WidgetRun("Spent ", colors.gray), WidgetRun("1,187.65 EUR", colors.text))

        // then
        readOf { WidgetText(runs, WidgetTextSize.Sp12) } shouldBe listOf("Spent 1,187.65 EUR")
        readOf { WidgetText("December", WidgetTextSize.Sp12, colors.gray) } shouldBe listOf("December")
        readOf { WidgetText(runs, WidgetTextSize.Sp12, description = null) } shouldBe emptyList()
        // A line that says what's on the next one too.
        readOf { WidgetText("4,812.35", WidgetTextSize.Sp20, colors.text, description = "4,812.35 EUR") } shouldBe
            listOf("4,812.35 EUR")
    }

    @Test
    fun `text in different weights has one baseline, and is whole within its line, at any font size`() {
        FontScales.forEach { fontScale ->
            // given
            val typesetter = WidgetTypesetter(phoneAt(fontScale))
            fun ink(text: String, weight: WidgetWeight, size: WidgetTextSize) =
                typesetter.draw(listOf(WidgetPiece(text, weight)), size).inkRows()

            for (size in WidgetTextSize.entries) {
                withClue("$size at $fontScale") {
                    // then: letters as tall as each other, which stand on the line
                    WidgetWeight.entries.map { ink("HE", it, size).last }.distinct().size shouldBe 1

                    // then: the tallest and the lowest there are, with room over them and under
                    val line = typesetter.draw(listOf(WidgetPiece("H", Regular)), size).height
                    val tall = ink("Ég,|", Semibold, size)
                    (tall.first > 0 && tall.last < line - 1) shouldBe true
                }
            }
        }
    }

    @Test
    fun `characters stay as typed, never joined into a symbol`() {
        // given
        val typesetter = WidgetTypesetter(paparazzi.context)
        fun draw(vararg text: String) =
            typesetter.draw(text.map { WidgetPiece(it, Regular) }, WidgetTextSize.Sp32)

        // then
        draw("->").sameAs(draw("-", ">")) shouldBe true
    }

    @Test
    fun `text drawn smaller than the phone's font size is as large as the ruler for that size says`() {
        // given
        val ruler = WidgetTypesetter(phoneAt(fontScale = 2f)).at(0.7f)

        // when
        val image = pictures { WidgetText("4,812.35", WidgetTextSize.Sp12, colors.text, scale = 0.7f) }.single()

        // then
        dp(image.width).value shouldBe (ruler.width("4,812.35", WidgetTextSize.Sp12).value plusOrMinus Rounding)
        dp(image.height) shouldBe ruler.lineHeight(WidgetTextSize.Sp12)
        ruler.lineHeight(WidgetTextSize.Sp12).value shouldBe (0.7f * 2 * 16 plusOrMinus HalfPixel)
    }

    @Test
    fun `no text at all is drawn as nothing`() {
        val image = pictures { WidgetText("", WidgetTextSize.Sp12, colors.text) }.single()

        image.width shouldBe 1
        image.bitmap().getPixel(0, image.height / 2) shouldBe 0
    }

    // The pictures of a widget as the launcher lays them out.
    private fun pictures(content: @Composable () -> Unit): List<ImageView> {
        val view = paparazzi.inflated(paparazzi.remoteViews(content = content))
        paparazzi.layOut(view, UsualSize)
        return view.all().filterIsInstance<ImageView>()
    }

    private fun readOf(content: @Composable () -> Unit): List<String> =
        paparazzi.inflated(paparazzi.remoteViews(content = content)).read()

    private fun phoneAt(fontScale: Float): Context {
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(fontScale = fontScale))
        return paparazzi.context
    }

    private fun ImageView.bitmap(): Bitmap = (drawable as BitmapDrawable).bitmap

    private fun dp(pixels: Int): Dp = Dp(pixels / paparazzi.context.resources.displayMetrics.density)

    // The first and the last row with something drawn on it.
    private fun Bitmap.inkRows(): IntRange {
        val rows = (0 until height).filter { y -> (0 until width).any { x -> getPixel(x, y) ushr 24 > Faint } }
        return rows.first()..rows.last()
    }

    private companion object {
        val FontScales = listOf(1f, 1.3f, 2f)

        const val Rounding = 0.001f

        // On this phone, 3.5 pixels a dp.
        const val Pixel = 1 / 3.5f + Rounding
        const val HalfPixel = 0.5f / 3.5f + Rounding

        // A pixel the edge of a letter barely touches.
        const val Faint = 64
    }
}
