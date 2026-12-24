package com.nivy.data.repository

import com.nivy.base.TestDispatchersProvider
import com.nivy.data.db.dao.fake.FakePaymentNotificationDao
import com.nivy.data.db.dao.fake.FakePaymentSourceDao
import com.nivy.data.db.entity.PaymentNotificationEntity
import com.nivy.data.db.entity.PaymentSourceEntity
import io.kotest.matchers.collections.shouldBeEmpty
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

class PaymentNotificationRepositoryTest {

    private val notificationDao = FakePaymentNotificationDao()
    private val sourceDao = FakePaymentSourceDao()
    private val repository = PaymentNotificationRepository(
        paymentNotificationDao = notificationDao,
        writePaymentNotificationDao = notificationDao,
        paymentSourceDao = sourceDao,
        writePaymentSourceDao = sourceDao,
        dispatchersProvider = TestDispatchersProvider,
    )

    @Test
    fun `deleting everything leaves neither a payment read nor an app chosen`() = runTest {
        // given
        repository.saveSource(
            PaymentSourceEntity(PaymentSourceEntity.App, "com.example.bank", "Bank", accountId = UUID.randomUUID())
        )
        repository.save(
            PaymentNotificationEntity(
                id = UUID.randomUUID(),
                packageName = "com.example.bank",
                appName = "Bank",
                postTime = Instant.parse("2026-12-24T20:41:00Z"),
                keyMark = 7,
                textMark = 65_535,
                outcome = "Added",
                why = null,
                way = "Spent",
                cents = 1_250,
                currency = "EUR",
                counterpartCents = null,
                counterpartCurrency = null,
                merchant = "Bakery",
                card = null,
                transactionId = UUID.randomUUID(),
                about = null,
                guessedAccount = null,
            )
        )

        // when
        repository.deleteAll()

        // then
        repository.findSince(Instant.EPOCH).shouldBeEmpty()
        repository.findSources().shouldBeEmpty()
    }
}
