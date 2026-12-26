package com.nivy.wallet

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivy.base.time.TimeProvider
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.model.Category
import com.nivy.data.repository.CategoryRepository
import com.nivy.domain.UndoOffer
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import com.nivy.domain.UserWrites
import com.nivy.ui.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The message over the page on screen: what was just done, for as long as it can be taken back.
 * It's the activity's, not a page's, so it stays as the person goes from one page to another.
 */
@HiltViewModel
class UndoViewModel @Inject constructor(
    private val undoOffers: UndoOffers,
    private val dataObserver: DataObserver,
    private val categoryRepository: CategoryRepository,
    private val userWrites: UserWrites,
    private val periodState: PeriodState,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    /** What can be taken back now, or null. */
    var offer by mutableStateOf<UndoOffer?>(null)
        private set

    /** The categories, some of which name what was done. */
    var categories by mutableStateOf<ImmutableList<Category>>(persistentListOf())
        private set

    /** How many times what the pages show has changed from outside them. */
    var outsideChanges by mutableIntStateOf(0)
        private set

    // The day the pages last loaded on, all of them.
    private var loadedOn = timeProvider.localDateNow()

    init {
        viewModelScope.launch {
            undoOffers.current.collectLatest { latest ->
                // Its name first, so that the message comes with it.
                if (latest != null) categories = categoryRepository.findAll().toImmutableList()
                offer = latest
                if (latest != null) {
                    delay(latest.done.shownMillis())
                    undoOffers.withdraw(latest)
                }
            }
        }
        viewModelScope.launch {
            dataObserver.writeEvents.collect { event ->
                when (event) {
                    DataWriteEvent.TransactionsChanged, DataWriteEvent.ExchangeRatesChanged -> outsideChanges++
                    // What it would put back belongs to the data that was replaced.
                    DataWriteEvent.AllDataChange -> undoOffers.current.value?.let(undoOffers::withdraw)
                    DataWriteEvent.AccountsChanged, DataWriteEvent.PaymentNotificationsChanged -> Unit
                }
            }
        }
    }

    /** Takes back what the message offers to. */
    fun undo() {
        val offer = offer ?: return
        viewModelScope.launch {
            userWrites.run(R.string.msg_change_not_saved) { undoOffers.accept(offer) }
        }
    }

    /**
     * The app is back on screen. On another day than its pages loaded on, what they say of today, and
     * this month where no other period was picked, isn't true any more: they load again.
     */
    fun onAppShown() {
        val today = timeProvider.localDateNow()
        if (today == loadedOn) return
        loadedOn = today
        periodState.initSelected(startDayOfMonth = periodState.startDayOfMonth)
        outsideChanges++
    }

    // The app closed with it, an offer isn't waiting when it opens again.
    override fun onCleared() {
        offer?.let(undoOffers::withdraw)
    }

    private fun Undoable.shownMillis(): Long = when (this) {
        is Undoable.AddedAutomatically -> AutomaticShownMillis
        else -> ShownMillis
    }

    private companion object {
        // Long enough to read it and reach Undo; longer for what was added without a tap, as the
        // app opens, when it's least expected.
        const val ShownMillis = 5_000L
        const val AutomaticShownMillis = 8_000L
    }
}
