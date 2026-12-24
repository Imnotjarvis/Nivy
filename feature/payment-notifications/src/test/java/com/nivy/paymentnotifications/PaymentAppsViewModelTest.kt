package com.nivy.paymentnotifications

import android.database.sqlite.SQLiteException
import com.nivy.base.SaveHaptics
import com.nivy.base.Toaster
import com.nivy.domain.UserWrites
import com.nivy.domain.notification.PaymentNotificationActions
import com.nivy.domain.notification.PaymentSource
import com.nivy.domain.notification.PaymentSourcesUseCase
import com.nivy.navigation.Navigation
import com.nivy.navigation.PaymentAppsScreen
import com.nivy.navigation.PaymentNotificationsScreen
import com.nivy.navigation.SettingsScreen
import com.nivy.paymentnotifications.PaymentAppsEvent.Choose
import com.nivy.paymentnotifications.PaymentAppsEvent.Save
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** Which apps are offered and ticked, and what saving them does. */
@OptIn(ExperimentalCoroutinesApi::class)
class PaymentAppsViewModelTest {
    private val clock = PhoneApp("com.android.clock", "Clock")
    private val edenred = PhoneApp("com.edenred", "edenred")
    private val payPal = PhoneApp("com.paypal.android.p2pmobile", "PayPal")
    private val wallet = PhoneApp("com.google.android.apps.walletnfcrel", "Google Wallet")
    private val phoneApps = listOf(clock, edenred, wallet, payPal)

    private var sources = emptyList<PaymentSource>()
    private val actions = mockk<PaymentNotificationActions>(relaxUnitFun = true)
    private val toaster = mockk<Toaster>(relaxed = true)
    private val haptics = mockk<SaveHaptics>(relaxed = true)
    private val nav = Navigation().apply {
        navigateTo(SettingsScreen)
        navigateTo(PaymentNotificationsScreen)
        navigateTo(PaymentAppsScreen)
    }
    private lateinit var viewModel: PaymentAppsViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = PaymentAppsViewModel(
            phoneApps = object : PhoneApps {
                override suspend fun all() = phoneApps
            },
            paymentSourcesUseCase = mockk<PaymentSourcesUseCase> { coEvery { load() } answers { sources } },
            paymentNotificationActions = actions,
            userWrites = UserWrites(toaster, haptics),
            nav = nav,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `at first the known banks and wallets on the phone are listed, and none is ticked`() = page {
        listed shouldBe listOf(wallet, payPal)
        all shouldBe phoneApps
        chosen shouldBe emptySet()
        changing shouldBe false
    }

    @Test
    fun `those chosen before are listed and ticked, a wallet of two cards once, one off the phone too`() {
        sources = listOf(
            PaymentSource(wallet.packageName, "Wallet", card = "0932", paidFrom = null),
            PaymentSource(wallet.packageName, "Wallet", card = "4417", paidFrom = null),
            PaymentSource("com.gone", "Gone Bank", card = null, paidFrom = null),
        )

        page {
            listed shouldBe listOf(PhoneApp("com.gone", "Gone Bank"), wallet, payPal)
            chosen shouldBe setOf(wallet.packageName, "com.gone")
            changing shouldBe true
        }
    }

    @Test
    fun `another app joins the list where its name goes, and stays there unticked`() {
        page(Choose(edenred.packageName, chosen = true)) {
            listed shouldBe listOf(edenred, wallet, payPal)
            chosen shouldBe setOf(edenred.packageName)
        }

        page(Choose(edenred.packageName, chosen = false)) {
            listed shouldBe listOf(edenred, wallet, payPal)
            chosen shouldBe emptySet()
        }
    }

    @Test
    fun `the first apps saved are read from then on, and it goes back`() {
        page(Choose(wallet.packageName, chosen = true), Choose(edenred.packageName, chosen = true), Save) {}

        coVerifyOrder {
            actions.choose(mapOf(wallet.packageName to "Google Wallet", edenred.packageName to "edenred"))
            actions.turnOn()
        }
        verify(exactly = 1) { haptics.ended(saved = true) }
        nav.currentScreen shouldBe PaymentNotificationsScreen
    }

    @Test
    fun `changed later, it stays on or off as it was`() {
        sources = listOf(PaymentSource(wallet.packageName, wallet.name, card = null, paidFrom = null))

        page(Choose(payPal.packageName, chosen = true), Choose(wallet.packageName, chosen = false), Save) {}

        coVerify(exactly = 1) { actions.choose(mapOf(payPal.packageName to "PayPal")) }
        coVerify(exactly = 0) { actions.turnOn() }
        nav.currentScreen shouldBe PaymentNotificationsScreen
    }

    @Test
    fun `without any app there's nothing to save`() {
        page(Save) {}

        coVerify { actions wasNot Called }
        nav.currentScreen shouldBe PaymentAppsScreen
    }

    @Test
    fun `tapped twice, it's saved once and goes back once`() {
        val written = CompletableDeferred<Unit>()
        coEvery { actions.choose(any()) } coAnswers { written.await() }

        // when
        runComposeTest(
            present = { viewModel.uiState() },
            actions = {
                listOf(Choose(wallet.packageName, chosen = true), Save, Save).forEach(viewModel::onEvent)
                written.complete(Unit)
            },
        ) {}

        // then
        coVerify(exactly = 1) { actions.choose(any()) }
        nav.currentScreen shouldBe PaymentNotificationsScreen
    }

    @Test
    fun `one the database can't take says so and stays, to be saved again`() {
        coEvery { actions.choose(any()) } throws SQLiteException("database or disk is full")
        page(Choose(wallet.packageName, chosen = true), Save) { chosen shouldBe setOf(wallet.packageName) }

        coVerify(exactly = 1) { toaster.show(R.string.msg_change_not_saved, any()) }
        verify(exactly = 1) { haptics.ended(saved = false) }
        coVerify(exactly = 0) { actions.turnOn() }
        nav.currentScreen shouldBe PaymentAppsScreen

        // when
        coEvery { actions.choose(any()) } just Runs
        page(Save) {}

        // then
        coVerify(exactly = 1) { actions.turnOn() }
        nav.currentScreen shouldBe PaymentNotificationsScreen
    }

    private fun page(vararg events: PaymentAppsEvent, says: AppsPage.() -> Unit) =
        viewModel.runTest(events.toList()) { page.shouldNotBeNull().says() }
}
