package com.nivy.insights.scene.draw

import androidx.compose.ui.semantics.Role
import com.nivy.base.time.TimeConverter
import com.nivy.data.insights.SavedLink
import com.nivy.data.insights.SavedTurn
import com.nivy.data.model.CategoryId
import com.nivy.insights.InsightsSample
import com.nivy.insights.scene.andAsked
import com.nivy.insights.scene.replyAt
import com.nivy.navigation.FigureScreen
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.spending.Figure
import com.nivy.wallet.domain.pure.spending.FigureCategories
import com.nivy.wallet.domain.pure.spending.FigureKind
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID

/** What a panel's link opens: the transactions behind what it shows. */
class PanelLinkTest : PageTapTest() {
    private val shopping = CategoryId(UUID.fromString("00000000-0000-0000-0000-000000000003"))

    // The first answer of the sample chat, over a payload with shopping a category of the app's.
    private val chat: List<SavedTurn> = runBlocking {
        val payload = InsightsSample.Payload.run {
            copy(categories = categories.map { if (it.id == "c.3") it.copy(category = shopping) else it })
        }
        emptyList<SavedTurn>().andAsked("Where did November's money go?", replyAt("chat/1-where-it-went"), payload)
    }

    @Test
    fun `a tap on the link opens its category's expenses over its month`() {
        // given
        val opened = mutableListOf<SavedLink>()
        var role: Role? = null

        // when
        tapThrough({ role = roleOf(Link) }, tap(Link)) { DrawnPanels(listOf(chat), onOpen = { opened += it }) }

        // then
        role shouldBe Role.Button
        opened.map { it.asFigure(expenses = "Expenses", timeConverter = TwoHoursAhead) } shouldBe listOf(
            FigureScreen(
                figure = Figure(
                    kind = FigureKind.Expenses,
                    // both days whole, where the phone is
                    range = ClosedTimeRange(
                        from = Instant.parse("2026-10-31T22:00:00Z"),
                        to = Instant.parse("2026-11-30T21:59:59.999999999Z"),
                    ),
                    categories = FigureCategories.Only(shopping),
                ),
                title = "Shopping",
                period = "November",
            ),
        )
    }

    @Test
    fun `a link without a category opens those of none, and one to every category is named by the app`() {
        val none = SavedLink(title = "No category", period = "November", from = Day, to = Day)
        none.asFigure("Expenses", TwoHoursAhead).run {
            figure.categories shouldBe FigureCategories.Only(null)
            title shouldBe "No category"
        }

        val every = SavedLink(title = "", period = "Last 12 months", from = Day, to = Day, everyCategory = true)
        every.asFigure("Expenses", TwoHoursAhead).run {
            figure.categories shouldBe FigureCategories.All
            title shouldBe "Expenses"
            period shouldBe "Last 12 months"
        }
    }

    private companion object {
        const val Link = "November's shopping"

        val Day: LocalDate = LocalDate.of(2026, 11, 30)

        // A phone two hours ahead of UTC.
        val TwoHoursAhead = object : TimeConverter {
            private val offset = ZoneOffset.ofHours(2)

            override fun Instant.toLocalDateTime(): LocalDateTime = LocalDateTime.ofInstant(this, offset)

            override fun Instant.toLocalDate(): LocalDate = toLocalDateTime().toLocalDate()

            override fun Instant.toLocalTime(): LocalTime = toLocalDateTime().toLocalTime()

            override fun LocalDateTime.toUTC(): Instant = toInstant(offset)
        }
    }
}
