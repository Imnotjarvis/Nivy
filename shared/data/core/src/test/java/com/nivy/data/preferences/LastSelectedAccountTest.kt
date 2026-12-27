package com.nivy.data.preferences

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test

class LastSelectedAccountTest {
    private val phone = InMemoryPreferencesDataStore()
    private val preferences = AppPreferences(phone)

    @Test
    fun `the account last chosen is remembered, unless the phone has no room for it`() = runTest {
        // given
        preferences.setLastSelectedAccountId("bank")
        phone.full = true

        // when: the transaction it's chosen for goes on all the same
        preferences.setLastSelectedAccountId("cash")

        // then
        preferences.lastSelectedAccountId() shouldBe "bank"
    }
}
