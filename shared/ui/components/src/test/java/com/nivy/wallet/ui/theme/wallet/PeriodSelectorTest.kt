package com.nivy.wallet.ui.theme.wallet

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.floats.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

/**
 * The bar of the period a page shows, on December 28, 2026, on a phone 360 dp wide: what a tap on each
 * of its parts does, and the room they keep, whatever the period's name and the size of the text. Read
 * from the parts laid out, and tapped as a finger taps them.
 */
@RunWith(TestParameterInjector::class)
class PeriodSelectorTest {
    private lateinit var root: RootForTest
    private var parts: List<Part> = emptyList()
    private var name: Name? = null
    private val tapped = mutableListOf<Tap>()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        parts = partsLaidOut()
        name = nameLaidOut()
    }

    enum class Tap { Previous, Choose, ThisMonth, Next }

    enum class Named(val period: TimePeriod, val startDay: Int = 1) {
        ThisYears(September),
        AnotherYears(September2023),
        ByItsDays(September2023, startDay = 25),
    }

    @Test
    fun `the x goes back to this month, also when tapped 22 dp above or below its middle`() {
        // when
        tap(below = listOf(-22, 0, 22)) { parts.single { it.description == ThisMonth } }

        // then
        tapped shouldBe listOf(Tap.ThisMonth, Tap.ThisMonth, Tap.ThisMonth)
    }

    @Test
    fun `the name opens the choice of a period`() {
        // when
        tap { parts.single { it.text == "September" } }

        // then
        tapped shouldBe listOf(Tap.Choose)
    }

    @Test
    fun `the arrows step to the month before and the one after`() {
        // when
        tap { parts.first() }
        tap { parts.last() }

        // then
        tapped shouldBe listOf(Tap.Previous, Tap.Next)
    }

    @Test
    fun `this month has no x`() {
        // when
        draw { Bar(December, onThisMonth = null) }

        // then
        parts.map { it.text } shouldBe listOf(null, "December", null)
        parts.map { it.description } shouldNotContain ThisMonth
    }

    @Test
    fun `the arrows and the x keep their room, and the name is whole`(
        @TestParameter named: Named,
        @TestParameter("1.0", "1.3", "2.0") textSize: Float,
    ) {
        // when
        draw(textSize) { Bar(named.period, startDay = named.startDay) }

        // then
        val previous = parts.first()
        val label = parts.single { it.text != null }
        val back = parts.single { it.description == ThisMonth }
        val next = parts.last()
        listOf(previous, back, next).map { it.widthDp to it.heightDp } shouldBe listOf(Arrow, Cross, Arrow)
        val name = checkNotNull(name)
        previous.at.right shouldBeLessThanOrEqual label.at.left
        name.at.right shouldBeLessThanOrEqual back.at.left
        back.at.right shouldBeLessThanOrEqual label.at.right
        label.at.right shouldBeLessThanOrEqual next.at.left
        // Its lines end between words, and none is cut.
        name.lines.joinToString(" ") shouldBe label.text
        name.isCut shouldBe false
    }

    @Test
    fun `days too long for a line break between the two dates, 8 dp clear of the bar`(
        @TestParameter("true", "false") hasCross: Boolean,
    ) {
        // when: with the x there's no room for the calendar beside a date, without it there is
        draw { Bar(September2023, startDay = 25, onThisMonth = {}.takeIf { hasCross }) }

        // then
        val name = checkNotNull(name)
        val label = parts.single { it.text != null }
        name.lines shouldBe listOf("Sep\u00A025, 2023\u00A0-", "Oct\u00A024, 2023")
        (name.at.top - label.at.top) / PxPerDp shouldBe 8.0
        (label.at.bottom - name.at.bottom) / PxPerDp shouldBe 8.0
        // and in its middle: as far from the label's start as what the x draws is from its end
        if (hasCross) (name.at.left - label.at.left) / PxPerDp shouldBe 18.0
    }

    @Test
    fun `a month without room for its name beside the x is written short, and read whole`() {
        // when
        draw(textSize = 2f) { Bar(September) }

        // then
        checkNotNull(name).lines shouldBe listOf("Sep")
        parts.single { it.text == "Sep" }.description shouldBe "September"
    }

    // Draws this year's September and taps the middle of the part that [find] finds, or as many dp
    // [below] it, one after the other.
    private fun tap(below: List<Int> = listOf(0), find: () -> Part) {
        useNarrowPhone()
        paparazzi.gif(start = 0, end = 600, fps = 25) {
            OnScreen {
                Bar(September)
                val view = LocalView.current
                LaunchedEffect(view) {
                    repeat(2) { withFrameNanos {} }
                    val middle = find().at.center
                    below.forEach { dp ->
                        val at = middle + Offset(0f, (dp * PxPerDp).toFloat())
                        val down = SystemClock.uptimeMillis()
                        view.send(MotionEvent.ACTION_DOWN, at, down)
                        withFrameNanos {}
                        view.send(MotionEvent.ACTION_UP, at, down)
                        withFrameNanos {}
                    }
                }
            }
        }
    }

    private fun View.send(action: Int, at: Offset, down: Long) {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, at.x, at.y, 0)
        dispatchTouchEvent(event)
        event.recycle()
    }

    private fun draw(textSize: Float = 1f, bar: @Composable () -> Unit) {
        useNarrowPhone(textSize)
        paparazzi.snapshot { OnScreen(bar) }
    }

    private fun useNarrowPhone(textSize: Float = 1f) = paparazzi.unsafeUpdateConfig(
        deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = NarrowWidth, fontScale = textSize)
    )

    @Composable
    private fun OnScreen(content: @Composable () -> Unit) {
        NivyPreview(timeProvider = December28) {
            root = LocalView.current as RootForTest
            content()
        }
    }

    @Composable
    private fun Bar(
        period: TimePeriod,
        startDay: Int = 1,
        onThisMonth: (() -> Unit)? = { tapped += Tap.ThisMonth },
    ) {
        LocalPeriodState.current.setStartDayOfMonth(startDay)
        PeriodSelector(
            period = period,
            onPreviousMonth = { tapped += Tap.Previous },
            onNextMonth = { tapped += Tap.Next },
            onShowChoosePeriodModal = { tapped += Tap.Choose },
            onThisMonth = onThisMonth,
        )
    }

    // What there is to tap, from left to right, as TalkBack finds it.
    private fun partsLaidOut(): List<Part> = nodes(merged = true)
        .filter { SemanticsActions.OnClick in it.config }
        .map { node ->
            Part(
                at = node.boundsInRoot,
                text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text },
                description = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(),
            )
        }
        .sortedBy { it.at.left }

    // The period's name, the bar's only text.
    private fun nameLaidOut(): Name = nodes(merged = false).single { SemanticsProperties.Text in it.config }.let {
        val layout = mutableListOf<TextLayoutResult>()
        checkNotNull(it.config[SemanticsActions.GetTextLayoutResult].action)(layout)
        Name(at = it.boundsInRoot, layout = layout.single())
    }

    private fun nodes(merged: Boolean): List<SemanticsNode> =
        root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = merged)

    // A part of the bar, in pixels from the screen's top left.
    private class Part(val at: Rect, val text: String?, val description: String?) {
        val widthDp = at.width / PxPerDp
        val heightDp = at.height / PxPerDp
    }

    private class Name(val at: Rect, layout: TextLayoutResult) {
        val lines = List(layout.lineCount) { line ->
            layout.layoutInput.text.substring(layout.getLineStart(line), layout.getLineEnd(line, visibleEnd = true))
        }
        val isCut = layout.didOverflowHeight
    }

    private companion object {
        val December28 = FixedTimeProvider(LocalDateTime.of(2026, 12, 28, 15, 5))
        val December = TimePeriod(month = Month.fromMonthValue(12), year = 2026)
        val September = TimePeriod(month = Month.fromMonthValue(9), year = 2026)
        val September2023 = TimePeriod(month = Month.fromMonthValue(9), year = 2023)

        // What TalkBack calls the ×.
        const val ThisMonth = "This month"

        // 360 dp at the Pixel 6 Pro's density, 3.5 pixels a dp.
        const val NarrowWidth = 1_260

        // The room of an arrow and of the ×, across and down, in dp.
        val Arrow = 48.0 to 48.0
        val Cross = 56.0 to 48.0
    }
}
