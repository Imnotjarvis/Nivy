package com.nivy.insights

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedMeasure
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedValue
import com.nivy.ui.testing.runComposeTest
import com.nivy.wallet.ui.insights.PanelInput
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.insights.ReadyPanel
import com.nivy.wallet.ui.insights.ScreenPanel
import com.nivy.wallet.ui.insights.ScreenPanels
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import kotlin.coroutines.CoroutineContext

/**
 * The panels two screens lend Insights, one of the balance and one of trends: which are ready, what an
 * answer keeps of each, and which of those kept are drawn.
 */
class LentPanelsTest {
    private val balance = FakeScreenPanels(PanelKind.Pace, PanelKind.MonthBalance)
    private val trends = FakeScreenPanels(PanelKind.Calendar, PanelKind.Line)

    @Test
    fun `the screens' panels are ready in the catalog's order, whichever screen lends them`() = runTest {
        lentBy(balance, trends).ready(Asked).keys.toList() shouldBe listOf(
            PanelKind.Line,
            PanelKind.Calendar,
            PanelKind.MonthBalance,
            PanelKind.Pace,
        )
    }

    @Test
    fun `each screen is asked once, for the same days, months and currency`() = runTest {
        // when
        lentBy(balance, trends).ready(Asked)

        // then
        balance.asked shouldContainExactly listOf(Asked)
        trends.asked shouldContainExactly listOf(Asked)
    }

    @Test
    fun `the screens work theirs out all at once`() = runTest {
        // given: two screens that each wait for the other to have started
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        val pace = FakeScreenPanels(PanelKind.Pace, working = { first.complete(Unit).also { second.await() } })
        val line = FakeScreenPanels(PanelKind.Line, working = { second.complete(Unit).also { first.await() } })

        // then: neither waits for ever
        lentBy(pace, line).ready(Asked).keys shouldBe setOf(PanelKind.Line, PanelKind.Pace)
    }

    @Test
    fun `what a screen works out, it works out off the main thread`() = runTest {
        // given
        val on = mutableListOf<String?>()
        val screen = object : ScreenPanels {
            override val panels = emptyList<ScreenPanel<*>>()

            override suspend fun ready(asked: PanelsAsked): List<ReadyPanel> {
                on += name()
                return listOf(ReadyPanel(PanelKind.Line) { JsonPrimitive("Net worth").also { on += name() } })
            }
        }
        val lent = LentPanels(setOf(screen), NamedDispatchers)

        // when
        lent.filled(kept("line"), lent.ready(Asked))

        // then: both which panels it has ready, and what one shows
        on shouldBe listOf("default", "default")
    }

    @Test
    fun `a panel is kept with what it shows for the month the answer gives`() = runTest {
        // given
        val screen = FakeScreenPanels(PanelKind.Pace) { _, input -> "Spending in ${input.month}" }
        val lent = lentBy(screen)
        val ready = lent.ready(Asked)

        // then
        lent.filled(kept("pace").copy(month = "2026-11"), ready) shouldBe
            kept("pace", JsonPrimitive("Spending in 2026-11")).copy(month = "2026-11")
    }

    @Test
    fun `a panel is kept with what it shows for the amounts the answer gives`() = runTest {
        // given
        val inputs = mutableListOf<PanelInput>()
        val lent = lentBy(FakeScreenPanels(PanelKind.Room) { _, input -> "Room".also { inputs += input } })
        val ready = lent.ready(Asked)
        val price = SavedValue(3_000.0, SavedMeasure.Amount, "3,000.00\u00A0EUR")
        val floor = SavedValue(1_000.0, SavedMeasure.Amount, "1,000.00\u00A0EUR")
        val room = kept("room").copy(change = price, against = floor)

        // when
        val filled = lent.filled(room, ready)

        // then
        filled shouldBe room.copy(data = JsonPrimitive("Room"))
        lent.filled(kept("room"), ready)
        inputs shouldBe listOf(PanelInput(change = 3_000.0, against = 1_000.0), PanelInput())
    }

    @Test
    fun `a panel that comes to nothing is dropped, and so is one that isn't ready`() = runTest {
        // given: a month that only November has something in
        val screen = FakeScreenPanels(PanelKind.Pace, PanelKind.DailyBars) { _, input ->
            "Spending".takeIf { input.month == YearMonth.of(2026, 11) }
        }
        val lent = lentBy(screen)
        val ready = lent.ready(Asked)

        // then
        lent.filled(kept("pace").copy(month = "2026-10"), ready).shouldBeNull()
        lent.filled(kept("pace"), ready).shouldBeNull()
        lent.filled(kept("pace").copy(month = "2026-11"), ready - PanelKind.Pace).shouldBeNull()
        lent.filled(kept("pace").copy(month = "2026-11"), ready).shouldNotBeNull()
    }

    @Test
    fun `a screen that fails lends nothing, and the others' panels are still ready`() = runTest {
        // given
        val failing = FakeScreenPanels(PanelKind.Calendar, PanelKind.Line, working = { error("No rows") })

        // then
        lentBy(failing, balance).ready(Asked).keys shouldBe setOf(PanelKind.MonthBalance, PanelKind.Pace)
    }

    @Test
    fun `a panel that fails to be worked out is dropped, and the same screen's others are kept`() = runTest {
        // given
        val screen = FakeScreenPanels(PanelKind.Pace, PanelKind.DailyBars) { kind, _ ->
            if (kind == PanelKind.Pace) error("No rows") else "Spending"
        }
        val lent = lentBy(screen)
        val ready = lent.ready(Asked)

        // then
        lent.filled(kept("pace"), ready).shouldBeNull()
        lent.filled(kept("dailyBars"), ready) shouldBe kept("dailyBars", JsonPrimitive("Spending"))
    }

    @Test
    fun `a question that's cancelled isn't taken for a screen that failed`() = runTest {
        // given
        val screen = FakeScreenPanels(PanelKind.Pace) { _, _ -> throw CancellationException("Left the page") }
        val stopped = FakeScreenPanels(PanelKind.Line, working = { throw CancellationException("Left the page") })
        val lent = lentBy(screen)
        val ready = lent.ready(Asked)

        // then
        shouldThrow<CancellationException> { lent.filled(kept("pace"), ready) }
        shouldThrow<CancellationException> { lentBy(stopped, balance).ready(Asked) }
    }

    @Test
    fun `a panel of a kind the model fills is kept as it is`() = runTest {
        val finding = SavedPanel("finding", "", "Rent was the same each month", emptyList())
        lentBy(balance).filled(finding, emptyMap()) shouldBe finding
    }

    @Test
    fun `a kept panel is drawn by the screen that lends it, from what the answer kept`() {
        // given
        val lent = lentBy(balance, trends)
        val line = lent.drawing(kept("line", JsonPrimitive("Net worth in December"))).shouldNotBeNull()

        // then
        runComposeTest(present = { line() }) {
            trends.drawn shouldBe listOf("Net worth in December")
            balance.drawn shouldBe emptyList()
        }
    }

    @Test
    fun `a kept panel isn't drawn without what it shows, where that doesn't read, or where no screen lends it`() {
        // given
        val lent = lentBy(balance, trends)
        val words = JsonPrimitive("Net worth in December")

        // then
        lent.drawing(kept("line")).shouldBeNull()
        lent.drawing(kept("line", JsonNull)).shouldBeNull()
        lent.drawing(kept("outlook", words)).shouldBeNull()
        lent.drawing(kept("pie", words)).shouldBeNull()
        lentBy().drawing(kept("line", words)).shouldBeNull()
    }

    // A panel of a kind Nivy fills, as an answer keeps it, with what it shows, its [data].
    private fun kept(kind: String, data: JsonElement? = null) =
        SavedPanel(kind = kind, title = "", finding = "", notes = emptyList(), data = data)

    private companion object {
        val Asked = PanelsAsked(
            days = LocalDate.of(2025, 12, 17)..LocalDate.of(2026, 12, 17),
            startDayOfMonth = 25,
            currency = "EUR",
        )

        // The test's dispatchers, the default one by its name.
        object NamedDispatchers : DispatchersProvider by TestDispatchersProvider {
            override val default: CoroutineContext = TestDispatchersProvider.default + CoroutineName("default")
        }

        suspend fun name(): String? = currentCoroutineContext()[CoroutineName]?.name
    }
}
