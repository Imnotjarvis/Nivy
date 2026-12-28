package com.nivy.widget.balance

import com.nivy.base.model.AmountGroup
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.base.resource.TestResourceProvider
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.BalanceChange
import com.nivy.data.model.Category
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.features.BoolFeature
import com.nivy.domain.features.Features
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.domain.usecase.split.LeftADayUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.domain.usecase.wallet.WalletIncomeExpenseUseCase
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.utils.AmountKind
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class WalletBalanceWidgetNumbersTest {
    private val timeConverter = TestTimeConverter()
    private val month = slot<ClosedTimeRange>()
    private lateinit var clock: TimeProvider
    private val leftADayUseCase = mockk<LeftADayUseCase> {
        coEvery { leftADay(any(), any(), any(), any()) } returns LeftADay(amount = 34.72, lastDay = false)
    }

    @Test
    fun `the widget shows the balance, and the income and expenses of the month from the person's start day`() =
        runTest {
            // given: the month starts on the 15th, and today is November 20th
            val numbers = numbers(today = November20, startDay = 15)

            // when
            val shown = numbers.load()

            // then
            shown shouldBe WalletBalanceWidgetNumbers.Shown(
                appLocked = false,
                currency = "EUR",
                balance = 2_419.5,
                income = 2_500.0,
                expense = 80.5,
                period = "Nov 15 - Dec 14",
                inMonth = "since Nov 15",
                inMonthShort = "since Nov 15",
                leftADay = LeftADay(amount = 34.72, lastDay = false),
                hidden = emptySet(),
                hidesFlowSign = false,
                numberFormat = NumberDisplayFormat.PHONE,
                theme = Theme.AUTO,
                palette = ColorPalette.NIVY,
                minimalColors = false,
            )
            with(timeConverter) {
                month.captured.from.toLocalDate() shouldBe LocalDate.of(2026, 11, 15)
                month.captured.to.toLocalDate() shouldBe LocalDate.of(2026, 12, 14)
            }
        }

    @Test
    fun `the widget names the month as Home's month chip does, by its name when months start on the 1st`() =
        runTest {
            // given: months start on the 1st, and today is December 14th
            val numbers = numbers(today = December14, startDay = 1)

            // when
            val shown = numbers.load()

            // then: in a sentence too, whole and short
            shown.period shouldBe "December"
            shown.inMonth shouldBe "in December"
            shown.inMonthShort shouldBe "in Dec"
        }

    @Test
    fun `a month from another start day is named by its first and last days, in the settings' date format`() =
        runTest {
            // given: the month starts on the 15th, today is November 20th, and dates are day first
            val numbers = numbers(today = November20, startDay = 15, format = DateDisplayFormat.DAY_MONTH_YEAR)

            // when
            val shown = numbers.load()

            // then: and in a sentence by its first
            shown.period shouldBe "15 Nov - 14 Dec"
            shown.inMonth shouldBe "since 15 Nov"
            shown.inMonthShort shouldBe "since 15 Nov"
        }

    @Test
    fun `a day of another year keeps its year, as the app writes dates`() = runTest {
        // given: today is December 20th, so this month runs from December 15th to January 14th
        val numbers = numbers(today = December20, startDay = 15)

        // then
        numbers.load().period shouldBe "Dec 15 - Jan 14, 2027"
    }

    @Test
    fun `a month that started the year before has its year at both ends, as the app writes a range`() = runTest {
        // given: today is January 10th, so this month runs from December 15th to January 14th
        val numbers = numbers(today = January10, startDay = 15)

        // when
        val shown = numbers.load()

        // then: but for where there's little room
        shown.period shouldBe "Dec 15, 2026 - Jan 14, 2027"
        shown.inMonth shouldBe "since Dec 15, 2026"
        shown.inMonthShort shouldBe "since Dec 15"
    }

    @Test
    fun `what's left a day is asked for as Home asks for it, and only while its line is on there`() = runTest {
        // given
        val asked = slot<Int>()
        coEvery { leftADayUseCase.leftADay(capture(asked), Accounts, Categories, "EUR") } returns
            LeftADay(amount = 12.5, lastDay = true)

        // then
        numbers(November20, startDay = 15).load().leftADay shouldBe LeftADay(amount = 12.5, lastDay = true)
        asked.captured shouldBe 15
        numbers(November20, startDay = 15, leftADayOnHome = false).load().leftADay shouldBe null
        coVerify(exactly = 1) { leftADayUseCase.leftADay(any(), any(), any(), any()) }
    }

    @Test
    fun `the widget takes its theme, its colors, its number format and Hide amounts from the settings`() = runTest {
        // given
        val numbers = numbers(
            today = November20,
            startDay = 15,
            theme = Theme.DARK,
            palette = ColorPalette.PINK,
            minimal = true,
            hides = true,
            numbersIn = NumberDisplayFormat.COMMA,
            locked = true,
        )

        // when
        val shown = numbers.load()

        // then
        shown.appLocked shouldBe true
        shown.hidden shouldBe AmountGroup.All
        shown.numberFormat shouldBe NumberDisplayFormat.COMMA
        shown.theme shouldBe Theme.DARK
        shown.palette shouldBe ColorPalette.PINK
        shown.minimalColors shouldBe true
    }

    @Test
    fun `the widget hides the amounts chosen in the settings, and none while Hide amounts is off`() = runTest {
        // given
        val balances = setOf(AmountGroup.BALANCES)

        // then
        numbers(November20, startDay = 15, hides = true, toHide = balances).load().hidden shouldBe balances
        numbers(November20, startDay = 15, hides = false, toHide = balances).load().hidden shouldBe emptySet()
    }

    @Test
    fun `a month whose income only tells a balance hides it with whichever amount is hidden`() = runTest {
        // given: the month an account was added with what it held
        val spending = setOf(AmountGroup.SPENDING)
        suspend fun hidden(hides: Boolean) =
            numbers(November20, startDay = 15, hides = hides, toHide = spending, incomeKind = AmountKind.Mixed)
                .load().hidden

        // then
        hidden(hides = true) shouldBe spending + AmountGroup.INCOME
        hidden(hides = false) shouldBe emptySet()
    }

    @Test
    fun `the cash flow's sign hides while some of what it comes from hides and some amounts show`() = runTest {
        val signHides = mapOf(
            setOf(AmountGroup.BALANCES) to false,
            setOf(AmountGroup.INCOME) to true,
            setOf(AmountGroup.SPENDING) to true,
            setOf(AmountGroup.INCOME, AmountGroup.SPENDING) to true,
            // With everything hidden, there's nothing it could be put beside.
            AmountGroup.All to false,
        )
        for ((toHide, hides) in signHides) {
            withClue("hides $toHide") {
                numbers(November20, startDay = 15, hides = true, toHide = toHide).load().hidesFlowSign shouldBe hides
                numbers(November20, startDay = 15, hides = false, toHide = toHide).load().hidesFlowSign shouldBe false
            }
        }
    }

    @Test
    fun `in a month whose income tells a balance, the cash flow's sign hides with the balances too`() = runTest {
        for (toHide in listOf(setOf(AmountGroup.BALANCES), setOf(AmountGroup.BALANCES, AmountGroup.SPENDING))) {
            withClue("hides $toHide") {
                // given: the month an account was added with what it held
                val numbers =
                    numbers(November20, startDay = 15, hides = true, toHide = toHide, incomeKind = AmountKind.Mixed)

                // then: as on Home, by what the settings hide, not by all that ends up hidden
                numbers.load().hidesFlowSign shouldBe true
            }
        }
    }

    @Test
    fun `until onboarding saves the settings, the widget follows the phone's light or dark, as the app does`() =
        runTest {
            numbers(today = November20, startDay = 15, theme = null).load().theme shouldBe Theme.AUTO
        }

    @Test
    fun `the widget is drawn again when the next month starts, by the person's start day`() = runTest {
        // given: the month starts on the 15th, and today is November 20th, at noon
        val numbers = numbers(today = November20, startDay = 15)

        // then: the next month starts on December 15th, at midnight
        numbers.untilNextRedraw() shouldBe Duration.ofDays(24).plusHours(12)
    }

    @Test
    fun `when months start on the 1st, the next one starts on the 1st`() = runTest {
        // given: today is December 14th, at noon
        val numbers = numbers(today = December14, startDay = 1)

        // then: the next month starts on January 1st, at midnight
        numbers.untilNextRedraw() shouldBe Duration.ofDays(17).plusHours(12)
    }

    @Test
    fun `a start day past a month's end starts the next month on that month's last day`() = runTest {
        // given: months start on the 31st, and today is February 10th, 2027, at noon
        val numbers = numbers(today = February10, startDay = 31)

        // then: the next month starts on February 28th, at midnight
        numbers.untilNextRedraw() shouldBe Duration.ofDays(17).plusHours(12)
    }

    @Test
    fun `read just before a month ends, the widget is drawn again as the next one starts, though it has by then`() =
        runTest {
            // given: read in December's last second, as midnight passes before the next redraw is asked for
            val since = Instant.parse("2026-12-31T23:59:59Z")
            val numbers = numbers(today = January1, startDay = 1)

            // then: at midnight, not as January ends
            numbers.untilNextRedraw(since, leftADay = null) shouldBe Duration.ofSeconds(1)
        }

    @Test
    fun `paid ahead of its date, a transaction has the widget drawn again as it comes into the balance`() = runTest {
        // given: today is December 14th, at noon
        val numbers = numbers(
            today = December14,
            startDay = 1,
            comesIn = listOf("2026-12-20T18:30:00Z", "2026-12-28T09:00:00Z"),
        )

        // then: the first of them
        numbers.untilNextRedraw() shouldBe Duration.ofDays(6).plusHours(6).plusMinutes(30)
    }

    @Test
    fun `drawn as a transaction comes in, the widget waits for the next one, not for it again`() = runTest {
        // given
        val numbers = numbers(
            today = December14,
            startDay = 1,
            comesIn = listOf("2026-12-14T12:00:00Z", "2026-12-15T12:00:00Z"),
        )

        // then
        numbers.untilNextRedraw() shouldBe Duration.ofDays(1)
    }

    @Test
    fun `while there's something left a day, the widget is drawn again as the next day starts`() = runTest {
        // given: today is December 14th, at noon
        val numbers = numbers(today = December14, startDay = 1)

        // then: at midnight, and at each one after it, up to the next month's first
        numbers.untilNextRedraw(LeftADay(amount = 34.72, lastDay = false)) shouldBe Duration.ofHours(12)
    }

    @Test
    fun `a transaction that comes in before the day ends has the widget drawn again first`() = runTest {
        // given: today is December 14th, at noon
        val numbers = numbers(
            today = December14,
            startDay = 1,
            comesIn = listOf("2026-12-14T18:30:00Z", "2026-12-20T18:30:00Z"),
        )

        // then
        numbers.untilNextRedraw(LeftADay(amount = 34.72, lastDay = false)) shouldBe Duration.ofHours(6).plusMinutes(30)
    }

    @Test
    fun `the last one in, the widget waits for the next month, and one paid ahead for after it waits too`() = runTest {
        // given
        val numbers = numbers(
            today = December14,
            startDay = 1,
            comesIn = listOf("2026-12-14T12:00:00Z", "2027-01-05T12:00:00Z"),
        )

        // then: January 1st, at midnight
        numbers.untilNextRedraw() shouldBe Duration.ofDays(17).plusHours(12)
    }

    // Asked for at noon, as each of the days here is.
    private suspend fun WalletBalanceWidgetNumbers.untilNextRedraw(leftADay: LeftADay? = null): Duration =
        untilNextRedraw(since = clock.utcNow(), leftADay = leftADay)

    private fun numbers(
        today: TimeProvider,
        startDay: Int,
        // when what's paid comes into the balance, oldest first
        comesIn: List<String> = emptyList(),
        format: DateDisplayFormat = DateDisplayFormat.Default,
        // null for no settings saved yet
        theme: Theme? = Theme.AUTO,
        palette: ColorPalette = ColorPalette.NIVY,
        minimal: Boolean = false,
        hides: Boolean = false,
        toHide: Set<AmountGroup> = AmountGroup.All,
        incomeKind: AmountKind = AmountKind.Income,
        numbersIn: NumberDisplayFormat = NumberDisplayFormat.Default,
        locked: Boolean = false,
        leftADayOnHome: Boolean = true,
    ) = WalletBalanceWidgetNumbers(
        context = mockk(),
        appPreferences = mockk<AppPreferences> {
            coEvery { startDayOfMonth() } returns startDay
            coEvery { isAppLockEnabled() } returns locked
            coEvery { settings() } returns theme?.let {
                AppSettings(theme = it, baseCurrency = "EUR", bufferAmount = 0.0)
            }
            every { colorPalette } returns flowOf(palette)
            every { minimalColors } returns flowOf(minimal)
            every { hideAmounts } returns flowOf(hides)
            every { amountsToHide } returns flowOf(toHide)
            every { numberFormat } returns flowOf(numbersIn)
            every { dateFormat } returns flowOf(format)
        },
        currencyRepository = mockk<CurrencyRepository> {
            coEvery { getBaseCurrency() } returns AssetCode.unsafe("EUR")
        },
        walletBalanceUseCase = mockk<WalletBalanceUseCase> {
            coEvery { balance(baseCurrency = "EUR") } returns BigDecimal("2419.50")
        },
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns Accounts },
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns Categories },
        leftADayUseCase = leftADayUseCase,
        features = mockk<Features> {
            every { this@mockk.leftADayOnHome } returns
                mockk<BoolFeature> { coEvery { isEnabled(any()) } returns leftADayOnHome }
        },
        transactionRepository = mockk<TransactionRepository> {
            coEvery { balanceChanges(any(), any()) } answers {
                comesIn.map { BalanceChange(accountId = UUID(0, 1), time = Instant.parse(it), amount = -12.5) }
                    .filter { it.time in firstArg<Instant>()..secondArg<Instant>() }
            }
        },
        walletIncomeExpenseUseCase = mockk<WalletIncomeExpenseUseCase> {
            coEvery {
                incomeExpense(baseCurrency = "EUR", accounts = Accounts, range = capture(month))
            } returns IncomeExpensePair(BigDecimal("2500"), BigDecimal("80.50"), incomeKind)
        },
        timeProvider = today,
        timeConverter = timeConverter,
        resourceProvider = TestResourceProvider().apply {
            putString(R.string.december, "December")
            putString(R.string.widget_in_month, "in %1\$s")
            putString(R.string.widget_since_day, "since %1\$s")
        },
    ).also { clock = today }

    private companion object {
        val Accounts = listOf(mockk<Account>())
        val Categories = listOf(mockk<Category>())

        /** November 20, 2026, noon, in UTC. */
        val November20 = FixedTimeProvider(LocalDateTime.of(2026, 11, 20, 12, 0))
        val December14 = FixedTimeProvider(LocalDateTime.of(2026, 12, 14, 12, 0))
        val December20 = FixedTimeProvider(LocalDateTime.of(2026, 12, 20, 12, 0))
        val January1 = FixedTimeProvider(LocalDateTime.of(2027, 1, 1, 0, 0, 1))
        val January10 = FixedTimeProvider(LocalDateTime.of(2027, 1, 10, 12, 0))
        val February10 = FixedTimeProvider(LocalDateTime.of(2027, 2, 10, 12, 0))
    }
}
