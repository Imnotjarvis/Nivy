package com.nivy.balance.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.android.resources.Density
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.balance.BalanceSample
import com.nivy.balance.detail.MonthDetail
import com.nivy.balance.usecase.MonthDetailUseCase
import com.nivy.base.model.Theme
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.insights.PanelKind
import com.nivy.data.repository.TransactionRepository
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.insights.PanelInput
import com.nivy.wallet.ui.insights.PanelsAsked
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * The panels Balance lends Insights' answers, under each other as an answer has them, each drawn from
 * what it keeps: November's on its 9th; then, read on its 20th, October's, over, set against all of
 * September, and November's balance as it is without a forecast, down to its lowest as planned, where
 * the 9th is no longer today. In light and dark, in both color modes. Drawn at twice the size of a dp on
 * a phone as wide as a Pixel 6 Pro, in a frame as tall as they are, above a navigation bar of three
 * buttons.
 */
@RunWith(TestParameterInjector::class)
class BalanceScreenPanelsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the running month's panels`() = panels(lent(), RunningMonth, readOn = BalanceSample.November9)

    @Test
    fun `snapshot a finished month's panels, and a balance without a forecast, read on a later day`() = panels(
        lent(month = YearMonth.of(2026, 10)) +
            lent(november = November.copy(outlook = null)).take(1),
        OtherStates,
        readOn = FixedTimeProvider(LocalDateTime.of(2026, 11, 20, 12, 0)),
    )

    // Every panel lent, drawn from what an answer to a question asked on November 9th, over the days since
    // October 1st, keeps of it: of the [month] it names, or of [november] as the screen has it.
    private fun lent(month: YearMonth? = null, november: MonthDetail = November): List<@Composable () -> Unit> {
        val screen = BalanceScreenPanels(
            monthDetailUseCase = mockk<MonthDetailUseCase> {
                coEvery { detail(any(), any(), any()) } answers {
                    if (firstArg<TimePeriod>().month?.monthValue == 11) november else BalanceSample.FinishedOctober
                }
            },
            transactionRepository = mockk<TransactionRepository> {
                coEvery { findFirstPaidTime() } returns Instant.parse("2026-01-01T09:00:00Z")
            },
            timeProvider = BalanceSample.November9,
            timeConverter = TestTimeConverter(),
        )
        val asked = PanelsAsked(LocalDate.of(2026, 10, 1)..LocalDate.of(2026, 11, 9), startDayOfMonth = 1, "EUR")
        return runBlocking {
            val ready = screen.ready(asked).associateBy { it.kind }
            listOf(PanelKind.MonthBalance, PanelKind.DailyBars, PanelKind.Pace).map { kind ->
                val kept = checkNotNull(ready.getValue(kind).data(PanelInput(month = month)))
                checkNotNull(screen.panels.first { it.kind == kind }.drawing(kept))
            }
        }
    }

    // [drawn] under each other, 16 dp apart, in a frame [height] pixels tall, on the day the answer is [readOn].
    private fun panels(drawn: List<@Composable () -> Unit>, height: Int, readOn: TimeProvider) {
        paparazzi.unsafeUpdateConfig(deviceConfig = Phone.copy(screenHeight = height))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = readOn,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    drawn.forEach { panel -> panel() }
                }
            }
        }
    }

    private companion object {
        val November: MonthDetail = checkNotNull(BalanceSample.State.detail)

        // A Pixel 6 Pro's screen, 411 dp wide, at 2 pixels a dp.
        val Phone = DeviceConfig.PIXEL_6_PRO.copy(
            screenWidth = 822,
            screenHeight = 1_782,
            xdpi = 320,
            ydpi = 320,
            density = Density.XHIGH,
        )

        // 1,068 dp: the running month's three panels, 16 dp under the frame's top and 16 dp over the
        // navigation bar.
        const val RunningMonth = 2_136

        // 1,269.5 dp: a finished month's three, and the running one's balance without a forecast.
        const val OtherStates = 2_539
    }
}
