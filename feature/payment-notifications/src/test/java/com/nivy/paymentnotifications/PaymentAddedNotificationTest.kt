package com.nivy.paymentnotifications

import com.nivy.base.model.AmountGroup
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.resource.AndroidResourceProvider
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.TransactionId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.domain.notification.KeptNotifications
import com.nivy.domain.notification.Outcome
import com.nivy.domain.notification.PaymentAdded
import com.nivy.domain.notification.PaymentNotificationActions
import com.nivy.ui.testing.measuringPaparazzi
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class PaymentAddedNotificationTest {
    // For the app's words.
    @get:Rule
    val paparazzi = measuringPaparazzi {}

    private val hidden = MutableStateFlow(false)
    private val toHide = MutableStateFlow(AmountGroup.All)
    private val locked = MutableStateFlow(false)
    private var format = NumberDisplayFormat.POINT
    private val phone = FakePaymentsOnPhone()
    private val actions = mockk<PaymentNotificationActions>(relaxed = true)
    private val kept = mockk<KeptNotifications>()
    private val preferences = mockk<AppPreferences> {
        every { hideAmounts } returns hidden
        every { amountsToHide } returns toHide
        every { appLockEnabled } returns locked
        every { numberFormat } answers { flowOf(format) }
    }
    private val notification by lazy {
        PaymentAddedNotification(
            phone = phone,
            actions = actions,
            keptNotifications = kept,
            appPreferences = preferences,
            resourceProvider = AndroidResourceProvider(paparazzi.context),
            appScope = CoroutineScope(Dispatchers.Unconfined),
        )
    }

    // ---- What it says

    @Test
    fun `it says what was paid where, and from which account`() = runTest {
        // when
        notification.tell(Payment)
        notification.tell(Payment.copy(id = Second, shop = null))

        // then
        phone.payments[First] shouldBe "1,234.50\u00A0EUR at Esselunga\nAdded to Intesa Sanpaolo"
        phone.payments[Second] shouldBe "1,234.50\u00A0EUR\nAdded to Intesa Sanpaolo"
    }

    @Test
    fun `while amounts are hidden, it has none`() = runTest {
        // given
        hidden.value = true

        // when
        notification.tell(Payment)
        notification.tell(Payment.copy(id = Second, shop = null))

        // then
        phone.payments[First] shouldBe "Payment at Esselunga\nAdded to Intesa Sanpaolo"
        phone.payments[Second] shouldBe "Payment added\nAdded to Intesa Sanpaolo"
    }

    @Test
    fun `it has its amount while only balances and income are hidden, and none while spending is`() = runTest {
        // given
        hidden.value = true
        toHide.value = setOf(AmountGroup.BALANCES, AmountGroup.INCOME)

        // when
        notification.tell(Payment)

        // then
        phone.payments[First] shouldBe "1,234.50\u00A0EUR at Esselunga\nAdded to Intesa Sanpaolo"

        // given
        toHide.value = setOf(AmountGroup.SPENDING)

        // when
        notification.tell(Payment)

        // then
        phone.payments[First] shouldBe "Payment at Esselunga\nAdded to Intesa Sanpaolo"
    }

    @Test
    fun `with the app's lock on, it has none either`() = runTest {
        // given
        locked.value = true

        // when
        notification.tell(Payment)

        // then
        phone.payments[First] shouldBe "Payment at Esselunga\nAdded to Intesa Sanpaolo"
    }

    @Test
    fun `it writes numbers as the settings say, whatever the app's screens have set`() = runTest {
        // given
        format = NumberDisplayFormat.COMMA

        // when
        notification.tell(Payment)

        // then
        phone.payments[First] shouldBe "1.234,50\u00A0EUR at Esselunga\nAdded to Intesa Sanpaolo"
    }

    // ---- When it changes, and when it goes

    @Test
    fun `one told before is told again only while its notification is there`() = runTest {
        // given
        notification.tell(Payment.copy(shop = null))
        val named = Payment.copy(isNew = false)

        // when
        notification.tell(named)

        // then
        phone.payments[First] shouldBe "1,234.50\u00A0EUR at Esselunga\nAdded to Intesa Sanpaolo"

        // when: swiped away
        phone.takeAway(First)
        notification.tell(named)

        // then
        phone.payments.shouldBeEmpty()
    }

    @Test
    fun `once amounts are hidden or the lock is on, those there go, and their payments stay`() = runTest {
        // given
        backgroundScope.launch { notification.takeAwayOnceHidden() }
        runCurrent()
        notification.tell(Payment)
        notification.tell(Payment.copy(id = Second))

        // when
        hidden.value = true
        runCurrent()

        // then
        phone.payments.shouldBeEmpty()

        // when
        hidden.value = false
        runCurrent()
        notification.tell(Payment)
        locked.value = true
        runCurrent()

        // then
        phone.payments.shouldBeEmpty()
        coVerify(exactly = 0) { actions.undo(any()) }
    }

    @Test
    fun `those there stay as balances or income are hidden, and go once spending is too`() = runTest {
        // given
        toHide.value = setOf(AmountGroup.BALANCES)
        backgroundScope.launch { notification.takeAwayOnceHidden() }
        runCurrent()
        notification.tell(Payment)

        // when
        hidden.value = true
        runCurrent()
        toHide.value = setOf(AmountGroup.BALANCES, AmountGroup.INCOME)
        runCurrent()

        // then
        phone.shown() shouldContainExactly setOf(First)

        // when
        toHide.value = AmountGroup.All
        runCurrent()

        // then
        phone.payments.shouldBeEmpty()
    }

    @Test
    fun `one without an amount stays as Nivy opens, with both settings on, and with both off`() = runTest {
        // given
        locked.value = true
        notification.tell(Payment)

        // when
        backgroundScope.launch { notification.takeAwayOnceHidden() }
        runCurrent()
        hidden.value = true
        runCurrent()
        locked.value = false
        runCurrent()
        hidden.value = false
        runCurrent()

        // then
        phone.shown() shouldContainExactly setOf(First)
    }

    @Test
    fun `Undo takes the payment back, its notification away, and the widget is drawn again`() = runTest {
        // given
        notification.tell(Payment)
        notification.tell(Payment.copy(id = Second))

        // when
        notification.undo(First)

        // then
        coVerify(exactly = 1) { actions.undo(First) }
        phone.shown() shouldContainExactly setOf(Second)
        phone.widgetDrawn shouldBe 1
    }

    @Test
    fun `an Undo that fails leaves the notification, to be tapped again`() = runTest {
        // given
        notification.tell(Payment)
        coEvery { actions.undo(First) } throws IllegalStateException("Full")

        // when
        shouldThrow<IllegalStateException> { notification.undo(First) }

        // then
        phone.shown() shouldContainExactly setOf(First)
    }

    @Test
    fun `once the app is left, the payments undone there or gone have no notification`() = runTest {
        // given
        val undone = UUID.randomUUID()
        val gone = UUID.randomUUID()
        listOf(First, undone, gone).forEach { notification.tell(Payment.copy(id = it)) }
        coEvery { kept.findById(First) } returns mockk { every { outcome } returns Outcome.Added }
        coEvery { kept.findById(undone) } returns mockk { every { outcome } returns Outcome.Undone }
        coEvery { kept.findById(gone) } returns null

        // when
        notification.takeAwayUndone()

        // then
        phone.shown() shouldContainExactly setOf(First)
    }

    private companion object {
        val First: UUID = UUID.randomUUID()
        val Second: UUID = UUID.randomUUID()
        val Payment = PaymentAdded(
            id = First,
            transactionId = TransactionId(UUID.randomUUID()),
            amount = PositiveValue(PositiveDouble.unsafe(1_234.5), AssetCode.unsafe("EUR")),
            shop = "Esselunga",
            paidFrom = "Intesa Sanpaolo",
        )
    }
}
