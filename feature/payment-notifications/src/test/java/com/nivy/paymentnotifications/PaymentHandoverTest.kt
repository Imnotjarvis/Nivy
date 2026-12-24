package com.nivy.paymentnotifications

import android.os.Binder
import android.os.Process
import com.nivy.paymentreader.Handover
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.After
import org.junit.Before
import org.junit.Test

class PaymentHandoverTest {
    private val handover = PaymentHandover()

    @Before
    fun setUp() {
        mockkStatic(Binder::class, Process::class)
        every { Process.myUid() } returns 10_123
    }

    @After
    fun tearDown() = unmockkStatic(Binder::class, Process::class)

    @Test
    fun `only Nivy itself is answered, not even Android`() {
        for (caller in listOf(0, 1_000, 10_124)) {
            // given
            every { Binder.getCallingUid() } returns caller

            // then
            handover.call(Handover.Apps, null, null).shouldBeNull()
        }
    }

    @Test
    fun `it holds nothing to read or change`() {
        handover.query(mockk(), null, null, null, null).shouldBeNull()
        handover.getType(mockk()).shouldBeNull()
        handover.insert(mockk(), null).shouldBeNull()
        handover.update(mockk(), null, null, null) shouldBe 0
        handover.delete(mockk(), null, null) shouldBe 0
    }
}
