package com.nivy.wallet.ui.edit.core

import androidx.compose.runtime.retain.ManagedRetainedValuesStore
import androidx.compose.runtime.retain.withLocalRetainedValuesStore
import com.nivy.ui.testing.runComposeTest
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Test

/** An editor's item as it's read: when it's there to show, and what's done to it before that. */
class EditorReadingTest {
    private val reading = EditorReading(CoroutineScope(Dispatchers.Unconfined))
    private val done = mutableListOf<String>()

    @Test
    fun `an item is loaded once it's read`() {
        // given: one that's still read
        val read = CompletableDeferred<Boolean>()

        // then
        loadedAfter { read { read.await() } } shouldBe false
        loadedAfter { read { true } } shouldBe true
    }

    @Test
    fun `opened again, the last item isn't this opening's`() {
        // given
        read { true }

        // then
        loadedAfter {} shouldBe false
        loadedAfter { read { true } } shouldBe true
    }

    @Test
    fun `none to show isn't loaded`() {
        loadedAfter { read { false } } shouldBe false
    }

    @Test
    fun `what's done before the item is read waits for it, in turn`() {
        // given: the last item, and the next one that's still read
        read { true }
        val read = CompletableDeferred<Boolean>()
        read { read.await() }

        // when
        reading.whenRead { done += "amount" }
        reading.whenRead { done += "title" }

        // then
        done.shouldBeEmpty()
        read.complete(true)
        done shouldBe listOf("amount", "title")

        // when
        reading.whenRead { done += "category" }

        // then
        done.last() shouldBe "category"
    }

    @Test
    fun `with none to show, what's done is dropped, before that's known and after`() {
        // given: the last item, and none the next time
        read { true }
        val read = CompletableDeferred<Boolean>()
        read { read.await() }

        // when
        reading.whenRead { done += "amount" }
        read.complete(false)
        reading.whenRead { done += "title" }

        // then
        done.shouldBeEmpty()
    }

    @Test
    fun `drawn anew while it's open, the page shows the item it has, and reads nothing`() {
        // given: one that's still read
        val screen = Any()
        val read = CompletableDeferred<Boolean>()
        read(screen) {
            done += "read"
            read.await()
        }

        // when: before it's read
        read(screen) { done.add("read again") }

        // then
        done shouldBe listOf("read")

        // when: once it is
        read.complete(true)
        val loaded = loadedAfter { read(screen) { done.add("read again") } }

        // then
        done shouldBe listOf("read", "shown again")
        loaded shouldBe true
        // Another opening of the same kind of screen reads its own.
        read { done.add("another read") }
        done.last() shouldBe "another read"
    }

    @Test
    fun `one that can change meanwhile takes that in once it's shown again, and what's done waits for it`() {
        // given
        val screen = Any()
        read(screen) { true }
        val refreshed = CompletableDeferred<Boolean>()
        val refresh = suspend {
            done += "refreshed"
            refreshed.await()
        }

        // when: drawn anew again before that's done
        repeat(2) { read(screen, refresh) { done.add("read again") } }
        reading.whenRead { done += "amount" }

        // then
        done shouldBe listOf("shown again", "refreshed")

        // when
        val loaded = loadedAfter { refreshed.complete(true) }

        // then
        done shouldBe listOf("shown again", "refreshed", "amount")
        loaded shouldBe true
    }

    @Test
    fun `one that's gone by then isn't loaded, and what's done is dropped`() {
        // given
        val screen = Any()
        read(screen) { true }

        // when
        val loaded = loadedAfter {
            read(screen, refresh = { false }) { true }
            reading.whenRead { done += "amount" }
        }

        // then
        loaded shouldBe false
        done shouldBe listOf("shown again")
    }

    @Test
    fun `with none to show the last time, it's looked for again`() {
        // given
        val screen = Any()
        read(screen) { false }

        // then
        loadedAfter { read(screen) { true } } shouldBe true
    }

    @Test
    fun `a page that comes back has its item from its first frame`() {
        // given: what the page retains, kept as it goes
        val kept = ManagedRetainedValuesStore()
        loadedAfter(kept) { read { true } } shouldBe true

        // then
        loadedAfter(kept) {} shouldBe true
    }

    private fun read(
        screen: Any = Any(),
        refresh: suspend () -> Boolean = { true },
        item: suspend CoroutineScope.() -> Boolean,
    ) = reading.read(screen, showAgain = { done += "shown again" }, refresh, item)

    /** Whether the item is loaded for a page that opens, or comes back with what's [kept], and then does [actions]. */
    private fun loadedAfter(
        kept: ManagedRetainedValuesStore = ManagedRetainedValuesStore(),
        actions: () -> Unit,
    ): Boolean {
        var loaded: Boolean? = null
        runComposeTest(
            present = { withLocalRetainedValuesStore(kept) { reading.loaded() } },
            actions = actions,
        ) { loaded = this }
        return checkNotNull(loaded)
    }
}
