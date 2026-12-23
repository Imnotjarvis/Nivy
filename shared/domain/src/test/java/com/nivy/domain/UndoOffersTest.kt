package com.nivy.domain

import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import io.kotest.matchers.shouldBe
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class UndoOffersTest {
    private val dataObserver = mockk<DataObserver>(relaxUnitFun = true)
    private val offers = UndoOffers(dataObserver)
    private val takenBack = mutableListOf<String>()

    @Test
    fun `accepted, what was done is taken back once, and the pages hear of it`() = runTest {
        // given
        offers.offer(Skipped) { takenBack += "phone" }
        val phone = offers.current.value!!
        phone.done shouldBe Skipped

        // when: a second tap comes before the message is gone
        offers.accept(phone)
        offers.accept(phone)

        // then
        takenBack shouldBe listOf("phone")
        offers.current.value shouldBe null
        coVerify(exactly = 1) { dataObserver.post(DataWriteEvent.TransactionsChanged) }
    }

    @Test
    fun `the latest replaces the other, which can't be taken back any more`() = runTest {
        // given: the same twice, each its own offer
        offers.offer(Skipped) { takenBack += "phone" }
        val phone = offers.current.value!!
        offers.offer(Skipped) { takenBack += "rent" }

        // when
        offers.withdraw(phone)
        offers.accept(phone)

        // then
        takenBack shouldBe emptyList()

        // when
        offers.accept(offers.current.value!!)

        // then
        takenBack shouldBe listOf("rent")
    }

    @Test
    fun `withdrawn, it can't be taken back`() = runTest {
        // given
        offers.offer(Skipped) { takenBack += "phone" }
        val phone = offers.current.value!!

        // when
        offers.withdraw(phone)
        offers.accept(phone)

        // then
        offers.current.value shouldBe null
        takenBack shouldBe emptyList()
        coVerify(exactly = 0) { dataObserver.post(any()) }
    }

    @Test
    fun `with much deleted for good, whatever was offered ends`() = runTest {
        // given
        offers.offer(Skipped) { takenBack += "phone" }
        val phone = offers.current.value!!

        // when
        offers.withdraw()
        offers.accept(phone)

        // then
        offers.current.value shouldBe null
        takenBack shouldBe emptyList()
    }

    private companion object {
        val Skipped = Undoable.Skipped(emptyList())
    }
}
