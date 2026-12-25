package com.nivy.paymentnotifications

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.provider.Settings
import com.nivy.base.TestDispatchersProvider
import com.nivy.domain.RootScreen
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** What the phone is asked: which of its apps there are, and which of its own pages to open. */
class PhoneSideTest {
    private val packages = mockk<PackageManager>()
    private val context = mockk<Context> {
        every { packageName } returns Nivy
        every { packageManager } returns packages
    }

    @Test
    fun `every app with an icon is there by name but Nivy, one with two icons once`() = runTest {
        // given
        val asked = mutableListOf<Intent>()
        every { packages.queryIntentActivities(capture(asked), any<Int>()) } returns listOf(
            icon("com.paypal", "PayPal"),
            icon(Nivy, "Nivy"),
            icon("com.edenred", "edenred"),
            icon("com.paypal", "PayPal"),
            icon("com.android.clock", "Clock"),
        )

        // when
        val apps = AndroidPhoneApps(context, TestDispatchersProvider).all()

        // then
        apps shouldBe listOf(
            PhoneApp("com.android.clock", "Clock"),
            PhoneApp("com.edenred", "edenred"),
            PhoneApp("com.paypal", "PayPal"),
        )
        asked.map { it.action to it.categories } shouldBe listOf(Intent.ACTION_MAIN to setOf(Intent.CATEGORY_LAUNCHER))
    }

    @Test
    fun `where notifications are allowed is Nivy's own switch, or every app's on a phone without that page`() {
        val own = opened(hasFirst = true) { openAccess(it) }.single()
        own.action shouldBe Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS
        own.getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME) shouldBe
            "$Nivy/com.nivy.paymentreader.PaymentListener"

        opened(hasFirst = false) { openAccess(it) }.last().action shouldBe
            Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
    }

    @Test
    fun `Android's page about Nivy opens, and for its battery too where there's no list of its own`() {
        val pages = listOf(
            opened(hasFirst = true) { openAppInfo(it) }.single(),
            opened(hasFirst = false) { openBattery(it) }.last(),
        )

        pages.forEach {
            it.action shouldBe Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            it.dataString shouldBe "package:$Nivy"
        }
    }

    @Test
    fun `a Samsung's list of the apps that never sleep opens, or Android's page about Nivy without it`() {
        val list = opened(hasFirst = true, onSamsung = true) { openBattery(it) }.single()
        list.action shouldBe "com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY"
        list.`package` shouldBe "com.samsung.android.lool"
        list.getIntExtra("activity_type", 0) shouldBe 2

        opened(hasFirst = false, onSamsung = true) { openBattery(it) }.map { it.action } shouldBe
            listOf(list.action, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    }

    // The pages [open] tries, on a phone that has the first of them or not.
    private fun opened(
        hasFirst: Boolean,
        onSamsung: Boolean = false,
        open: PhonePages.(RootScreen) -> Unit,
    ): List<Intent> {
        val tried = mutableListOf<Intent>()
        val rootScreen = mockk<RootScreen> { every { openPage(capture(tried)) } returns hasFirst }
        spyk(AndroidPhonePages(context, FakePaymentsOnPhone())) { every { samsung } returns onSamsung }.open(rootScreen)
        return tried
    }

    private fun icon(app: String, name: String) = ResolveInfo().apply {
        activityInfo = ActivityInfo().apply {
            applicationInfo = mockk<ApplicationInfo> { every { loadLabel(packages) } returns name }
                .also { it.packageName = app }
        }
    }

    private companion object {
        const val Nivy = "com.nivy.wallet"
    }
}
