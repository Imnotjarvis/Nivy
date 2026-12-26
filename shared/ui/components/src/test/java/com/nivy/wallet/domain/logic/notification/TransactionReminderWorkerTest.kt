package com.nivy.wallet.domain.logic.notification

import android.app.PendingIntent
import android.content.Intent
import com.ivy.wallet.domain.logic.notification.TransactionReminderWorker
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.db.dao.fake.FakeTransactionDao
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.preferences.AppPreferences
import com.nivy.domain.AppStarter
import com.nivy.wallet.android.notification.NotificationService
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

class TransactionReminderWorkerTest {
    private val transactionDao = FakeTransactionDao()
    private var turnedOn = true
    private val preferences = mockk<AppPreferences> { coEvery { showNotifications() } answers { turnedOn } }
    private val notifications = mockk<NotificationService>(relaxed = true)
    private val scheduler = mockk<TransactionReminderScheduler>(relaxed = true)
    private val opens = mockk<Intent>()

    @Before
    fun setUp() {
        mockkStatic(PendingIntent::class)
        every { PendingIntent.getActivity(any(), any(), any(), any()) } returns mockk()
    }

    @After
    fun tearDown() = unmockkStatic(PendingIntent::class)

    private suspend fun runAt(now: String) {
        TransactionReminderWorker(
            appContext = mockk(relaxed = true),
            params = mockk(relaxed = true),
            transactionDao = transactionDao,
            notificationService = notifications,
            appPreferences = preferences,
            appStarter = mockk<AppStarter> { every { openIntent() } returns opens },
            scheduler = scheduler,
            timeProvider = FixedTimeProvider(LocalDateTime.parse(now)),
            timeConverter = TestTimeConverter(),
        ).doWork()
    }

    private fun reminds(times: Int) = verify(exactly = times) { notifications.showNotification(any(), any()) }

    @Test
    fun `an evening without a transaction brings the reminder, and each evening sets the next one`() = runTest {
        // given: yesterday's last one, tomorrow's first one, and one planned for today, not paid yet
        transactionDao.save(expense("2026-11-09T23:59:00Z"))
        transactionDao.save(expense("2026-11-11T00:00:00Z"))
        transactionDao.save(expense(null).copy(dueDate = Instant.parse("2026-11-10T10:00:00Z")))

        // when: on time, then a day later, half an hour late
        runAt("2026-11-10T20:00:00")
        runAt("2026-11-12T20:30:00")

        // then
        reminds(times = 2)
        verify(exactly = 2) { scheduler.scheduleReminder() }
    }

    @Test
    fun `a tap on the reminder opens Nivy as its icon does, where it was left`() = runTest {
        // when
        runAt("2026-11-10T20:00:00")

        // then
        verify(exactly = 1) { PendingIntent.getActivity(any(), any(), opens, any()) }
    }

    @Test
    fun `a day with a transaction has no reminder`() = runTest {
        // given
        transactionDao.save(expense("2026-11-10T08:00:00Z"))

        // when
        runAt("2026-11-10T20:00:00")

        // then
        reminds(times = 0)
        verify { scheduler.scheduleReminder() }
    }

    @Test
    fun `one paid with a card counts on the day it was made, whenever the card charges it`() = runTest {
        // given
        transactionDao.save(expense("2026-12-15T09:00:00Z", made = "2026-11-10T09:00:00Z"))

        // when
        runAt("2026-11-10T20:00:00")

        // then
        reminds(times = 0)
    }

    @Test
    fun `run after midnight or by day, it waits for the evening`() = runTest {
        // when: a phone asleep at 8 PM, and one turned on the next morning
        runAt("2026-11-11T00:30:00")
        runAt("2026-11-11T09:00:00")

        // then
        reminds(times = 0)
        verify(exactly = 2) { scheduler.scheduleReminder() }
    }

    @Test
    fun `turned off, it says nothing and still sets the next one, for when it's on again`() = runTest {
        // given
        turnedOn = false

        // when
        runAt("2026-11-10T20:00:00")

        // then
        reminds(times = 0)
        verify { scheduler.scheduleReminder() }
    }

    private fun expense(dateTime: String?, made: String? = null) = TransactionEntity(
        accountId = UUID.randomUUID(),
        type = TransactionType.EXPENSE,
        amount = 10.0,
        dateTime = dateTime?.let(Instant::parse),
        purchaseDateTime = made?.let(Instant::parse),
    )
}
