package com.nivy.navigation

import androidx.compose.runtime.snapshots.Snapshot
import com.nivy.base.model.TransactionType
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class NavigationTest {
    private val navigation = Navigation().apply { navigateTo(MainScreen) }

    @Test
    fun `the first screen just shows`() {
        Navigation().apply { navigateTo(MainScreen) }.animation shouldBe null
    }

    @Test
    fun `a screen opening rises over the one it covers`() {
        navigation.navigateTo(Transaction)

        navigation.animation shouldBe ScreenAnimation.Opening
    }

    @Test
    fun `going back, the screen sinks off the one it uncovers`() {
        navigation.navigateTo(Account)
        navigation.navigateTo(Transaction)

        navigation.back()
        navigation.animation shouldBe ScreenAnimation.Closing
        navigation.back()
        navigation.animation shouldBe ScreenAnimation.Closing
    }

    @Test
    fun `a screen of the same kind changes instantly, both ways`() {
        navigation.navigateTo(Account)

        navigation.navigateTo(Account.copy(accountId = UUID.randomUUID()))
        navigation.animation shouldBe null

        navigation.back()
        navigation.animation shouldBe null
    }

    @Test
    fun `a page with nothing to show goes back once it's the one shown`() = runTest(UnconfinedTestDispatcher()) {
        navigation.navigateTo(Account)
        navigation.navigateTo(Transaction)

        // given: the account's page, only shown behind the transaction's while Back is held
        val leaving = launch { navigation.backFrom(Account) }
        navigation.currentScreen shouldBe Transaction

        // when
        navigation.back()
        Snapshot.sendApplyNotifications()

        // then
        leaving.join()
        navigation.currentScreen shouldBe MainScreen
    }

    @Test
    fun `back or to the main page, it goes back to a page there is`() {
        navigation.navigateTo(Account)
        navigation.navigateTo(Transaction)

        navigation.backOrMain()

        navigation.currentScreen shouldBe Account
        navigation.back()
        navigation.currentScreen shouldBe MainScreen
    }

    @Test
    fun `back or to the main page, with nothing to go back to, it's the main page alone`() {
        // given: an editor a widget opened
        val navigation = Navigation().apply { navigateTo(Transaction) }

        navigation.backOrMain()

        navigation.currentScreen shouldBe MainScreen
        navigation.back() shouldBe false
    }

    @Test
    fun `a screen is open until it's left, covered or not`() {
        navigation.isOpen(Account) shouldBe false

        navigation.navigateTo(Account)
        navigation.isOpen(Account) shouldBe true
        navigation.navigateTo(Transaction)
        navigation.isOpen(Account) shouldBe true

        navigation.back()
        navigation.isOpen(Account) shouldBe true
        navigation.back()
        navigation.isOpen(Account) shouldBe false
    }

    @Test
    fun `after a reset, the next screen just shows`() {
        navigation.navigateTo(Transaction)
        navigation.resetBackStack()

        navigation.navigateTo(MainScreen)

        navigation.animation shouldBe null
    }

    private companion object {
        val Transaction = EditTransactionScreen(initialTransactionId = null, type = TransactionType.EXPENSE)
        val Account = TransactionsScreen(accountId = UUID.randomUUID())
    }
}
