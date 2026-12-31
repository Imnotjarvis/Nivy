package com.nivy.data.repository

import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.model.sync.Identifiable
import com.nivy.data.model.sync.UniqueId
import com.nivy.data.repository.fake.fakeRepositoryMemoFactory
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.UUID

class RepositoryMemoTest {
    @JvmInline
    private value class ItemId(override val value: UUID) : UniqueId

    private data class Item(override val id: ItemId) : Identifiable<ItemId>

    @Test
    fun `after AllDataChange the memo reads the database again`() = runTest {
        // given a memo that has read everything once
        val dataObserver = DataObserver()
        val memo = fakeRepositoryMemoFactory(dataObserver).createMemo<Item, ItemId>()
        var reads = 0
        val readAll: suspend () -> List<Item> = {
            reads++
            listOf(Item(ItemId(UUID.randomUUID())))
        }
        memo.findAll(readAll) { toList() }
        memo.findAll(readAll) { toList() }
        reads shouldBe 1

        // when the tables are rewritten underneath it
        dataObserver.post(DataWriteEvent.AllDataChange)

        // then the next read goes to the database
        memo.findAll(readAll) { toList() }
        reads shouldBe 2
        memo.findAllMemoized shouldBe true
    }

    @Test
    fun `with the whole table held, an id it hasn't is not looked up in the database`() = runTest {
        // given a memo that has read the whole table
        val memo = fakeRepositoryMemoFactory().createMemo<Item, ItemId>()
        val held = Item(ItemId(UUID.randomUUID()))
        memo.findAll(findAllOperation = { listOf(held) }, sortMemo = { toList() })

        // when an id it hasn't is asked for, as each transaction of a deleted account asks for it
        var lookups = 0
        val found = memo.findById(ItemId(UUID.randomUUID())) {
            lookups++
            null
        }

        // then the memo answers, without the database
        found shouldBe null
        lookups shouldBe 0
        memo.findById(held.id) { error("the memo should answer this") } shouldBe held
    }

    @Test
    fun `before the whole table is read, an id the memo hasn't comes from the database`() = runTest {
        val memo = fakeRepositoryMemoFactory().createMemo<Item, ItemId>()
        val stored = Item(ItemId(UUID.randomUUID()))

        memo.findById(stored.id) { stored } shouldBe stored
        memo.findById(stored.id) { error("the memo should answer this") } shouldBe stored
    }

    @Test
    fun `a row deleted while findAll is reading the table does not come back`() = runTest {
        // given a read of the whole table that is still in progress
        val memo = fakeRepositoryMemoFactory().createMemo<Item, ItemId>()
        val kept = Item(ItemId(UUID.randomUUID()))
        val deleted = Item(ItemId(UUID.randomUUID()))
        val readStarted = CompletableDeferred<Unit>()
        val readFinishes = CompletableDeferred<Unit>()
        val reading = launch {
            memo.findAll(
                findAllOperation = {
                    readStarted.complete(Unit)
                    readFinishes.await()
                    listOf(kept, deleted)
                },
                sortMemo = { toList() },
            )
        }
        readStarted.await()

        // when a row is deleted before that read finishes
        val deleting = launch { memo.deleteById(deleted.id) { } }
        readFinishes.complete(Unit)
        reading.join()
        deleting.join()

        // then the memo answers without the deleted row
        memo.items.keys.toSet() shouldBe setOf(kept.id)
        memo.findAll(
            findAllOperation = { error("the memo should answer this") },
            sortMemo = { toList() },
        ) shouldBe listOf(kept)
    }

    @Test
    fun `a row stored while the page that saved it closes is in the memo too`() = runTest {
        // given a memo that has read the whole table
        val memo = fakeRepositoryMemoFactory().createMemo<Item, ItemId>()
        val table = mutableListOf<Item>()
        memo.findAll(findAllOperation = { table.toList() }, sortMemo = { toList() })

        // when the page closes once the row is stored, before the write is back to say so
        val saved = Item(ItemId(UUID.randomUUID()))
        val stored = CompletableDeferred<Unit>()
        val writeReturns = CompletableDeferred<Unit>()
        val saving = launch {
            memo.save(saved) {
                table += it
                stored.complete(Unit)
                writeReturns.await()
            }
        }
        stored.await()
        saving.cancel()
        writeReturns.complete(Unit)
        saving.join()

        // then
        saving.isCancelled shouldBe true
        memo.findAll(findAllOperation = { table.toList() }, sortMemo = { toList() }) shouldBe listOf(saved)
    }

    @Test
    fun `a row the database refuses to delete stays in the memo`() = runTest {
        // given
        val memo = fakeRepositoryMemoFactory().createMemo<Item, ItemId>()
        val kept = Item(ItemId(UUID.randomUUID()))
        memo.findAll(findAllOperation = { listOf(kept) }, sortMemo = { toList() })

        // when
        shouldThrow<IllegalStateException> { memo.deleteById(kept.id) { error("disk I/O error") } }

        // then
        memo.items.values.toList() shouldBe listOf(kept)
    }
}
