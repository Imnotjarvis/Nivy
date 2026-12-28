package com.nivy.widget.balance

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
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
            theme = Theme.DARK,
            palette = ColorPalette.PINK,
            minimalColors = true,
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
    fun `a widget kept before the cash flow showed hides its sign by the groups it hides`() {
        val signHides = mapOf(
            emptySet<AmountGroup>() to false,
            setOf(AmountGroup.BALANCES) to false,
            setOf(AmountGroup.INCOME) to true,
            setOf(AmountGroup.BALANCES, AmountGroup.SPENDING) to true,
            AmountGroup.All to false,
        )
        for ((hidden, hides) in signHides) {
            withClue("amounts hidden: $hidden") {
                // given: drawn before the app was updated, and not since
                val kept = mutablePreferencesOf().apply {
                    store(UsualMonth.copy(hidden = hidden))
                    remove(booleanPreferencesKey(PrefsKey.HIDES_FLOW_SIGN))
                }

                // then
                kept.shown().hidesFlowSign shouldBe hides
            }
        }
    }

    @Test
    fun `a widget kept in Black, the second dark theme there was, is drawn in Dark`() {
        // given: drawn before the app was updated, and not since
        val kept = mutablePreferencesOf(stringPreferencesKey(PrefsKey.THEME) to "AMOLED_DARK")

        // then
        kept.shown().theme shouldBe Theme.DARK
    }

    @Test
    fun `a widget kept in Sunset, which came down to its accent, is drawn in Pink`() {
        // given: drawn before the app was updated, and not since
        val kept = mutablePreferencesOf(stringPreferencesKey(PrefsKey.PALETTE) to "SUNSET")

        // then
        kept.shown().palette shouldBe ColorPalette.PINK
    }

    @Test
    fun `a widget kept with its balance or its income hidden hides every amount until it's read again`() {
        for (balance in listOf(false, true)) {
            for (income in listOf(false, true)) {
                withClue("balance hidden: $balance, income hidden: $income") {
                    // given: drawn before the app was updated, and not since
                    val kept = mutablePreferencesOf(HideBalance to balance, HideIncome to income)

                    // then
                    kept.shown().hidden shouldBe if (balance || income) AmountGroup.All else emptySet()
                }
            }
        }
        mutablePreferencesOf(HideIncome to true).shown().hidden shouldBe AmountGroup.All
    }

    @Test
    fun `a widget kept before there was a choice of what to hide hides every amount or none until it's read again`() {
        // given: drawn before the app was updated, and not since; Hide balance and Hide income count no more
        val hiding = mutablePreferencesOf(HideAmounts to true, HideBalance to false)
        val showing = mutablePreferencesOf(HideAmounts to false, HideBalance to true)

        // then
        hiding.shown().hidden shouldBe AmountGroup.All
        showing.shown().hidden shouldBe emptySet()
    }

    @Test
    fun `once the worker has read Hide amounts, what the widget kept before it no longer counts`() {
        for (hidden in listOf(emptySet(), setOf(AmountGroup.SPENDING), AmountGroup.All)) {
            withClue("amounts hidden: $hidden") {
                // given: the other way round before the app was updated
                val before = hidden.isEmpty()
                val kept = mutablePreferencesOf(
                    HideAmounts to before,
                    HideBalance to before,
                    HideIncome to before,
                )

                // when
                kept.store(kept.shown().copy(hidden = hidden))

                // then
                kept.shown().hidden shouldBe hidden
            }
        }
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
    fun `a widget kept without a number format, or in one there isn't, writes numbers like the phone`() {
        // given: drawn before the app was updated, and not since; or by a later version of the app
        val before = mutablePreferencesOf(stringPreferencesKey(PrefsKey.CURRENCY) to "EUR")
        val unknown = mutablePreferencesOf(NumberFormat to "SPACE")

        // then
        before.shown().numberFormat shouldBe NumberDisplayFormat.PHONE
        unknown.shown().numberFormat shouldBe NumberDisplayFormat.PHONE
    }

    @Test
    fun `until the worker has kept anything, the widget follows the phone in Nivy's colors and hides nothing`() {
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
            theme = Theme.AUTO,
            palette = ColorPalette.NIVY,
            minimalColors = false,
        )
    }

    private companion object {
        // By the names on phones, which an update must still find.
        val HideAmounts = booleanPreferencesKey("hideAmounts")
        val HideBalance = booleanPreferencesKey("hideBalance")
        val HideIncome = booleanPreferencesKey("hideIncome")
        val NumberFormat = stringPreferencesKey("numberFormat")
    }
}
