package com.nivy.data.repository

import com.nivy.base.di.AppCoroutineScope
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.model.sync.Identifiable
import com.nivy.data.model.sync.UniqueId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

class RepositoryMemoFactory @Inject constructor(
    private val dataObserver: DataObserver,
    private val dispatchers: DispatchersProvider,
    @AppCoroutineScope private val appScope: CoroutineScope,
) {
    fun <T : Identifiable<TID>, TID : UniqueId> createMemo(): RepositoryMemo<T, TID> = RepositoryMemo(
        dataObserver = dataObserver,
        dispatchers = dispatchers,
        appScope = appScope,
    )
}

/**
 * A repository's in-memory copy of its table, read from the database once and kept current by
 * the repository's own writes. Readers on any thread see a consistent map; the reads that fill
 * it and the writes that change it take turns, so a row deleted while [findAll] is reading the
 * table can't be put back by it.
 */
class RepositoryMemo<T : Identifiable<TID>, TID : UniqueId> internal constructor(
    private val dataObserver: DataObserver,
    private val dispatchers: DispatchersProvider,
    appScope: CoroutineScope,
) {

    private val _memo = ConcurrentHashMap<TID, T>()
    internal val items: Map<TID, T> = _memo

    @Volatile
    internal var findAllMemoized = false
        private set

    private val mutex = Mutex()

    init {
        // A backup import or "delete all data" rewrites the tables underneath this memo, through
        // the DAOs. Both announce it with AllDataChange; the memo starts over from the database.
        appScope.launch {
            dataObserver.writeEvents
                .filterIsInstance<DataWriteEvent.AllDataChange>()
                .collect { invalidate() }
        }
    }

    suspend fun findAll(
        findAllOperation: suspend () -> List<T>,
        sortMemo: Collection<T>.() -> List<T>,
    ): List<T> {
        if (findAllMemoized) return sortMemo(_memo.values)
        return mutex.withLock {
            if (!findAllMemoized) {
                val all = withContext(dispatchers.io) { findAllOperation() }
                // Replace rather than merge: a row deleted in the meantime must not survive.
                _memo.clear()
                memoize(all)
                findAllMemoized = true
            }
            sortMemo(_memo.values)
        }
    }

    suspend fun findById(
        id: TID,
        findByIdOperation: suspend (TID) -> T?
    ): T? {
        return items[id] ?: mutex.withLock {
            when {
                items[id] != null -> items[id]
                // With the whole table held, an id it hasn't is one the database hasn't either: rows
                // naming a deleted account would otherwise each ask the database for it.
                findAllMemoized -> null
                else -> withContext(dispatchers.io) { findByIdOperation(id) }?.also(::memoize)
            }
        }
    }

    suspend fun findByIds(
        ids: List<TID>,
        findByIdOperation: suspend (TID) -> T?
    ): List<T> = ids.mapNotNull { id -> findById(id, findByIdOperation) }

    suspend fun save(value: T, writeOperation: suspend (T) -> Unit) {
        write({ writeOperation(value) }) { memoize(value) }
    }

    suspend fun saveMany(values: List<T>, writeOperation: suspend (List<T>) -> Unit) {
        write({ writeOperation(values) }) { memoize(values) }
    }

    suspend fun deleteById(id: TID, deleteByIdOperation: suspend (TID) -> Unit) {
        write({ deleteByIdOperation(id) }) { _memo.remove(id) }
    }

    suspend fun deleteAll(deleteAllOperation: suspend () -> Unit) {
        write(deleteAllOperation) { _memo.clear() }
    }

    /**
     * Runs [operation] on the database, then [update] on the memo. A page that closes meanwhile stops neither,
     * or what was stored would be missing here until the app starts again.
     */
    private suspend fun write(operation: suspend () -> Unit, update: () -> Unit) = mutex.withLock {
        withContext(dispatchers.io + NonCancellable) {
            operation()
            update()
        }
    }

    private suspend fun invalidate() {
        mutex.withLock {
            _memo.clear()
            findAllMemoized = false
        }
    }

    private fun memoize(items: List<T>) {
        items.forEach(::memoize)
    }

    private fun memoize(item: T) {
        _memo[item.id] = item
    }
}
