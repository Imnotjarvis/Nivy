package com.nivy.insights

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.IntervalType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.insights.AnswerRole
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterDataSource
import com.nivy.data.insights.OpenRouterEnd
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedAnswer
import com.nivy.data.insights.SavedItem
import com.nivy.data.insights.SavedPanel
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayloadUseCase
import com.nivy.domain.usecase.insights.InsightsPeriod
import com.nivy.insights.answer.ModelsKinds
import com.nivy.insights.answer.answerOf
import com.nivy.insights.answer.answerWith
import com.nivy.insights.answer.eur
import com.nivy.insights.answer.item
import com.nivy.insights.answer.panel
import com.nivy.insights.answer.sentence
import com.nivy.ui.testing.runComposeTest
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.shouldBe
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Before
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.Locale

class InsightsViewModelTest {
    private val time = FixedTimeProvider(InsightsSample.Now)
    private val now: Instant = InsightsSample.Now.toInstant(ZoneOffset.UTC)
    private val kept = MutableStateFlow<SavedAnswer?>(null)
    private val saved = slot<SavedAnswer>()

    private val payloadUseCase = mockk<InsightsPayloadUseCase> {
        coEvery { period(any(), any()) } returns InsightsSample.Period
        coEvery { payload(any(), any(), any(), any()) } returns InsightsSample.Payload
    }
    private val settings = mockk<InsightsSettings> {
        every { model } returns flowOf(Model)
        every { lastAnswer } returns kept
        coEvery { key() } returns Key
        coEvery { saveAnswer(capture(saved)) } just Runs
    }
    private val openRouter = mockk<OpenRouterDataSource> {
        every { ask(any(), any(), any(), any(), any()) } returns flowOf(done(Answer))
    }

    private val viewModel = viewModelWith(lentBy())

    private fun viewModelWith(lent: LentPanels) = InsightsViewModel(
        payloadUseCase = payloadUseCase,
        settings = settings,
        openRouter = openRouter,
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR },
        appPreferences = mockk<AppPreferences> { coEvery { startDayOfMonth() } returns 1 },
        timeProvider = time,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
        lent = lent,
    )

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `at first the last 12 months, by month, nothing asked`() = test {
        period shouldBe TimePeriod(lastNRange = LastNTimeRange(12, IntervalType.MONTH))
        payload shouldBe InsightsSample.Payload
        shows shouldBe InsightsShows.NothingAsked
        model shouldBe Model
        coVerify { payloadUseCase.period(from = now.minus(Duration.ofDays(365)), to = now) }
        coVerify { payloadUseCase.payload(InsightsSample.Period, InsightsGrouping.Month, 1, "EUR") }
    }

    @Test
    fun `the answer kept from before shows as the page opens`() {
        kept.value = InsightsSample.Answer
        test {
            shows shouldBe InsightsShows.Answer(InsightsSample.Answer)
        }
    }

    @Test
    fun `until the answer kept from before is read, the page doesn't say that nothing was asked`() {
        // given
        val reading = CompletableDeferred<SavedAnswer?>()
        every { settings.lastAnswer } returns flow { emit(reading.await()) }

        // then
        test { shows shouldBe InsightsShows.Opening }
        test(then = { reading.complete(null) }) { shows shouldBe InsightsShows.NothingAsked }
    }

    @Test
    fun `the answers before stay over the next question, the one kept from before first`() {
        kept.value = InsightsSample.Answer
        test(
            InsightsEvent.ChangeQuestion("Where did it go?"),
            InsightsEvent.GetInsights("Last 12 months"),
            InsightsEvent.GetInsights("Last 12 months"),
        ) {
            val first = Asked.copy(lines = listOf("Spending was highest in November, at 2,042.66\u00A0EUR", RentWas))
            before shouldBe listOf(InsightsSample.Answer, first)
            shows shouldBe InsightsShows.Answer(first.copy(question = null))
            // each question goes on its own, and the last answer alone is kept
            listOf("Where did it go?", null).forEach { question ->
                verify(exactly = 1) { openRouter.ask(Key, Model, InsightsSample.Payload.toJson(), question, any()) }
            }
            saved.captured shouldBe first.copy(question = null)
        }
    }

    @Test
    fun `an answer that never came, or broke off, gives way to the next question`() {
        kept.value = InsightsSample.Answer
        listOf(
            OpenRouterAnswer("", OpenRouterEnd.TimedOut),
            OpenRouterAnswer(answerWith().toString().dropLast(2), OpenRouterEnd.TimedOut),
        ).forEach { ended ->
            every {
                openRouter.ask(any(), any(), any(), any(), any())
            } returns flowOf(ended) andThen flowOf(done(Answer))
            test(
                InsightsEvent.ChangeQuestion("Where did it go?"),
                InsightsEvent.GetInsights("Last 12 months"),
                InsightsEvent.GetInsights("Last 12 months"),
                on = viewModelWith(lentBy()),
            ) {
                before shouldBe listOf(InsightsSample.Answer)
                (shows as InsightsShows.Answer).progress shouldBe AnswerProgress.Whole
            }
        }
    }

    @Test
    fun `after an Undo what's sent is put together again, and the answer shown stays`() {
        kept.value = InsightsSample.Answer
        val undone = InsightsSample.Payload.copy(currency = "USD")
        test(
            // when
            then = {
                coEvery { payloadUseCase.payload(any(), any(), any(), any()) } returns undone
                viewModel.readAgain()
            },
        ) {
            // then
            payload shouldBe undone
            shows shouldBe InsightsShows.Answer(InsightsSample.Answer)
        }
    }

    @Test
    fun `the question is kept to 500 characters`() = test(InsightsEvent.ChangeQuestion("a".repeat(600))) {
        question shouldBe "a".repeat(500)
    }

    @Test
    fun `get insights sends the payload and the question, then shows the answer the phone wrote and keeps it`() =
        test(
            InsightsEvent.ChangeQuestion("  Where did it go?  "),
            InsightsEvent.GetInsights(periodWords = "Last 12 months"),
        ) {
            verify { openRouter.ask(Key, Model, InsightsSample.Payload.toJson(), "Where did it go?", ModelsKinds) }
            val answer = Asked.copy(lines = listOf("Spending was highest in November, at 2,042.66\u00A0EUR", RentWas))
            shows shouldBe InsightsShows.Answer(answer, AnswerProgress.Whole)
            saved.captured shouldBe answer
            // and the box is empty for the next question
            question shouldBe ""
        }

    @Test
    fun `while the app hides amounts the same is sent, and the answer is kept with its amounts`() {
        AmountPrivacy.hidden = true
        try {
            test(InsightsEvent.ChangeQuestion("Where did it go?"), InsightsEvent.GetInsights("Last 12 months")) {
                verify { openRouter.ask(Key, Model, InsightsSample.Payload.toJson(), "Where did it go?", ModelsKinds) }
            }
        } finally {
            AmountPrivacy.hidden = false
        }
        saved.captured.lines shouldBe listOf("Spending was highest in November, at 2,042.66\u00A0EUR", RentWas)
    }

    @Test
    fun `until something of the answer comes, the page waits, the question sent in its bubble and out of its box`() {
        still()
        test(
            InsightsEvent.ChangeQuestion("Where did it go?"),
            InsightsEvent.GetInsights("Last 12 months"),
            InsightsEvent.GetInsights("Last 12 months"),
        ) {
            shows shouldBe InsightsShows.Answer(Asked, AnswerProgress.Waiting)
            question shouldBe ""
            // and asks only once
            verify(exactly = 1) { openRouter.ask(any(), any(), any(), any(), any()) }
        }
    }

    @Test
    fun `the answer shows as it's written, nothing else is asked meanwhile, and nothing is kept yet`() {
        still(answerWith().toString().dropLast(2))
        test(
            InsightsEvent.ChangeQuestion("Where did it go?"),
            InsightsEvent.GetInsights("Last 12 months"),
            InsightsEvent.GetInsights("Last 12 months"),
        ) {
            shows shouldBe InsightsShows.Answer(Asked.copy(lines = listOf(RentWas)), AnswerProgress.Writing)
            verify(exactly = 1) { openRouter.ask(any(), any(), any(), any(), any()) }
        }
        coVerify(exactly = 0) { settings.saveAnswer(any()) }
    }

    @Test
    fun `an answer that breaks off shows what came of it, isn't kept, and leaves its question in the box`() {
        val partway = answerWith().toString().dropLast(2)
        listOf(
            OpenRouterAnswer(partway, OpenRouterEnd.TimedOut),
            // The model ran out of room.
            OpenRouterAnswer(partway, OpenRouterEnd.Done),
        ).forEach { ended ->
            answers(OpenRouterAnswer(partway, ended = null), ended)
            test(InsightsEvent.ChangeQuestion("Where did it go?"), InsightsEvent.GetInsights("Last 12 months")) {
                shows shouldBe InsightsShows.Answer(Asked.copy(lines = listOf(RentWas)), AnswerProgress.Stopped)
                question shouldBe "Where did it go?"
            }
        }
        coVerify(exactly = 0) { settings.saveAnswer(any()) }
    }

    @Test
    fun `a question typed while another waits for its answer stays, though that one gets none`() {
        // given
        val failed = CompletableDeferred<OpenRouterAnswer>()
        every { openRouter.ask(any(), any(), any(), any(), any()) } returns flow { emit(failed.await()) }

        // then
        test(
            InsightsEvent.ChangeQuestion("Where did it go?"),
            InsightsEvent.GetInsights("Last 12 months"),
            InsightsEvent.ChangeQuestion("And in November?"),
            then = { failed.complete(OpenRouterAnswer("", OpenRouterEnd.Unreachable)) },
        ) {
            shows shouldBe InsightsShows.Failed(InsightsFailure.Unreachable)
            question shouldBe "And in November?"
        }
    }

    @Test
    fun `no split or progress is offered without a split, and no budgets without a budget`() {
        coEvery { payloadUseCase.payload(any(), any(), any(), any()) } returns
            InsightsSample.Payload.copy(split = null, budgets = null)
        test(InsightsEvent.GetInsights("Last 12 months")) {
            verify {
                openRouter.ask(
                    Key,
                    Model,
                    any(),
                    null,
                    ModelsKinds - PanelKind.Split - PanelKind.Progress - PanelKind.Budgets - PanelKind.BudgetTrack,
                )
            }
        }
    }

    @Test
    fun `an answer with panels keeps them, with the currency every amount is in`() {
        answers(done(answerWith(RentRows)))
        test(InsightsEvent.GetInsights("Last 12 months")) {
            val answer = (shows as InsightsShows.Answer).answer
            answer.lines shouldBe listOf(RentWas)
            answer.panels shouldBe listOf(Rent)
            answer.currency shouldBe "EUR"
            saved.captured shouldBe answer
        }
    }

    @Test
    fun `panels without a sentence that passes are no answer, and nothing is kept`() {
        mapOf(
            // A rent the payload doesn't hold, then no sentence at all
            listOf(sentence("Rent was {rent.avg}", AnswerRole.Answer)) to InsightsFailure.NothingPassed,
            emptyList<JsonObject>() to InsightsFailure.Unreadable,
        ).forEach { (sentences, failure) ->
            answers(done(answerOf(sentences, listOf(RentRows))))
            test(InsightsEvent.ChangeQuestion("Where did it go?"), InsightsEvent.GetInsights("Last 12 months")) {
                shows shouldBe InsightsShows.Failed(failure)
                question shouldBe "Where did it go?"
            }
        }
        coVerify(exactly = 0) { settings.saveAnswer(any()) }
    }

    @Test
    fun `the screens' panels are worked out for the payload's days gone by, its months and its currency`() {
        // given: December to its end, with months from the 25th, in francs; then a month still to come
        val december = InsightsSample.Payload.copy(
            period = InsightsPeriod(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)),
            monthStartDay = 25,
            currency = "CHF",
        )
        val january = december.copy(period = InsightsPeriod(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31)))

        // then: never past today, Dec 17
        mapOf(
            december to LocalDate.of(2026, 12, 1)..LocalDate.of(2026, 12, 17),
            january to LocalDate.of(2026, 12, 17)..LocalDate.of(2026, 12, 17),
        ).forEach { (payload, days) ->
            val screen = FakeScreenPanels(PanelKind.Line)
            coEvery { payloadUseCase.payload(any(), any(), any(), any()) } returns payload
            test(InsightsEvent.GetInsights("December"), on = viewModelWith(lentBy(screen))) {
                screen.asked shouldBe listOf(PanelsAsked(days, startDayOfMonth = 25, currency = "CHF"))
            }
        }
    }

    @Test
    fun `the kinds the screens have ready are offered after the model's, and none of what they show is sent`() {
        // given
        val offered = slot<Set<PanelKind>>()
        every { openRouter.ask(any(), any(), any(), any(), capture(offered)) } returns flowOf(done(Answer))
        val screens = lentBy(FakeScreenPanels(PanelKind.Pace), FakeScreenPanels(PanelKind.Line, PanelKind.Calendar))

        // then
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(screens)) {
            offered.captured.toList() shouldBe
                ModelsKinds.toList() + listOf(PanelKind.Line, PanelKind.Calendar, PanelKind.Pace)
            verify { openRouter.ask(Key, Model, InsightsSample.Payload.toJson(), null, any()) }
        }
    }

    @Test
    fun `the page waits while the screens work theirs out, and only then asks`() {
        val worked = CompletableDeferred<Unit>()
        val screen = FakeScreenPanels(PanelKind.Line, working = { worked.await() })
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(lentBy(screen))) {
            shows shouldBe InsightsShows.Answer(Asked.copy(question = null), AnswerProgress.Waiting)
            verify(exactly = 0) { openRouter.ask(any(), any(), any(), any(), any()) }
        }
    }

    @Test
    fun `a panel a screen lends is kept with what it shows`() {
        // given
        val screen = FakeScreenPanels(PanelKind.Pace) { _, input -> "Spending in ${input.month}" }
        answers(done(answerWith(panel("pace", title = "Pace", month = "2026-11"))))

        // then
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(lentBy(screen))) {
            val answer = (shows as InsightsShows.Answer).answer
            answer.panels shouldBe listOf(lent("pace", "Spending in 2026-11").copy(month = "2026-11"))
            saved.captured shouldBe answer
        }
    }

    @Test
    fun `a panel a screen lends is kept once, but one for each of two months`() {
        // given
        val screen = FakeScreenPanels(PanelKind.MonthBalance, PanelKind.Line) { kind, input ->
            "${kind.key} ${input.month ?: "now"}"
        }
        val written = answerWith(
            panel("monthBalance", month = "2026-10"),
            panel("line"),
            RentRows,
            panel("monthBalance", month = "2026-11"),
            panel("line"),
            panel("monthBalance", month = "2026-10"),
            RentRows,
        )
        answers(done(written))

        // then: and the model's own panels are its to repeat
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(lentBy(screen))) {
            (shows as InsightsShows.Answer).answer.panels shouldBe listOf(
                lent("monthBalance", "monthBalance 2026-10").copy(month = "2026-10"),
                lent("line", "line now"),
                Rent,
                lent("monthBalance", "monthBalance 2026-11").copy(month = "2026-11"),
                Rent,
            )
        }
    }

    @Test
    fun `a panel a screen lends that comes to nothing is dropped`() {
        // given: a screen with something to show in November alone
        val screen = FakeScreenPanels(PanelKind.DailyBars) { _, input ->
            "Spending each day".takeIf { input.month == YearMonth.of(2026, 11) }
        }
        answers(done(answerWith(panel("dailyBars", month = "2026-10"), panel("dailyBars", month = "2026-11"))))

        // then
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(lentBy(screen))) {
            (shows as InsightsShows.Answer).answer.panels shouldBe
                listOf(lent("dailyBars", "Spending each day").copy(month = "2026-11"))
        }
    }

    @Test
    fun `without a question an overview is asked for`() = test(InsightsEvent.GetInsights("Last 12 months")) {
        verify { openRouter.ask(Key, Model, any(), null, any()) }
        (shows as InsightsShows.Answer).answer.question shouldBe null
    }

    @Test
    fun `each way asking fails has its own words on the page, the question back in its box, and nothing kept`() {
        mapOf(
            OpenRouterEnd.Unreachable to InsightsFailure.Unreachable,
            OpenRouterEnd.TimedOut to InsightsFailure.TimedOut,
            OpenRouterEnd.KeyRefused to InsightsFailure.KeyRefused,
            OpenRouterEnd.OutOfCredit to InsightsFailure.OutOfCredit,
            OpenRouterEnd.TooManyRequests to InsightsFailure.TooManyRequests,
            OpenRouterEnd.Failed to InsightsFailure.Failed,
            OpenRouterEnd.Done to InsightsFailure.Unreadable,
        ).forEach { (ended, failure) ->
            answers(OpenRouterAnswer("", ended))
            test(InsightsEvent.ChangeQuestion("Where did it go?"), InsightsEvent.GetInsights("Last 12 months")) {
                shows shouldBe InsightsShows.Failed(failure)
                question shouldBe "Where did it go?"
            }
        }
        coVerify(exactly = 0) { settings.saveAnswer(any()) }
    }

    @Test
    fun `try again asks the same question once more`() {
        every { openRouter.ask(any(), any(), any(), any(), any()) } returns
            flowOf(OpenRouterAnswer("", OpenRouterEnd.TimedOut)) andThen flowOf(done(Answer))
        test(
            InsightsEvent.ChangeQuestion("Where did it go?"),
            InsightsEvent.GetInsights("Last 12 months"),
            InsightsEvent.GetInsights("Last 12 months"),
        ) {
            verify(exactly = 2) { openRouter.ask(any(), any(), any(), "Where did it go?", any()) }
            (shows as InsightsShows.Answer).progress shouldBe AnswerProgress.Whole
            question shouldBe ""
        }
    }

    @Test
    fun `without a key that opens nothing is sent, nor worked out by the screens`() {
        coEvery { settings.key() } returns null
        val screen = FakeScreenPanels(PanelKind.Line)
        test(InsightsEvent.GetInsights("Last 12 months"), on = viewModelWith(lentBy(screen))) {
            shows shouldBe InsightsShows.Failed(InsightsFailure.NoKey)
        }
        screen.asked shouldBe emptyList()
        verify(exactly = 0) { openRouter.ask(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a month chosen is sent by its first day and its last`() = test(
        InsightsEvent.SetPeriod(TimePeriod(month = Month.fromMonthValue(10), year = 2026)),
    ) {
        period shouldBe TimePeriod(month = Month.fromMonthValue(10), year = 2026)
        coVerify {
            payloadUseCase.period(
                from = LocalDate.of(2026, 10, 1).atStartOfDay().toInstant(ZoneOffset.UTC),
                to = LocalDate.of(2026, 10, 31).atTime(23, 59, 59, 999_999_999).toInstant(ZoneOffset.UTC),
            )
        }
    }

    @Test
    fun `all time is sent from where tracking starts to now`() {
        val allTime = TimePeriod(fromToRange = FromToTimeRange(from = null, to = now.plus(Duration.ofDays(1))))
        test(InsightsEvent.SetPeriod(allTime)) {
            period shouldBe allTime
            coVerify { payloadUseCase.period(from = null, to = now) }
        }
    }

    @Test
    fun `a range with only a last day, one still to come too, is sent up to it`() {
        val lastDay = LocalDate.of(2026, 12, 31).atTime(LocalTime.MAX).toInstant(ZoneOffset.UTC)
        test(InsightsEvent.SetPeriod(TimePeriod(fromToRange = FromToTimeRange(from = null, to = lastDay)))) {
            coVerify { payloadUseCase.period(from = null, to = lastDay) }
        }
    }

    @Test
    fun `a range of days is grouped by its length`() {
        coEvery { payloadUseCase.period(any(), any()) } returns
            InsightsPeriod(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 17))
        test {
            coVerify { payloadUseCase.payload(any(), InsightsGrouping.Day, 1, "EUR") }
        }
    }

    @Test
    fun `the period's sheet opens on the period shown, and closes`() {
        test(InsightsEvent.ChoosePeriod) { choosePeriod?.period shouldBe period }
        test(InsightsEvent.ChoosePeriod, InsightsEvent.Dismiss) { choosePeriod shouldBe null }
    }

    @Test
    fun `what's sent opens, and closes`() {
        test(InsightsEvent.ShowSent) { showingSent shouldBe true }
        test(InsightsEvent.ShowSent, InsightsEvent.Dismiss) { showingSent shouldBe false }
    }

    // The state once the page has started, the [events] have come and [then] has run.
    private fun test(
        vararg events: InsightsEvent,
        on: InsightsViewModel = viewModel,
        then: () -> Unit = {},
        verify: InsightsState.() -> Unit,
    ) = runComposeTest(
        present = { on.uiState() },
        actions = {
            on.start()
            events.forEach(on::onEvent)
            then()
        },
        verify = verify,
    )

    // OpenRouter answers with each of [soFar] in turn, whatever it's asked.
    private fun answers(vararg soFar: OpenRouterAnswer) {
        every { openRouter.ask(any(), any(), any(), any(), any()) } returns flowOf(*soFar)
    }

    // OpenRouter is still at its answer, [written] so far.
    private fun still(written: String = "") {
        every { openRouter.ask(any(), any(), any(), any(), any()) } returns flow {
            emit(OpenRouterAnswer(written, ended = null))
            awaitCancellation()
        }
    }

    // A panel a screen lends, as an answer keeps it: none of the model's words, and what it [shows].
    private fun lent(kind: String, shows: String) = SavedPanel(
        kind = kind,
        title = "",
        finding = "",
        notes = emptyList(),
        data = JsonPrimitive(shows),
    )

    private companion object {
        const val Key = "sk-or-test"
        const val Model = "acme/fast-model"

        // Rows of November's rent, as a model writes them and as they're kept.
        val RentRows = panel(
            "rows",
            title = "Rent",
            finding = "Rent was {c.1.2026-11} in {2026-11}",
            items = listOf(item("November", "{c.1.2026-11}", "As in {2026-10}")),
        )
        val Rent = SavedPanel(
            kind = "rows",
            title = "Rent",
            finding = "Rent was 750.00\u00A0EUR in November",
            notes = emptyList(),
            items = listOf(SavedItem("November", eur(750.0, "750.00"), "As in October")),
        )

        // An answer as a model writes it.
        val Answer = answerOf(
            listOf(
                sentence("Spending was highest in {2026-11}, at {spending.2026-11}", AnswerRole.Answer),
                sentence("Rent was {c.1.avg} a month"),
            ),
        )
        const val RentWas = "Rent was 750.00\u00A0EUR a month"

        // All of an [answer], as it ends.
        fun done(answer: JsonObject) = OpenRouterAnswer(answer.toString(), OpenRouterEnd.Done)

        // What was asked, with nothing answered yet.
        val Asked = SavedAnswer(
            lines = emptyList(),
            question = "Where did it go?",
            period = "Last 12 months",
            grouping = "month",
            askedAt = InsightsSample.Now.toInstant(ZoneOffset.UTC).toEpochMilli(),
            model = Model,
            currency = "EUR",
        )
    }
}
