package com.nivy.data.backup

import android.content.Context
import com.nivy.base.di.KotlinxSerializationModule
import com.nivy.data.db.dao.fake.FakeAccountDao
import com.nivy.data.db.dao.fake.FakePaymentSourceDao
import com.nivy.data.db.entity.AccountEntity
import com.nivy.data.db.entity.CreditCardEntity
import com.nivy.data.db.entity.PaymentSourceEntity
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** The apps and cards of the payments read from notifications, as a backup comes back, and what stays out of it. */
class BackupPaymentSourcesTest : BackupTestSetup {
    override val json = KotlinxSerializationModule.provideJson()
    override val context = mockk<Context>(relaxed = true)

    private val accounts = FakeAccountDao()
    private val sources = FakePaymentSourceDao()
    private val preferences = AppPreferences(InMemoryPreferencesDataStore())
    private val wallet = newBackupDataUseCase(
        accountDao = accounts,
        paymentSourceDao = sources,
        appPreferences = preferences,
    )

    @Test
    fun `an app whose account lands on the one of its name here pays from that one, with the backup's card`() =
        runTest {
            // given
            val here = account("Bank")
            accounts.save(here)
            val inBackup = account("Bank")
            val visa = CreditCardEntity(inBackup.id, "Visa", chargeDay = 5, null, null, id = UUID.randomUUID())
            val app = app("com.example.bank", inBackup).copy(creditCardId = visa.id)

            // when
            wallet.importJson(
                backup(accounts = listOf(inBackup), creditCards = listOf(visa), paymentSources = listOf(app))
            )

            // then
            sources.findAll() shouldBe listOf(app.copy(accountId = here.id))
        }

    @Test
    fun `one whose account is in neither the backup nor the app is left out`() = runTest {
        // given
        val here = account("Cash")
        accounts.save(here)
        val inBackup = account("Bank")
        val bank = app("com.example.bank", inBackup)
        val wallets = app("com.example.wallet", here)
        val deleted = app("com.example.old", account("Deleted before the backup"))

        // when
        wallet.importJson(
            backup(accounts = listOf(inBackup), paymentSources = listOf(bank, wallets, deleted))
        )

        // then
        sources.findAll() shouldContainExactlyInAnyOrder listOf(bank, wallets)
    }

    @Test
    fun `an app chosen here too takes the backup's account, and the others here stay`() = runTest {
        // given
        val here = account("Cash")
        accounts.save(here)
        val wallets = app("com.example.wallet", here)
        sources.saveMany(listOf(app("com.example.bank", here), wallets))
        val inBackup = account("Bank")
        val bank = app("com.example.bank", inBackup)

        // when
        wallet.importJson(backup(accounts = listOf(inBackup), paymentSources = listOf(bank)))

        // then
        sources.findAll() shouldContainExactlyInAnyOrder listOf(bank, wallets)
    }

    @Test
    fun `a backup doesn't say that payments are read, nor when the last one was heard`() = runTest {
        // given
        preferences.setPaymentsFromNotifications(true)
        preferences.setPaymentsHeardAt(Heard)

        // when
        val backup = wallet.generateJsonBackup()

        // then
        backup shouldNotContain "payments_from_notifications"
        backup shouldNotContain "payments_heard_at"
        backup shouldNotContain "${Heard.toEpochMilli()}"
    }

    @Test
    fun `no file turns on the reading of payments, nor says that one was heard`() = runTest {
        // when: a file made by hand
        wallet.importJson(
            """{"sharedPrefs": {"payments_from_notifications": "true", "payments_heard_at": "1798000000000"}}"""
        )

        // then
        preferences.paymentsFromNotifications.first() shouldBe false
        preferences.paymentsHeardAt() shouldBe null
    }

    private fun backup(
        accounts: List<AccountEntity>,
        paymentSources: List<PaymentSourceEntity>,
        creditCards: List<CreditCardEntity> = emptyList(),
    ): String = json.encodeToString(
        NivyCompleteData(accounts = accounts, creditCards = creditCards, paymentSources = paymentSources)
    )

    private fun account(name: String) = AccountEntity(name = name, currency = "EUR", color = 1)

    private fun app(packageName: String, account: AccountEntity) =
        PaymentSourceEntity(PaymentSourceEntity.App, packageName, name = "App", accountId = account.id)

    private companion object {
        val Heard: Instant = Instant.parse("2026-12-24T20:41:07.123Z")
    }
}
