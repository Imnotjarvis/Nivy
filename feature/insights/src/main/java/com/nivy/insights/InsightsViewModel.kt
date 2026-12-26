package com.nivy.insights

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import com.nivy.data.insights.SavedChat
import com.nivy.data.insights.SavedTurn
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.InsightsPayloadUseCase
import com.nivy.insights.answer.offeredKinds
import com.nivy.insights.scene.SceneReading
import com.nivy.insights.scene.totalsId
import com.nivy.insights.scene.with
import com.nivy.ui.ComposeViewModel
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Insights' page, a chat. Its period is its own, the last 12 months at first, and the app's shared one
 * never changes with it. The payload of the period is put together as the period changes, and
 * What's sent lists that same object, which Get insights sends, offering the panel kinds it has the
 * data for ([offeredKinds]) and those the screens have something to show in ([lent]). The turns before go
 * with each question ([GoesAlong]), and where the last answer's sliders are. The question leaves its box as
 * it's sent, and is back in it when there's no answer, or only part of one. The answer shows as the model
 * writes it ([Answering]), and once it's whole the chat is kept with it ([KeptChat]), to show and go on from
 * the next time the page opens, until it's cleared.
 *
 * It lives as long as the page is open, also while one that a link opens covers it: a question under way goes
 * on, and the page is back as it was left.
 *
 * @property lent the panels the screens lend, which the page draws those of an answer with.
 */
@Stable
@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val payloadUseCase: InsightsPayloadUseCase,
    private val settings: InsightsSettings,
    private val kept: KeptChat,
    private val openRouter: OpenRouterDataSource,
    private val currencyRepository: CurrencyRepository,
    private val appPreferences: AppPreferences,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
    private val dispatchers: DispatchersProvider,
    val lent: LentPanels,
) : ComposeViewModel<InsightsState, InsightsEvent>() {
    private var period by mutableStateOf(DefaultPeriod)
    private var toSend by mutableStateOf<ToSend?>(null)
    private var question by mutableStateOf("")
    private var before by mutableStateOf<List<SavedTurn>>(emptyList())
    private var earlier by mutableIntStateOf(0)
    private var shows by mutableStateOf<InsightsShows>(InsightsShows.Opening)
    private var cost by mutableStateOf<Double?>(null)
    private var model by mutableStateOf(InsightsSettings.DefaultModel)
    private var choosePeriod by mutableStateOf<ChoosePeriodModalData?>(null)
    private var showingSent by mutableStateOf(false)

    /** How far the page is scrolled: at its last question as it opens, and where it was left as it's back. */
    internal val scroll = ScrollState(AtLastQuestion)

    /** Where the sliders of the chat's salary splits are: gone as the chat is cleared, and back with its Undo. */
    internal val splitStops: SplitStops = mutableStateMapOf()

    // The base currency and the day months start on, read once the page starts.
    private val setup = CompletableDeferred<Setup>()

    // The payload of the period shown, on its way or put together.
    private var building: Deferred<ToSend>? = null
    private var builds = 0

    // The chat kept from before, being read as the page opens; null until the page starts.
    private var opening: Job? = null

    // The last question, until its answer is there.
    private var asking: Job? = null

    // What the person set in the last answer, by its scene and where in it: set again each time more of the
    // answer comes, as it's read from the model's words anew.
    private val setInLast = mutableMapOf<Pair<Int, String>, Double>()

    @Composable
    override fun uiState(): InsightsState = InsightsState(
        period = period,
        payload = toSend?.payload,
        totals = toSend?.totals,
        question = question,
        before = before,
        earlier = earlier,
        shows = shows,
        cost = cost,
        model = model,
        choosePeriod = choosePeriod,
        showingSent = showingSent,
    )

    /**
     * Reads what the page needs, the chat kept from before, and the payload of the period. A page that's back
     * from under another only [reads again][readAgain] what may have changed meanwhile.
     */
    fun start() {
        if (opening != null) return readAgain()
        build()
        opening = viewModelScope.launch {
            val chat = kept.read()
            if (shows == InsightsShows.Opening) shows = InsightsShows.NothingAsked
            show(chat)
        }
        viewModelScope.launch {
            setup.complete(Setup(currencyRepository.getBaseCurrency().code, appPreferences.startDayOfMonth()))
        }
        viewModelScope.launch { settings.model.collect { model = it } }
        viewModelScope.launch { kept.undone.collect(::putBack) }
    }

    /**
     * Puts what's sent together again, as what it's of has changed, and shows the chat kept if there's none on
     * the page, as it may be back: one on the page stays.
     */
    fun readAgain() {
        build()
        if (shows == InsightsShows.NothingAsked) viewModelScope.launch { show(kept.read()) }
    }

    override fun onEvent(event: InsightsEvent) {
        when (event) {
            InsightsEvent.ChoosePeriod -> choosePeriod = ChoosePeriodModalData(period = period)
            is InsightsEvent.SetPeriod -> showPeriod(event.period)
            InsightsEvent.ShowSent -> showingSent = true
            is InsightsEvent.ChangeQuestion -> question = event.question.take(MaxQuestion)
            is InsightsEvent.GetInsights -> ask(event.periodWords)
            is InsightsEvent.SetInAnswer -> set(event)
            InsightsEvent.ShowEarlier -> earlier = (earlier - TurnsAtOnce).coerceAtLeast(0)
            InsightsEvent.Clear -> clear()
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
    private fun build(): Deferred<ToSend> {
        val chosen = period
        val build = ++builds
        return viewModelScope.async {
            val payload = payloadOf(chosen, setup.await())
            ToSend(payload, withContext(dispatchers.default) { payload.totalsId() })
                .also { if (build == builds) toSend = it }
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

    // Shows a [chat] kept, whole, unless something was asked meanwhile.
    private fun show(chat: SavedChat?) {
        val last = chat?.turns?.lastOrNull()
        if (last == null || shows != InsightsShows.NothingAsked) return
        before = chat.turns.dropLast(1)
        earlier = earlierThanShown()
        shows = InsightsShows.Answer(last)
        cost = chat.cost
    }

    // How many turns a chat that's [before] its last question leaves off the page as it comes onto it.
    private fun earlierThanShown() = (before.size + 1 - TurnsAtOnce).coerceAtLeast(0)

    // Asks once the chat kept is read, which the question goes on from: it is, but for the page's first moment.
    private fun ask(periodWords: String) {
        if (asking?.isActive == true) return
        val payload = building ?: build()
        asking = viewModelScope.launch {
            opening?.join()
            ask(periodWords, payload)
        }
    }

    // Sends the payload What's sent lists, the question and what goes along, and shows what comes back as it comes.
    private suspend fun ask(periodWords: String, payload: Deferred<ToSend>) {
        kept.startedAnew()
        // A whole answer stays over the new question; one that broke off, or never came, gives way to it.
        val chat = wholeTurns(before, shows)
        val asked = SavedTurn(
            question = question.trim().takeIf { it.isNotEmpty() },
            period = periodWords,
            askedAt = later(),
            model = model,
            set = slidersIn(chat),
        )
        question = ""
        setInLast.clear()
        before = chat
        shows = InsightsShows.Answer(asked, AnswerProgress.Waiting)
        val sent = payload.await()
        val key = settings.key()
        if (key == null) shows = InsightsShows.Failed(InsightsFailure.NoKey) else answer(key, asked, chat, sent)
        // The question is back in its box to be tried again, unless another was typed meanwhile.
        if (shows.fellShort && question.isBlank()) question = asked.question.orEmpty()
    }

    private suspend fun answer(key: String, asked: SavedTurn, chat: List<SavedTurn>, sent: ToSend) {
        val ready = lent.ready(sent.payload.panelsAsked())
        val models = offeredKinds(sent.payload)
        val offered = PanelKind.entries.filterTo(LinkedHashSet()) { it in models || it in ready }
        val question = withContext(dispatchers.default) {
            GoesAlong(chat, sent.totals).asking(asked, sent.payload.toJson(), offered)
        }
        Answering(asked) { SceneReading(asked, chat, sent.payload, offered, lent, ready) }
            .shown(openRouter.ask(key, asked.model, question))
            .flowOn(dispatchers.default)
            .collect(::showNow)
    }

    // Shows what there is of the answer [now], as the person set it. What it cost counts whatever came of it.
    private fun showNow(now: AnswerNow) {
        val answer = now.shows as? InsightsShows.Answer
        shows = answer?.copy(
            turn = setInLast.entries.fold(answer.turn) { turn, (at, value) -> turn.with(at.first, at.second, value) },
        ) ?: now.shows
        now.cost?.let { cost = (cost ?: 0.0) + it }
        if (now.cost != null || answer?.progress == AnswerProgress.Whole) keep()
    }

    // When a question is asked: now, or just after the last one, as it also says which turn is which.
    private fun later(): Long {
        val last = (shows as? InsightsShows.Answer)?.turn ?: before.lastOrNull()
        return maxOf(timeProvider.utcNow().toEpochMilli(), last?.askedAt?.plus(1) ?: 0)
    }

    private fun set(event: InsightsEvent.SetInAnswer) {
        fun SavedTurn.withIt() = if (askedAt == event.turn) with(event.scene, event.path, event.value) else this
        before = before.map { it.withIt() }
        (shows as? InsightsShows.Answer)?.let { last ->
            if (last.turn.askedAt == event.turn) setInLast[event.scene to event.path] = event.value
            shows = last.copy(turn = last.turn.withIt())
        }
        keep(soon = true)
    }

    // Keeps the chat, but for an answer that isn't whole: with none that is there's nothing to keep.
    private fun keep(soon: Boolean = false) {
        onPage().kept()?.let { kept.keep(it, soon) }
    }

    private fun clear() {
        asking?.cancel()
        val was = onPage()
        kept.clear(was.copy(shows = was.shows.cutOff(), question = was.question.ifBlank { was.shows.goneFromBox() }))
        before = emptyList()
        earlier = 0
        splitStops.clear()
        shows = InsightsShows.NothingAsked
        cost = null
    }

    // Puts a chat cleared back as it [was], unless something has been asked since.
    private fun putBack(was: ChatOnPage) {
        if (shows.asked) return
        before = was.before
        earlier = earlierThanShown()
        splitStops.putAll(was.splitStops)
        shows = was.shows
        cost = was.cost
        if (question.isBlank()) question = was.question
    }

    private fun onPage() = ChatOnPage(before, shows, question, cost, splitStops.toMap())

    // The payload of a period, and what says which totals it has ([totalsId]).
    private class ToSend(val payload: InsightsPayload, val totals: String)

    private data class Setup(val currency: String, val startDayOfMonth: Int)

    companion object {
        /** The period the page starts on. */
        val DefaultPeriod = TimePeriod(lastNRange = LastNTimeRange(periodN = 12, periodType = IntervalType.MONTH))

        /** The longest question. */
        const val MaxQuestion = 500

        /** How many turns the page shows as it opens, the last ones, and how many more each time it's at its top. */
        const val TurnsAtOnce = 10
    }
}

// What the page shows once an answer that was on its way isn't any more: what came of it.
private fun InsightsShows.cutOff(): InsightsShows =
    if (this is InsightsShows.Answer && underway) copy(progress = AnswerProgress.Stopped) else this

// The question whose answer is on its way, which left its box as it was sent; empty without one.
private fun InsightsShows.goneFromBox(): String =
    (this as? InsightsShows.Answer)?.takeIf { it.underway }?.turn?.question.orEmpty()

// What the screens' panels are worked out for: the days the payload's totals are of, none after
// today, with its months and in its currency.
private fun InsightsPayload.panelsAsked(): PanelsAsked {
    val last = minOf(period.last, today)
    return PanelsAsked(days = minOf(period.first, last)..last, startDayOfMonth = monthStartDay, currency = currency)
}
