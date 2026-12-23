package com.nivy.wallet.ui.edit.core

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
        loadedAfter { reading.read { read.await() } } shouldBe false
        loadedAfter { reading.read { true } } shouldBe true
    }

    @Test
    fun `opened again, the last item isn't this opening's`() {
        // given
        reading.read { true }

        // then
        loadedAfter {} shouldBe false
        loadedAfter { reading.read { true } } shouldBe true
    }

    @Test
    fun `none to show isn't loaded`() {
        loadedAfter { reading.read { false } } shouldBe false
    }

    @Test
    fun `what's done before the item is read waits for it, in turn`() {
        // given: the last item, and the next one that's still read
        reading.read { true }
        val read = CompletableDeferred<Boolean>()
        reading.read { read.await() }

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
        reading.read { true }
        val read = CompletableDeferred<Boolean>()
        reading.read { read.await() }

        // when
        reading.whenRead { done += "amount" }
        read.complete(false)
        reading.whenRead { done += "title" }

        // then
        done.shouldBeEmpty()
    }

    /** Whether the item is loaded for a page that opens and then does [actions]. */
    private fun loadedAfter(actions: () -> Unit): Boolean {
        var loaded: Boolean? = null
        runComposeTest(present = { reading.loaded() }, actions = actions) { loaded = this }
        return checkNotNull(loaded)
    }
}
