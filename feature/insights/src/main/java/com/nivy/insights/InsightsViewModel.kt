package com.nivy.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.base.model.IntervalType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.OpenRouterDataSource
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedAnswer
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.InsightsPayloadUseCase
import com.nivy.insights.answer.offeredKinds
import com.nivy.ui.ComposeViewModel
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Insights' page. Its period is its own, the last 12 months at first, and the app's shared one
 * never changes with it. The payload of the period is put together as the period changes, and
 * What's sent lists that same object, which Get insights sends, offering the panel kinds it has the
 * data for ([offeredKinds]) and those the screens have something to show in ([lent]). The question
 * leaves its box as it's sent, and is back in it when there's no answer, or only part of one. The
 * answer shows as the model writes it ([AnswerReading]), and is kept once it's whole, to show the next
 * time the page opens; while the page is open the whole ones before it stay over it, though each
 * question goes on its own, without them.
 *
 * @property lent the panels the screens lend, which the page draws those of an answer with.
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
    private val dispatchers: DispatchersProvider,
    val lent: LentPanels,
) : ComposeViewModel<InsightsState, InsightsEvent>() {
    private var period by mutableStateOf(DefaultPeriod)
    private var payload by mutableStateOf<InsightsPayload?>(null)
    private var question by mutableStateOf("")
    private var before by mutableStateOf<List<SavedAnswer>>(emptyList())
    private var shows by mutableStateOf<InsightsShows>(InsightsShows.Opening)
    private var model by mutableStateOf(InsightsSettings.DefaultModel)
    private var choosePeriod by mutableStateOf<ChoosePeriodModalData?>(null)
    private var showingSent by mutableStateOf(false)

    // The base currency and the day months start on, read once the page starts.
    private val setup = CompletableDeferred<Setup>()

    // The payload of the period shown, on its way or put together.
    private var building: Deferred<InsightsPayload>? = null
    private var builds = 0
    private var started = false

    @Composable
    override fun uiState(): InsightsState = InsightsState(
        period = period,
        payload = payload,
        question = question,
        before = before,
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
            if (shows == InsightsShows.Opening) {
                shows = if (kept != null) InsightsShows.Answer(kept) else InsightsShows.NothingAsked
            }
        }
        viewModelScope.launch { settings.model.collect { model = it } }
    }

    /** Puts what's sent together again, as what it's of has changed: an answer shown stays. */
    fun readAgain() {
        build()
    }

    override fun onEvent(event: InsightsEvent) {
        when (event) {
            InsightsEvent.ChoosePeriod -> choosePeriod = ChoosePeriodModalData(period = period)
            is InsightsEvent.SetPeriod -> showPeriod(event.period)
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

    // Puts the payload of the period shown together. One on its way for a period left keeps going,
    // as a question may be waiting for it, but the page shows only the last one asked for.
    private fun build(): Deferred<InsightsPayload> {
        val chosen = period
        val build = ++builds
        return viewModelScope.async {
            payloadOf(chosen, setup.await()).also { if (build == builds) payload = it }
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

    // Sends the payload What's sent lists, and the question, and shows what comes back as it comes.
    private fun ask(periodWords: String) {
        if (shows.underway) return
        val asked = SavedAnswer(
            lines = emptyList(),
            question = question.trim().takeIf { it.isNotEmpty() },
            period = periodWords,
            // Known once the payload is.
            grouping = "",
            askedAt = timeProvider.utcNow().toEpochMilli(),
            model = model,
        )
        question = ""
        // A whole answer stays over the new question; one that broke off, or never came, gives way to it.
        (shows as? InsightsShows.Answer)?.takeIf { it.progress == AnswerProgress.Whole }
            ?.let { before = before + it.answer }
        shows = InsightsShows.Answer(asked, AnswerProgress.Waiting)
        val payload = building ?: build()
        viewModelScope.launch {
            val sent = payload.await()
            answer(sent, asked.copy(grouping = sent.grouping.key, currency = sent.currency))
        }
    }

    private suspend fun answer(sent: InsightsPayload, asked: SavedAnswer) {
        shows = InsightsShows.Answer(asked, AnswerProgress.Waiting)
        val key = settings.key()
        if (key == null) {
            shows = InsightsShows.Failed(InsightsFailure.NoKey)
        } else {
            val ready = lent.ready(sent.panelsAsked())
            val models = offeredKinds(sent)
            val offered = PanelKind.entries.filterTo(LinkedHashSet()) { it in models || it in ready }
            AnswerReading(asked, sent, offered, lent, ready)
                .shown(openRouter.ask(key, asked.model, sent.toJson(), asked.question, offered))
                .flowOn(dispatchers.default)
                .collect { shows = it }
        }
        // The question is back in its box to be tried again, unless another was typed meanwhile.
        if (shows.fellShort && question.isBlank()) question = asked.question.orEmpty()
        (shows as? InsightsShows.Answer)?.takeIf { it.progress == AnswerProgress.Whole }
            ?.let { settings.saveAnswer(it.answer) }
    }

    private data class Setup(val currency: String, val startDayOfMonth: Int)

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
