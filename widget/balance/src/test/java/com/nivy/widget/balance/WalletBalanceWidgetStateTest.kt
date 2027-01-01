package com.nivy.widget.balance

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.domain.usecase.split.LeftADay
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.Test

class WalletBalanceWidgetStateTest {
    @Test
    fun `the widget draws all the worker kept, its settings with its numbers`() {
        // given
        val shown = WalletBalanceWidgetNumbers.Shown(
            appLocked = true,
            currency = "EUR",
            balance = 2_419.5,
            income = 2_500.0,
            expense = 80.5,
            period = "Nov 15 - Dec 14",
            inMonth = "since Nov 15",
            inMonthShort = "since Nov 15",
            leftADay = LeftADay(amount = -3.5, lastDay = true),
            hidden = setOf(AmountGroup.BALANCES, AmountGroup.INCOME),
            hidesFlowSign = true,
            numberFormat = NumberDisplayFormat.COMMA,
        )

        // when
        val kept = mutablePreferencesOf().apply { store(shown) }

        // then
        kept.shown() shouldBe shown
    }

    @Test
    fun `nothing left a day stays from before once the worker reads none, as when the salary is taken away`() {
        // given
        val kept = mutablePreferencesOf().apply { store(UsualMonth) }
        kept.shown().leftADay shouldBe LeftADay(amount = 34.72, lastDay = false)

        // when
        kept.store(UsualMonth.copy(leftADay = null))

        // then
        kept.shown().leftADay shouldBe null
    }

    @Test
    fun `a value the widget was kept without, as one an update adds, is its default until it's read again`() {
        // given: drawn before the app was updated, and not since
        val kept = keptAs("""{"appLocked":false,"balance":4812.35,"hidden":["BALANCES"],"hidesFlowSign":false}""")

        // then
        kept.shown() shouldBe WalletBalanceWidgetNumbers.Shown(balance = 4_812.35, hidden = setOf(AmountGroup.BALANCES))
    }

    @Test
    fun `kept without whether amounts are hidden or the app locked, no amount that was kept is drawn`() {
        val hides = listOf(""""appLocked":false""", """"hidden":[]""", """"hidesFlowSign":false""")
        keptAs("""{"balance":4812.35,${hides.joinToString()}}""").shown().balance shouldBe 4_812.35
        for (missing in hides) {
            withClue("without $missing") {
                keptAs("""{"balance":4812.35,${(hides - missing).joinToString()}}""").shown() shouldBe Untold
            }
        }
        // Nor with a group of amounts this version doesn't know, or cut short.
        keptAs("""{"balance":4812.35,"appLocked":false,"hidden":["LOANS"],"hidesFlowSign":false}""").shown() shouldBe
            Untold
        keptAs("""{"appLocked":false,"hidden":[],"hidesFlowSign":false,"balance":48""").shown() shouldBe Untold
    }

    @Test
    fun `kept by a version that had a key for each value, no amount is drawn until it's read again, and the keys go`() {
        // given: drawn before the app was updated, with its amounts hidden, and not since
        val kept = mutablePreferencesOf(
            doublePreferencesKey("balance_v2") to 4_812.35,
            stringPreferencesKey("currency") to "EUR",
            stringSetPreferencesKey("hiddenAmounts") to setOf("BALANCES", "INCOME", "SPENDING"),
            booleanPreferencesKey("appLocked") to true,
            floatPreferencesKey("cornerRadius") to 28f,
        )

        // then
        kept.shown() shouldBe Untold

        // when
        val shown = UsualMonth.copy(hidden = AmountGroup.All)
        kept.store(shown)

        // then
        kept.shown() shouldBe shown
        kept.asMap().keys shouldBe setOf(ShownKey)
    }

    @Test
    fun `the widget draws in each number format the worker kept`() {
        for (format in NumberDisplayFormat.entries) {
            withClue(format) {
                // given
                val kept = mutablePreferencesOf()

                // when
                kept.store(kept.shown().copy(numberFormat = format))

                // then
                kept.shown().numberFormat shouldBe format
            }
        }
    }

    @Test
    fun `a widget kept in a number format there isn't any more writes numbers like the phone, the rest as it was`() {
        // given
        val hides = """"appLocked":false,"hidden":[],"hidesFlowSign":false"""
        val kept = keptAs("""{"balance":4812.35,"numberFormat":"SPACE",$hides}""")

        // then
        kept.shown() shouldBe WalletBalanceWidgetNumbers.Shown(balance = 4_812.35)
    }

    @Test
    fun `until the worker has kept anything, the widget has every amount at 0 and hides nothing`() {
        emptyPreferences().shown() shouldBe WalletBalanceWidgetNumbers.Shown(
            appLocked = false,
            currency = "USD",
            balance = 0.0,
            income = 0.0,
            expense = 0.0,
            period = "",
            inMonth = "",
            inMonthShort = "",
            leftADay = null,
            hidden = emptySet(),
            hidesFlowSign = false,
            numberFormat = NumberDisplayFormat.PHONE,
        )
    }

    private companion object {
        // What's drawn before the worker has read anything.
        val Untold = WalletBalanceWidgetNumbers.Shown()
    }
}
