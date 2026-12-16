package com.nivy.reports

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.previewAccount
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/**
 * The report filter's sheet on December 14, 2026, with three accounts, six categories and two tags
 * to choose from: as a new one opens, with everything in this month chosen; with nothing chosen, so
 * it can't apply; with a month, an account, a category and a tag; narrowed by every part, at its
 * top and scrolled to its end; and a new one over a 48 dp navigation bar of three buttons, its
 * actions above it. Then the tags section with a tag chosen, and the amount section with its
 * minimum above its maximum. The class keeps the overlay's name, so its pictures follow on.
 */
@RunWith(TestParameterInjector::class)
class FilterOverlayPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot a new filter, everything in this month`() = shot(filter = null)

    @Test
    fun `snapshot a filter with nothing chosen`() = shot(filter = ReportFilter.emptyFilter().copy(id = UUID(0, 41)))

    @Test
    fun `snapshot a filter with everything chosen, a tag among it`() = shot(filter = Complete)

    @Test
    fun `snapshot a narrowed filter`() = shot(filter = Narrowed)

    @Test
    fun `snapshot a narrowed filter, scrolled to its end`() = shot(
        filter = Narrowed,
        scrollState = { rememberScrolledToEnd() },
    )

    @Test
    fun `snapshot the filter's buttons clear of a 3-button navigation bar`() = shot(filter = null, navigationBar = true)

    @Test
    fun `snapshot the tags section with a tag chosen`() = section {
        TagsSection(
            filter = Complete,
            tags = listOf(Holiday, Work).associateBy { it.id },
            onAddIncludedTag = {},
            onAddExcludedTag = {},
            onSetFilter = {},
        )
    }

    @Test
    fun `snapshot the amount section left open`() = section {
        AmountSection(
            baseCurrency = "EUR",
            filter = Narrowed.copy(minAmount = null, maxAmount = null),
            onEditMinimum = {},
            onEditMaximum = {},
            onSetFilter = {},
        )
    }

    @Test
    fun `snapshot the amount section with the minimum above the maximum`() = section {
        AmountSection(
            baseCurrency = "EUR",
            filter = MinimumAboveMaximum,
            onEditMinimum = {},
            onEditMaximum = {},
            onSetFilter = {},
        )
    }

    private val appTheme get() = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT

    private fun shot(
        filter: ReportFilter?,
        scrollState: @Composable () -> ScrollState = { rememberScrollState() },
        navigationBar: Boolean = false,
    ) = snapshot(theme, minimal = colors == Colors.Minimal) {
        NivyPreview(theme = appTheme, timeProvider = December14) {
            val sheet = @Composable {
                FilterSheet(
                    visible = true,
                    baseCurrency = "EUR",
                    accounts = Accounts,
                    categories = Categories,
                    allTags = persistentListOf(Holiday, Work),
                    filter = filter,
                    onClose = {},
                    onSetFilter = {},
                    onTagSearch = {},
                    scrollState = scrollState(),
                )
            }
            if (navigationBar) WithNavigationBar(height = 48.dp, content = sheet) else sheet()
        }
    }

    // Past the sheet's end, where its scroll stops. The sheet's foot is measured after what it holds,
    // so its end moves down once the sheet is first measured (the end known, no longer Int.MAX_VALUE):
    // a scroll made then starts past the end that stays.
    @Composable
    private fun rememberScrolledToEnd(): ScrollState {
        val first = remember { ScrollState(Int.MAX_VALUE) }
        val measured = first.maxValue < Int.MAX_VALUE
        return remember(measured) { if (measured) ScrollState(Int.MAX_VALUE) else first }
    }

    // A section alone, as the filter draws it.
    private fun section(content: @Composable ColumnScope.() -> Unit) =
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = appTheme, timeProvider = December14) {
                Column(Modifier.padding(top = 24.dp)) {
                    content()
                }
            }
        }

    private companion object {
        /** December 14, 2026, noon, in UTC: a new filter's month is December. */
        val December14 = FixedTimeProvider(LocalDateTime.of(2026, 12, 14, 12, 0))

        val Bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR", id = UUID(0, 10))
        val Cash = previewAccount("Cash", color = Palette.Green, icon = "cash", currency = "EUR", id = UUID(0, 11))
        val Revolut =
            previewAccount("Revolut", color = Palette.Nivy, icon = "revolut", currency = "EUR", id = UUID(0, 12))
        val Accounts = listOf(Bank, Cash, Revolut)

        val Food = category("Food", Palette.Orange, icon = null, id = 20)
        val Rent = category("Rent", Palette.Blue, icon = "house", id = 21)
        val Transport = category("Transport", Palette.Blue3, icon = "transport", id = 22)
        val Fun = category("Fun", Palette.Red3, icon = "game", id = 23)
        val Health = category("Health", Palette.Green, icon = "health", id = 24)
        val Gifts = category("Gifts", Palette.Nivy, icon = "gift", id = 25)
        val Categories = listOf(Food, Rent, Transport, Fun, Health, Gifts)

        val Holiday = tag("Holiday", id = 30)
        val Work = tag("Work", id = 31)

        /** November on Bank and Food, income and expenses, tagged Holiday. */
        val Complete
            get() = ReportFilter(
                id = UUID(0, 40),
                trnTypes = listOf(TransactionType.INCOME, TransactionType.EXPENSE),
                period = TimePeriod(month = Month.fromMonthValue(11), year = 2026),
                accounts = listOf(Bank),
                categories = listOf(Food),
                minAmount = null,
                maxAmount = null,
                includeKeywords = emptyList(),
                excludeKeywords = emptyList(),
                includedTags = listOf(Holiday.id),
                excludedTags = emptyList(),
            )

        /**
         * Oct 1 to Dec 31 on Bank and Cash, Food and Rent, income and expenses, from 50.00 to
         * 2,000.00 EUR, with "rent" and without "deposit", tagged Holiday and not tagged Work.
         */
        val Narrowed
            get() = ReportFilter(
                id = UUID(0, 42),
                trnTypes = listOf(TransactionType.INCOME, TransactionType.EXPENSE),
                period = TimePeriod(
                    fromToRange = FromToTimeRange(
                        from = Instant.parse("2026-10-01T00:00:00Z"),
                        to = Instant.parse("2026-12-31T23:59:59Z"),
                    ),
                ),
                accounts = listOf(Bank, Cash),
                categories = listOf(Food, Rent),
                minAmount = 50.0,
                maxAmount = 2_000.0,
                includeKeywords = listOf("rent"),
                excludeKeywords = listOf("deposit"),
                includedTags = listOf(Holiday.id),
                excludedTags = listOf(Work.id),
            )

        /** The narrowed filter with its amounts the wrong way round: at least 2,000.00, at most 50.00. */
        val MinimumAboveMaximum
            get() = Narrowed.copy(id = UUID(0, 43), minAmount = 2_000.0, maxAmount = 50.0)

        private fun category(name: String, color: Color, icon: String?, id: Long) =
            Category(
                id = CategoryId(UUID(0, id)),
                name = NotBlankTrimmedString.unsafe(name),
                color = ColorInt(color.toArgb()),
                icon = icon?.let(IconAsset::unsafe),
                orderNum = id.toDouble(),
            )

        private fun tag(name: String, id: Long) = Tag(
            id = TagId(UUID(0, id)),
            name = NotBlankTrimmedString.unsafe(name),
            creationTimestamp = Instant.EPOCH,
        )
    }
}
