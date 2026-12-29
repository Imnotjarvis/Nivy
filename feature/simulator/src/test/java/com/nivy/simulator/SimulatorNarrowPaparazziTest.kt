package com.nivy.simulator

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.simulator.item.ItemDraft
import com.nivy.ui.testing.NarrowPhone
import com.nivy.ui.testing.PanelsFrame
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The simulator on a phone 360 dp wide, no name or note of it cut: a usual month, two years month by month
 * with a month past the cap picked beside the highest, and a loan's tiles, its amounts level, in normal and
 * larger text; a loan's sheet in larger text, with nothing to borrow; and the sheet that adds it all as
 * planned payments.
 */
@RunWith(TestParameterInjector::class)
class SimulatorNarrowPaparazziTest : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    enum class TextSize(val scale: Float, val height: Int) { Normal(1f, 2_248), Larger(1.3f, 3_230) }

    @Test
    fun `snapshot the months and a loan on a narrow phone`(@TestParameter textSize: TextSize) {
        val items = SimulatorSample.Items.mapIndexed { index, item ->
            if (index == 0) item.copy(title = NotBlankTrimmedString.unsafe("Loan for the family's new car")) else item
        }
        val state = SimulatorSample.state(items = items)
        paparazzi.unsafeUpdateConfig(
            deviceConfig = phoneAt2x(width = 720, height = textSize.height).copy(fontScale = textSize.scale),
        )
        snapshot(PaparazziTheme.Light) {
            NivyPreview(timeProvider = SimulatorSample.November9) {
                PanelsFrame(
                    listOf(
                        { UsualMonthPanel(checkNotNull(state.projection).most.month, state.items, "EUR") },
                        { PressurePanel(SimulatorSample.PastTheCap, selected = 4, state.items, "EUR", onSelect = {}) },
                        {
                            val financing = financing(SimulatorSample.Loan, factor = 1.0)
                            FinancingTiles(financing, "EUR", monthlyInBase = financing.monthly, moneyIn = 1_980.0)
                        },
                    )
                )
            }
        }
    }

    @Test
    fun `snapshot a loan's sheet with nothing to borrow on a narrow phone, in larger text`() {
        val draft = ItemDraft.of(SimulatorSample.Items.first()).copy(id = null, downPayment = 15_900.0, payment = 250.0)
        paparazzi.unsafeUpdateConfig(
            deviceConfig = phoneAt2x(width = 720, height = 2_700).copy(fontScale = TextSize.Larger.scale),
        )
        snapshot(PaparazziTheme.Light) {
            NivyPreview(timeProvider = SimulatorSample.November9) {
                SimulatorUi(state = SimulatorSample.state(sheet = SimulatorSample.sheet(draft)), onEvent = {})
            }
        }
    }

    @Test
    fun `snapshot adding as planned payments on a narrow phone`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        snapshot(PaparazziTheme.Light) {
            NivyPreview(timeProvider = SimulatorSample.November9) {
                SimulatorUi(state = SimulatorSample.state(plan = SimulatorSample.plan()), onEvent = {})
            }
        }
    }
}
