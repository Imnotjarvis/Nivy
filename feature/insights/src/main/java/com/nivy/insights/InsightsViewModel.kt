package com.nivy.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.base.model.IntervalType
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterDataSource
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedAnswer
import com.nivy.data.insights.SavedPanel
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.InsightsPayloadUseCase
import com.nivy.insights.answer.offeredKinds
import com.nivy.insights.answer.readAnswer
import com.nivy.insights.answer.readPanels
import com.nivy.ui.ComposeViewModel
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.insights.ReadyPanel
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import java.time.Instant
import javax.inject.Inject

/**
 * Insights' page. Its period is its own, the last 12 months at first, and the app's shared one
 * never changes with it. The payload of the period is put together as the period changes, and
 * What's sent lists that same object, which Get insights sends, offering the panel kinds it has the
 * data for ([offeredKinds]) and those the screens have something to show in ([lent]). The answer's
 * facts and panels are written by the phone ([readAnswer], [readPanels]), each panel a screen lends
 * with what it shows as of now, and kept, with the payload's currency, to show the next time the
 * page opens; an answer with neither can't be read.
 *
 * @property lent the panels the screens lend, which the page draws those of a kept answer with.
 */
@Stable
@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val payloadUseCase: InsightsPayloadUseCase,
    private val settings: InsightsSettings,
    private val openRouter: OpenRouterDataSource,
    private val currencyRepository: CurrencyRepository,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    val lent: LentPanels,
) : ComposeViewModel<InsightsState, InsightsEvent>() {
    private var period by mutableStateOf(DefaultPeriod)
    private var payload by mutableStateOf<InsightsPayload?>(null)
    private var question by mutableStateOf("")
    private var shows by mutableStateOf<InsightsShows>(InsightsShows.NothingAsked)
    private var model by mutableStateOf(InsightsSettings.DefaultModel)
    private var choosePeriod by mutableStateOf<ChoosePeriodModalData?>(null)
    private var showingSent by mutableStateOf(false)

    // The base currency and the day months start on, read once the page starts.
    private val setup = CompletableDeferred<Setup>()

    // The payload of the period shown, on its way or put together.
    private var building: Deferred<InsightsPayload>? = null
    private var started = false

    @Composable
    override fun uiState(): InsightsState = InsightsState(
        period = period,
        payload = payload,
        question = question,
        shows = shows,
        model = model,
        choosePeriod = choosePeriod,
        showingSent = showingSent,
    )

    /** Reads what the page needs, the answer kept from before, and the payload of the period. */
    fun start() {
        if (started) return
        started = true
        build()
        viewModelScope.launch {
            setup.complete(Setup(currencyRepository.getBaseCurrency().code, appPreferences.startDayOfMonth()))
            // The answer kept from before, unless a question was asked since the page opened.
            val kept = settings.lastAnswer.first()
            if (kept != null && shows == InsightsShows.NothingAsked) shows = InsightsShows.Answer(kept)
        }
        viewModelScope.launch { settings.model.collect { model = it } }
    }

    override fun onEvent(event: InsightsEvent) {
        when (event) {
            InsightsEvent.ChoosePeriod -> choosePeriod = ChoosePeriodModalData(period = period)
            is InsightsEvent.SetPeriod -> showPeriod(event.period)
            InsightsEvent.PreviousMonth -> stepMonth(-1)
            InsightsEvent.NextMonth -> stepMonth(1)
            InsightsEvent.ShowSent -> showingSent = true
            is InsightsEvent.ChangeQuestion -> question = event.question.take(MaxQuestion)
            is InsightsEvent.GetInsights -> ask(event.periodWords)
            InsightsEvent.Dismiss -> {
                choosePeriod = null
                showingSent = false
            }
        }
    }

    private fun showPeriod(chosen: TimePeriod) {
        if (chosen == period) return
        period = chosen
        build()
    }

    private fun stepMonth(by: Long) {
        val month = period.month ?: return
        showPeriod(month.incrementMonthPeriod(by, period.year ?: timeProvider.localDateNow().year))
    }

    // Puts the payload of the period shown together. One on its way for a period left keeps going,
    // as a question may be waiting for it, but the page shows only the period's own.
    private fun build(): Deferred<InsightsPayload> {
        val chosen = period
        return viewModelScope.async {
            payloadOf(chosen, setup.await()).also { if (period == chosen) payload = it }
        }.also { building = it }
    }

    private suspend fun payloadOf(chosen: TimePeriod, setup: Setup): InsightsPayload {
        val range = chosen.toRange(setup.startDayOfMonth, timeConverter, timeProvider)
        val now = timeProvider.utcNow()
        // All time runs to a day ahead, to take in what's dated later today: its totals end now.
        val to = if (range.from == null && range.to?.isAfter(now) == true) now else range.to
        val days = payloadUseCase.period(from = range.from, to = to)
        return payloadUseCase.payload(days, InsightsGrouping.of(days.days), setup.startDayOfMonth, setup.currency)
    }

    // Sends the payload What's sent lists, and the question, and shows what comes back.
    private fun ask(periodWords: String) {
        if (shows is InsightsShows.Waiting) return
        val asked = model
        val askedAt = timeProvider.utcNow()
        val typed = question.trim().takeIf { it.isNotEmpty() }
        shows = InsightsShows.Waiting(InsightsSettings.shortName(asked))
        val payload = building ?: build()
        viewModelScope.launch {
            val sent = payload.await()
            shows = answer(sent, Asked(asked, typed, periodWords, askedAt))
        }
    }

    private suspend fun answer(sent: InsightsPayload, asked: Asked): InsightsShows {
        val key = settings.key() ?: return InsightsShows.Failed(InsightsFailure.NoKey)
        val ready = lent.ready(sent.panelsAsked())
        val models = offeredKinds(sent)
        val offered = PanelKind.entries.filterTo(LinkedHashSet()) { it in models || it in ready }
        return when (val answer = openRouter.ask(key, asked.model, sent.toJson(), asked.question, offered)) {
            is OpenRouterAnswer.Answered -> read(answer.content, sent, asked, offered, ready)
            OpenRouterAnswer.Unreachable -> InsightsShows.Failed(InsightsFailure.Unreachable)
            OpenRouterAnswer.TimedOut -> InsightsShows.Failed(InsightsFailure.TimedOut)
            OpenRouterAnswer.KeyRefused -> InsightsShows.Failed(InsightsFailure.KeyRefused)
            OpenRouterAnswer.OutOfCredit -> InsightsShows.Failed(InsightsFailure.OutOfCredit)
            OpenRouterAnswer.TooManyRequests -> InsightsShows.Failed(InsightsFailure.TooManyRequests)
            OpenRouterAnswer.Failed -> InsightsShows.Failed(InsightsFailure.Failed)
            OpenRouterAnswer.Unreadable -> InsightsShows.Failed(InsightsFailure.Unreadable)
        }
    }

    // The answer's facts and panels, kept to show again; unreadable with neither. A panel a screen
    // lends is kept with what it shows, by those [ready] when it was asked for, and dropped where that
    // comes to nothing.
    private suspend fun read(
        content: String,
        sent: InsightsPayload,
        asked: Asked,
        offered: Set<PanelKind>,
        ready: Map<PanelKind, ReadyPanel>,
    ): InsightsShows {
        val facts = readAnswer(content, sent, asked.question).orEmpty()
        val panels = readPanels(content, sent, asked.question, offered)
            .mapNotNull { lent.filled(it, ready) }
            .withoutRepeats()
        if (facts.isEmpty() && panels.isEmpty()) return InsightsShows.Failed(InsightsFailure.Unreadable)
        val saved = SavedAnswer(
            facts = facts,
            question = asked.question,
            period = asked.periodWords,
            grouping = sent.grouping.key,
            askedAt = asked.at.toEpochMilli(),
            model = asked.model,
            panels = panels,
            currency = sent.currency,
        )
        settings.saveAnswer(saved)
        return InsightsShows.Answer(saved)
    }

    private data class Setup(val currency: String, val startDayOfMonth: Int)

    // What was asked: of which [model], the [question] if there was one, of what period, and when.
    private data class Asked(val model: String, val question: String?, val periodWords: String, val at: Instant)

    companion object {
        /** The period the page starts on. */
        val DefaultPeriod = TimePeriod(lastNRange = LastNTimeRange(periodN = 12, periodType = IntervalType.MONTH))

        /** The longest question. */
        const val MaxQuestion = 500
    }
}

// What the screens' panels are worked out for: the days the payload's totals are of, none after
// today, with its months and in its currency.
private fun InsightsPayload.panelsAsked(): PanelsAsked {
    val last = minOf(period.last, today)
    return PanelsAsked(days = minOf(period.first, last)..last, startDayOfMonth = monthStartDay, currency = currency)
}

// Of the panels Nivy fills, one that shows the same as one of its kind before it is dropped: asking
// for the same twice adds nothing.
private fun List<SavedPanel>.withoutRepeats(): List<SavedPanel> {
    val shown = mutableSetOf<Pair<String, JsonElement>>()
    return filter { panel -> panel.data?.let { shown.add(panel.kind to it) } ?: true }
}
