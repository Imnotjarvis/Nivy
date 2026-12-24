package com.nivy.paymentnotifications

import com.nivy.paymentnotifications.SetUpRow.Access
import com.nivy.paymentnotifications.SetUpRow.AddPayments
import com.nivy.paymentnotifications.SetUpRow.AllowIt
import com.nivy.paymentnotifications.SetUpRow.GreySwitch
import com.nivy.paymentnotifications.SetUpRow.KeepAwake
import com.nivy.paymentnotifications.SetUpRow.TellEachTime
import com.nivy.paymentnotifications.SetUpRow.TryIt
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Which rows the page has for how it's going. */
class SetUpRowsTest {
    private val on = PaymentsSample.On

    @Test
    fun `listening, or asking whether it is, there's nothing to do but try it`() {
        on.rows() shouldBe listOf(AddPayments, TellEachTime, TryIt)
        on.copy(listening = null).rows() shouldBe listOf(AddPayments, TellEachTime, TryIt)
    }

    @Test
    fun `not listening, Nivy can be kept awake`() {
        on.copy(listening = false).rows() shouldBe listOf(AddPayments, KeepAwake, TellEachTime, TryIt)
    }

    @Test
    fun `without Android's access it asks for it, and helps with a grey switch where it was installed from a file`() {
        val noAccess = on.copy(access = false, listening = false)

        noAccess.rows() shouldBe listOf(AddPayments, AllowIt, GreySwitch, TellEachTime)
        noAccess.copy(fromFile = false).rows() shouldBe listOf(AddPayments, AllowIt, TellEachTime)
    }

    @Test
    fun `off, Android's access is there to take back while it's still given`() {
        val off = on.copy(on = false, listening = false)

        off.rows() shouldBe listOf(AddPayments, Access, TellEachTime)
        off.copy(access = false).rows() shouldBe listOf(AddPayments, TellEachTime)
    }
}
