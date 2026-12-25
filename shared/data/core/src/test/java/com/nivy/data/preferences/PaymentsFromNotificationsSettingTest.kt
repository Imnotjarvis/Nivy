package com.nivy.data.preferences

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant

class PaymentsFromNotificationsSettingTest {
    private val preferences = AppPreferences(InMemoryPreferencesDataStore())

    @Test
    fun `until it's turned on, no payment is read, and those added will be told`() = runTest {
        preferences.paymentsFromNotifications.first() shouldBe false
        preferences.tellPayments() shouldBe true
        preferences.paymentsHeardAt() shouldBe null
    }

    @Test
    fun `what's set stays set`() = runTest {
        // given
        val heard = Instant.parse("2026-12-24T20:41:00Z")

        // when
        preferences.setPaymentsFromNotifications(true)
        preferences.setTellPayments(false)
        preferences.setPaymentsHeardAt(heard)

        // then
        preferences.paymentsFromNotifications.first() shouldBe true
        preferences.tellPayments() shouldBe false
        preferences.paymentsHeardAt() shouldBe heard
    }
}
