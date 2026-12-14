package com.nivy.reports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.withCompositionLocals
import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.TransactionType
import com.nivy.base.resource.TestResourceProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.time.DateFormatState
import com.nivy.ui.time.DevicePreferences
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.ui.time.impl.NivyTimeFormatter
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.Locale
import java.util.UUID

/**
 * What the line under a report's title says it covers, part by part, on December 14, 2026: four
 * accounts and three categories to choose from, in EUR.
 */
class ReportScopeTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `everything chosen is said as all of it, the types in the app's order`() {
        // given every type, chosen in another order, every account and every category
        val filter = December.copy(
            trnTypes = listOf(TransactionType.TRANSFER, TransactionType.EXPENSE, TransactionType.INCOME),
        )

        // when
        val scope = words { scopeOf(filter) }

        // then
        scope shouldBe listOf("December", "all accounts", "all categories", "income, expenses and transfers")
    }

    @Test
    fun `one account, category or type is said by its name`() {
        // given
        val filter = December.copy(
            trnTypes = listOf(TransactionType.EXPENSE),
            accounts = listOf(Cash),
            categories = listOf(Groceries),
        )

        // when
        val scope = words { scopeOf(filter) }

        // then
        scope shouldBe listOf("December", "Cash", "Groceries", "expenses")
    }

    @Test
    fun `some of the accounts and categories are counted, and a range of days is said from and to`() {
        // given two of the four accounts and two of the three categories, from October to December
        val filter = December.copy(
            trnTypes = listOf(TransactionType.EXPENSE, TransactionType.INCOME),
            period = TimePeriod(
                fromToRange = FromToTimeRange(
                    from = Instant.parse("2026-10-01T00:00:00Z"),
                    to = Instant.parse("2026-12-31T23:59:59Z"),
                ),
            ),
            accounts = listOf(Cash, Dsk),
            categories = listOf(Salary, Groceries),
        )

        // when
        val scope = words { scopeOf(filter) }

        // then
        scope shouldBe listOf("Oct 1 - Dec 31", "2 accounts", "2 categories", "income and expenses")
    }

    @Test
    fun `the amounts kept are said as a range, a floor or a ceiling, in the base currency`() {
        // given
        val between = December.copy(minAmount = 50.0, maxAmount = 2_000.0)
        val from = December.copy(minAmount = 50.0)
        val upTo = December.copy(maxAmount = 2_000.0)

        // when
        val betweenScope = words { scopeOf(between) }
        val fromScope = words { scopeOf(from) }
        val upToScope = words { scopeOf(upTo) }

        // then
        betweenScope.drop(Everything.size) shouldBe listOf("50.00 to 2,000.00 EUR")
        fromScope.drop(Everything.size) shouldBe listOf("50.00 EUR or more")
        upToScope.drop(Everything.size) shouldBe listOf("up to 2,000.00 EUR")
    }

    @Test
    fun `one keyword is quoted and more are counted, those kept then those left out`() {
        // given
        val one = December.copy(includeKeywords = listOf("rent"), excludeKeywords = listOf("deposit"))
        val more = December.copy(
            includeKeywords = listOf("rent", "bills"),
            excludeKeywords = listOf("deposit", "refund", "fee"),
        )

        // when
        val oneScope = words { scopeOf(one) }
        val moreScope = words { scopeOf(more) }

        // then
        oneScope.drop(Everything.size) shouldBe listOf("with \"rent\"", "without \"deposit\"")
        moreScope.drop(Everything.size) shouldBe listOf("with any of 2 keywords", "without any of 3 keywords")
    }

    @Test
    fun `one tag is said by its name, more are counted, and so is one no longer found`() {
        // given
        val one = December.copy(includedTags = listOf(Holiday.id), excludedTags = listOf(Work.id))
        val more = December.copy(includedTags = listOf(Holiday.id, Work.id))
        val deleted = December.copy(excludedTags = listOf(TagId(UUID(0, 99))))

        // when
        val oneScope = words { scopeOf(one) }
        val moreScope = words { scopeOf(more) }
        val deletedScope = words { scopeOf(deleted) }

        // then
        oneScope.drop(Everything.size) shouldBe listOf("tagged Holiday", "not tagged Work")
        moreScope.drop(Everything.size) shouldBe listOf("with any of 2 tags")
        deletedScope.drop(Everything.size) shouldBe listOf("without 1 tag")
    }

    @Test
    fun `the filter's period button writes the period as the scope does`() {
        // given
        val lastYear = TimePeriod(month = Month.fromMonthValue(11), year = 2025)

        // when
        val period = words { periodInWords(lastYear) }

        // then
        period shouldBe "Nov, 2025"
    }

    @Composable
    @ReadOnlyComposable
    private fun scopeOf(filter: ReportFilter): List<String> = reportScope(
        filter = filter,
        accounts = Accounts,
        categories = Categories,
        tags = listOf(Holiday, Work),
        currency = "EUR",
    )

    // [text] as it reads on December 14, 2026, in UTC, with months starting on the 1st.
    private fun <T> words(text: @Composable () -> T): T {
        val converter = TestTimeConverter()
        val formatter = NivyTimeFormatter(
            resourceProvider = TestResourceProvider(),
            timeProvider = December14,
            converter = converter,
            devicePreferences = object : DevicePreferences {
                override fun is24HourFormat() = true
            },
            dateFormatState = DateFormatState(),
        )
        val said = mutableListOf<T>()
        runComposeTest(
            present = {
                withCompositionLocals(
                    LocalPeriodState provides PeriodState(December14),
                    LocalTimeProvider provides December14,
                    LocalTimeConverter provides converter,
                    LocalTimeFormatter provides formatter,
                ) {
                    text()
                }
            },
            context = paparazzi.context,
        ) { said += this }
        return said.single()
    }

    private companion object {
        /** December 14, 2026, noon, in UTC. */
        val December14 = FixedTimeProvider(LocalDateTime.of(2026, 12, 14, 12, 0))

        val Cash = previewAccount("Cash", color = Palette.Green, currency = "EUR", id = UUID(0, 1))
        val Dsk = previewAccount("DSK", color = Palette.Blue3, currency = "EUR", id = UUID(0, 2))
        val Phyre = previewAccount("phyre", color = Palette.Orange, currency = "EUR", id = UUID(0, 3))
        val Revolut = previewAccount("Revolut", color = Palette.Nivy, currency = "EUR", id = UUID(0, 4))
        val Accounts = listOf(Cash, Dsk, Phyre, Revolut)

        val Salary = previewCategory("Salary", id = UUID(0, 11))
        val Groceries = previewCategory("Groceries", id = UUID(0, 12))
        val Home = previewCategory("Home", id = UUID(0, 13))
        val Categories = listOf(Salary, Groceries, Home)

        val Holiday = tag("Holiday", 21)
        val Work = tag("Work", 22)

        /** December, everything in it: as a new filter starts. */
        val December = ReportFilter.everything(
            accounts = Accounts,
            categories = Categories,
            period = TimePeriod(month = Month.fromMonthValue(12), year = 2026),
        )

        /** What [December] says before any amounts, keywords or tags. */
        val Everything = listOf("December", "all accounts", "all categories", "income, expenses and transfers")

        fun tag(name: String, id: Long) = Tag(
            id = TagId(UUID(0, id)),
            name = NotBlankTrimmedString.unsafe(name),
            creationTimestamp = Instant.EPOCH,
        )
    }
}
