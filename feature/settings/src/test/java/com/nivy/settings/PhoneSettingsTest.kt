package com.nivy.settings

import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.nivy.domain.RootScreen
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

/** What Settings asks the phone, and which of its pages it opens. */
class PhoneSettingsTest {
    private val keyguard = mockk<KeyguardManager>()

    // Nivy's notifications are on, and the reminder's channel isn't there until the first one is shown.
    private val notifications = mockk<NotificationManager> {
        every { areNotificationsEnabled() } returns true
        every { getNotificationChannel("transaction_reminder") } returns null
    }
    private val phone = PhoneSettings(
        context = mockk<Context> {
            every { getSystemService(Context.KEYGUARD_SERVICE) } returns keyguard
            every { getSystemService(NotificationManager::class.java) } returns notifications
            every { packageName } returns Nivy
        },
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

    @Test
    fun `the reminder shows while Nivy's notifications are on, and its own aren't off`() {
        phone.showsReminder() shouldBe true

        // when
        every { notifications.areNotificationsEnabled() } returns false

        // then
        phone.showsReminder() shouldBe false

        // when only the reminder's are off
        turnReminderOff()

        // then
        phone.showsReminder() shouldBe false
    }

    @Test
    fun `with Nivy's notifications off the reminder asks Android for them`() {
        // given: its own are off too
        turnReminderOff()
        every { notifications.areNotificationsEnabled() } returns false

        // then
        opened(hasFirst = true, asks = 1) { allowReminder(it) } shouldBe emptyList()
    }

    @Test
    fun `with only the reminder's off its page opens, or Nivy's on a phone without it`() {
        // given
        turnReminderOff()

        // then
        val page = opened(hasFirst = true) { allowReminder(it) }.single()
        page.action shouldBe Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
        page.getStringExtra(Settings.EXTRA_APP_PACKAGE) shouldBe Nivy
        page.getStringExtra(Settings.EXTRA_CHANNEL_ID) shouldBe "transaction_reminder"

        opened(hasFirst = false, asks = 1) { allowReminder(it) }.map { it.action } shouldBe listOf(page.action)
    }

    private fun turnReminderOff() {
        every { notifications.areNotificationsEnabled() } returns true
        every { notifications.getNotificationChannel("transaction_reminder") } returns mockk {
            every { importance } returns NotificationManager.IMPORTANCE_NONE
        }
    }

    // The pages [open] tries, on a phone that has the first of them or not, and how often it asks Android to let
    // Nivy post notifications.
    private fun opened(hasFirst: Boolean, asks: Int = 0, open: PhoneSettings.(RootScreen) -> Unit): List<Intent> {
        val tried = mutableListOf<Intent>()
        val rootScreen = mockk<RootScreen>(relaxUnitFun = true) {
            every { openPage(capture(tried)) } returns hasFirst
        }
        phone.open(rootScreen)
        verify(exactly = asks) { rootScreen.askToNotify() }
        return tried
    }

    private companion object {
        const val Nivy = "com.nivy.wallet"
    }
}
