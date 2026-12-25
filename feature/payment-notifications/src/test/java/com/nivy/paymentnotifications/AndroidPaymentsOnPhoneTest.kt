package com.nivy.paymentnotifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.service.notification.StatusBarNotification
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.detectEnvironment
import com.nivy.paymentreader.Handover
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.UUID

/** What's posted of a payment, as Android gets it. */
class AndroidPaymentsOnPhoneTest {
    // For Android's own notification, and the app's words. Its Android is 16, without what 17 adds to a
    // notification's action: told that it's 17, as it is by default, androidx asks for that.
    @get:Rule
    val paparazzi = Paparazzi(environment = detectEnvironment().copy(compileSdkVersion = Build.VERSION_CODES.BAKLAVA))

    private data class Posted(val tag: String, val id: Int, val notification: Notification)
    private data class Opened(val intent: Intent, val flags: Int, val opens: PendingIntent = mockk())

    private val posted = mutableListOf<Posted>()
    private val channels = mutableListOf<NotificationChannel>()
    private val started = mutableListOf<Opened>()
    private val sent = mutableListOf<Opened>()
    private val manager = mockk<NotificationManager>(relaxed = true) {
        every { createNotificationChannel(any()) } answers { channels += firstArg<NotificationChannel>() }
        every { notify(any(), any(), any()) } answers { posted += Posted(firstArg(), secondArg(), thirdArg()) }
    }
    private val phone by lazy {
        val context = object : ContextWrapper(paparazzi.context) {
            override fun getSystemService(name: String): Any? =
                if (name == NOTIFICATION_SERVICE) manager else super.getSystemService(name)

            override fun getSystemServiceName(serviceClass: Class<*>): String? =
                if (serviceClass == NotificationManager::class.java) {
                    NOTIFICATION_SERVICE
                } else {
                    super.getSystemServiceName(serviceClass)
                }

            override fun getPackageName() = Nivy
        }
        AndroidPaymentsOnPhone(context, appStarter = mockk { every { getRootIntent() } answers { Intent(Root) } })
    }

    @Before
    fun setUp() {
        mockkStatic(PendingIntent::class)
        every { PendingIntent.getActivity(any<Context>(), any(), any(), any()) } answers {
            Opened(thirdArg(), arg(3)).also { started += it }.opens
        }
        every { PendingIntent.getBroadcast(any<Context>(), any(), any(), any()) } answers {
            Opened(thirdArg(), arg(3)).also { sent += it }.opens
        }
    }

    @After
    fun tearDown() = unmockkStatic(PendingIntent::class)

    @Test
    fun `a payment is told without a sound, and only in the phone's own list once it's unlocked`() {
        // when
        phone.show(First, "12.50 EUR at Esselunga", "Added to Intesa Sanpaolo")

        // then
        with(posted.single().notification) {
            visibility shouldBe Notification.VISIBILITY_SECRET
            publicVersion.shouldBeNull()
            tickerText.shouldBeNull()
            flags and Notification.FLAG_LOCAL_ONLY shouldBe Notification.FLAG_LOCAL_ONLY
            flags and Notification.FLAG_AUTO_CANCEL shouldBe Notification.FLAG_AUTO_CANCEL
            category shouldBe Notification.CATEGORY_STATUS
            extras.getCharSequence(Notification.EXTRA_TITLE).toString() shouldBe "12.50 EUR at Esselunga"
            extras.getCharSequence(Notification.EXTRA_TEXT).toString() shouldBe "Added to Intesa Sanpaolo"
            actions.map { it.title.toString() } shouldContainExactly listOf("Undo")
            channelId shouldBe channels.single().id
        }
        with(channels.single()) {
            importance shouldBe NotificationManager.IMPORTANCE_LOW
            shouldVibrate() shouldBe false
            shouldShowLights() shouldBe false
            name.toString() shouldBe "Payments added"
        }
    }

    @Test
    fun `each payment has its own notification, whose Undo is its own`() {
        // when
        phone.show(First, "12.50 EUR", "Added to Intesa Sanpaolo")
        phone.show(Second, "12.50 EUR", "Added to Intesa Sanpaolo")

        // then
        posted.map { it.tag to it.id }.toSet().size shouldBe 2
        sent.map { UUID.fromString(it.intent.data?.schemeSpecificPart) } shouldContainExactly listOf(First, Second)
        sent[0].intent.filterEquals(sent[1].intent) shouldBe false
        sent.forEach {
            it.intent.component shouldBe ComponentName(Nivy, UndoPaymentReceiver::class.java.name)
            it.intent.extras.shouldBeNull()
        }
        (sent + started).forEach { it.flags and PendingIntent.FLAG_IMMUTABLE shouldBe PendingIntent.FLAG_IMMUTABLE }
    }

    @Test
    fun `a tap opens Nivy as its icon does, where it was left`() {
        // when
        phone.show(First, "12.50 EUR", "Added to Intesa Sanpaolo")

        // then
        val icons = Intent(Root).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        started.single().intent.filterEquals(icons) shouldBe true
        posted.single().notification.contentIntent shouldBe started.single().opens
    }

    @Test
    fun `the made-up payment is the one the reader reads, and Android takes it away should Nivy end`() {
        // when
        phone.showMadeUp("Made-up payment", "You paid 1.00 EUR at Test Shop")

        // then
        with(posted.single()) {
            tag shouldBe Handover.TestTag
            notification.timeoutAfter shouldNotBe 0
            notification.visibility shouldBe Notification.VISIBILITY_SECRET
            notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).shouldBeNull()
            notification.actions.shouldBeNull()
            // The reader leaves these out.
            notification.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_GROUP_SUMMARY) shouldBe 0
        }

        // when
        phone.takeAwayMadeUp()

        // then
        verify { manager.cancel(posted.single().tag, posted.single().id) }
    }

    @Test
    fun `only the payments' notifications count as theirs`() {
        // given
        phone.show(First, "12.50 EUR", "Added to Intesa Sanpaolo")
        phone.showMadeUp("Made-up payment", "You paid 1.00 EUR at Test Shop")
        every { manager.activeNotifications } answers {
            posted.map { of ->
                mockk<StatusBarNotification> {
                    every { tag } returns of.tag
                    every { id } returns of.id
                }
            }.toTypedArray()
        }

        // then
        phone.shown() shouldContainExactly setOf(First)

        // when
        phone.takeAway(First)

        // then
        verify { manager.cancel(posted.first().tag, posted.first().id) }
    }

    @Test
    fun `Android shows none without the permission, or with their channel off`() {
        // given: allowed, and none shown yet
        every { manager.areNotificationsEnabled() } returns true
        every { manager.getNotificationChannel(any()) } returns null

        // then
        phone.showsNotifications() shouldBe true

        // when
        every { manager.getNotificationChannel(any()) } returns
            NotificationChannel("payments_added", "Payments added", NotificationManager.IMPORTANCE_NONE)

        // then
        phone.showsNotifications() shouldBe false

        // when
        every { manager.getNotificationChannel(any()) } returns null
        every { manager.areNotificationsEnabled() } returns false

        // then
        phone.showsNotifications() shouldBe false
    }

    private companion object {
        const val Nivy = "com.ivy.wallet.offline"
        val Root = Intent().setComponent(ComponentName(Nivy, "com.ivy.wallet.RootActivity"))
        val First: UUID = UUID.randomUUID()
        val Second: UUID = UUID.randomUUID()
    }
}
