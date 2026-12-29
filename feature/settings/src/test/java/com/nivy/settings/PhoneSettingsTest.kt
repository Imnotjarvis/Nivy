package com.nivy.settings

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.nivy.domain.RootScreen
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.Test

/** What Settings asks the phone, and which of its pages it opens. */
class PhoneSettingsTest {
    private val keyguard = mockk<KeyguardManager>()
    private val phone = PhoneSettings(
        context = mockk<Context> { every { getSystemService(Context.KEYGUARD_SERVICE) } returns keyguard },
    )

    @Test
    fun `the phone says whether it has a screen lock`() {
        listOf(true, false).forEach { secure ->
            every { keyguard.isDeviceSecure } returns secure

            phone.hasScreenLock() shouldBe secure
        }
    }

    @Test
    fun `a screen lock is set on the phone's page for it, or in its security settings without one`() {
        opened(hasFirst = true) { openScreenLock(it) }.map { it.action } shouldBe
            listOf(DevicePolicyManager.ACTION_SET_NEW_PASSWORD)

        opened(hasFirst = false) { openScreenLock(it) }.map { it.action } shouldBe
            listOf(DevicePolicyManager.ACTION_SET_NEW_PASSWORD, Settings.ACTION_SECURITY_SETTINGS)
    }

    // The pages [open] tries, on a phone that has the first of them or not.
    private fun opened(hasFirst: Boolean, open: PhoneSettings.(RootScreen) -> Unit): List<Intent> {
        val tried = mutableListOf<Intent>()
        val rootScreen = mockk<RootScreen> { every { openPage(capture(tried)) } returns hasFirst }
        phone.open(rootScreen)
        return tried
    }
}
