package com.nivy.transactions.insights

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
import com.nivy.base.model.AccountType
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Account
import com.nivy.data.repository.AccountRepository
import com.nivy.domain.usecase.account.AccountBalanceDetails
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.transactions.AccountInvestmentData
import com.nivy.transactions.MonthValue
import com.nivy.transactions.NextDays
import com.nivy.transactions.NextDaysLoader
import com.nivy.transactions.insights.LentSample.Asked
import com.nivy.transactions.insights.LentSample.BelowToday
import com.nivy.transactions.insights.LentSample.BelowTomorrow
import com.nivy.transactions.insights.LentSample.BrokerMonths
import com.nivy.transactions.insights.LentSample.KeptAbove
import com.nivy.transactions.insights.LentSample.Later
import com.nivy.transactions.insights.LentSample.account
import com.nivy.transactions.insights.LentSample.dec
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.insights.PanelInput
import com.nivy.wallet.ui.insights.PanelsAsked
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.YearMonth

/**
 * The panels the account page lends Insights' answers, under each other as an answer has them, each
 * drawn from what it keeps: Main Bank's next days, below zero tomorrow, and Broker's value from June to
 * November; then, five days after they were asked for, next days kept above zero with a refund that's
 * overdue, next days below zero on the first of them, and a year of an investment under a long name,
 * worth less than what was put in. In light and dark, in both color modes. Drawn at twice the size of a
 * dp on a phone as wide as a Pixel 6 Pro, in a frame as tall as they are, above a navigation bar of
 * three buttons.
 */
@RunWith(TestParameterInjector::class)
class AccountScreenPanelsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the panels the account page lends an answer`() = panels(
        lent(MainBank to BelowTomorrow) + lent(Broker, BrokerMonths, putIn = 7_000),
        height = Panels,
    )

    @Test
    fun `snapshot the panels the account page lends in their other states, read on a later day`() = panels(
        lent(MainBank to KeptAbove) + lent(MainBank to BelowToday) + lent(Retirement, RetirementYear, putIn = 4_000),
        height = OtherStates,
        on = Later,
    )

    // An account's next days, drawn from what an answer keeps of them.
    private fun lent(next: Pair<Account, NextDays>): List<@Composable () -> Unit> {
        val (account, days) = next
        return lent(
            account = account,
            balance = AccountBalanceDetails(account, days.closes.first().toBigDecimal()),
            days = days,
        )
    }

    // An investment's value over its [months], with the money [putIn], drawn from what an answer keeps of it.
    private fun lent(account: Account, months: List<MonthValue>, putIn: Int): List<@Composable () -> Unit> {
        val now = months.last().value.toBigDecimal()
        return lent(
            account = account,
            balance = AccountBalanceDetails(account, balance = now, gain = now - BigDecimal(putIn)),
            months = months,
        )
    }

    // The panels ready in an answer to a question asked on December 9th with this account alone, drawn
    // from what the answer keeps of them.
    private fun lent(
        account: Account,
        balance: AccountBalanceDetails,
        days: NextDays? = null,
        months: List<MonthValue> = emptyList(),
    ): List<@Composable () -> Unit> {
        val screen = AccountScreenPanels(
            accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(account) },
            accountBalanceUseCase = mockk<AccountBalanceUseCase> {
                coEvery { balance(any(), any()) } returns balance
            },
            exchangeUseCase = mockk(),
            nextDaysLoader = mockk<NextDaysLoader> { coEvery { load(any(), any()) } returns days },
            accountInvestmentData = mockk<AccountInvestmentData> {
                coEvery { valueChart(any(), any()) } returns months
            },
        )
        val asked = PanelsAsked(days = dec(1)..dec(9), startDayOfMonth = 1, currency = "EUR")
        return runBlocking {
            screen.ready(asked).map { ready ->
                val kept = checkNotNull(ready.data(PanelInput()))
                checkNotNull(screen.panels.first { it.kind == ready.kind }.drawing(kept))
            }
        }
    }

    // [drawn] under each other, 16 dp apart, as they read [on] a day, in a frame [height] pixels tall.
    private fun panels(drawn: List<@Composable () -> Unit>, height: Int, on: FixedTimeProvider = Asked) {
        paparazzi.unsafeUpdateConfig(deviceConfig = Phone.copy(screenHeight = height))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = on,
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
        val MainBank = account("Main Bank")
        val Broker = account("Broker", type = AccountType.INVESTMENT)

        // A name of 40 letters.
        val Retirement = account("Long-term retirement fund at Global Bank", type = AccountType.INVESTMENT)

        // 2,000 put in to start 2026 with, 1,000 more in April and in August, and a value on its way down.
        val RetirementYear = listOf(
            2_000.0 to 2_000.0,
            2_060.0 to 2_000.0,
            2_110.0 to 2_000.0,
            3_090.0 to 3_000.0,
            3_180.0 to 3_000.0,
            3_050.0 to 3_000.0,
            2_960.0 to 3_000.0,
            3_890.0 to 4_000.0,
            3_770.0 to 4_000.0,
            3_820.0 to 4_000.0,
            3_700.0 to 4_000.0,
            3_645.5 to 4_000.0,
        ).mapIndexed { index, (value, invested) -> MonthValue(YearMonth.of(2026, index + 1), value, invested) }

        // A Pixel 6 Pro's screen, 411 dp wide, at 2 pixels a dp.
        val Phone = DeviceConfig.PIXEL_6_PRO.copy(
            screenWidth = 822,
            screenHeight = 1_782,
            xdpi = 320,
            ydpi = 320,
            density = Density.XHIGH,
        )

        // 615 dp: the two panels, 16 dp under the frame's top and 16 dp over the navigation bar.
        const val Panels = 1_230

        // 898 dp: the next days in their two other states, and the investment's.
        const val OtherStates = 1_796
    }
}
