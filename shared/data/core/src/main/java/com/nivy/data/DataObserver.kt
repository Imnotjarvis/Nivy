package com.nivy.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataObserver @Inject constructor() {
    private val _writeEvents = MutableSharedFlow<DataWriteEvent>()
    val writeEvents: Flow<DataWriteEvent> = _writeEvents

    suspend fun post(event: DataWriteEvent) {
        _writeEvents.emit(event)
    }
}

/** Writes that others react to; no write announces what it wrote, as no one reads it. */
sealed interface DataWriteEvent {
    /**
     * Accounts were saved or deleted: the accounts tab loads them again. What changes them posts it once all
     * that goes with them is saved, never within its database transaction, as a page would read what was before.
     */
    data object AccountsChanged : DataWriteEvent

    /**
     * Every table was rewritten underneath the repositories, by a backup restored, all data
     * deleted or a database transaction: memos read the database again, as the accounts tab does.
     */
    data object AllDataChange : DataWriteEvent

    /**
     * Transactions, or what a page shows beside them, changed without leaving the page, as a quick
     * add, an automatic payment and Undo do: the page on screen loads again.
     */
    data object TransactionsChanged : DataWriteEvent

    /**
     * Exchange rates were downloaded and saved, whatever started the download. An amount without a rate
     * counts as 0, and the others come to more or less now: the page on screen loads again.
     */
    data object ExchangeRatesChanged : DataWriteEvent

    /**
     * What Nivy keeps of the payments read from notifications changed, or the apps and cards they're
     * read for: one can come in while their pages are open. [TransactionsChanged] comes too when a
     * transaction changed with it.
     */
    data object PaymentNotificationsChanged : DataWriteEvent
}
