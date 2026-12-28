package com.nivy.data.backup

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.ColorStrength
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** The settings a backup carries, so that a phone restored from one looks and counts as the last one did. */
class SettingsInBackupTest {
    private val here = AppPreferences(InMemoryPreferencesDataStore())

    @Test
    fun `a backup carries every setting`() = runTest {
        // given: what a backup carries elsewhere, and what the app keeps that isn't a setting. A new
        // setting goes in SettingsInBackup; anything else, in one of these.
        val elsewhere = setOf(
            "settings_theme",
            "settings_base_currency",
            "settings_buffer_amount",
            "buckets_salary",
            "buckets_set_aside_share",
            "buckets_salary_from_income",
            "buckets_carry_since",
        )
        val notSettings = setOf(
            "onboarding_completed",
            "last_selected_account_id",
            "exchange_rates_synced_for",
            "exchange_rates_synced_at",
            "consumer_price_index",
            "consumer_prices_tried_at",
        )
        // Reading payments from notifications is turned on on the phone that reads them, never by a file.
        val thisPhones = setOf("payments_from_notifications", "payments_heard_at")

        // when: every key the app declares
        val declared = AppPreferences::class.java.declaredFields
            .filter { it.type == Preferences.Key::class.java }
            .map { field -> (field.apply { isAccessible = true }.get(null) as Preferences.Key<*>).name }

        // then
        SettingsInBackup(here).current().keys shouldBe
            declared.toSet() - elsewhere - notSettings - thisPhones
    }

    @Test
    fun `every setting comes back as it was`() = runTest {
        // given
        here.changeEverySetting()

        // when
        val restored = AppPreferences(InMemoryPreferencesDataStore())
        SettingsInBackup(restored).restore(SettingsInBackup(here).current())

        // then
        restored.showNotifications() shouldBe false
        restored.tellPayments() shouldBe false
        restored.hideAmounts.first() shouldBe true
        restored.amountsToHide.first() shouldBe setOf(AmountGroup.BALANCES, AmountGroup.SPENDING)
        restored.transfersAsIncomeExpense() shouldBe true
        restored.minimalColors.first() shouldBe true
        restored.pieChartByAccount() shouldBe true
        restored.periodChartExpanded() shouldBe false
        restored.dateFormat.first() shouldBe DateDisplayFormat.ISO
        restored.numberFormat.first() shouldBe NumberDisplayFormat.POINT
        restored.colorPalette.first() shouldBe ColorPalette.OCEAN
        restored.colorStrength.first() shouldBe ColorStrength.STRONG
        restored.bottomBarStyle.first() shouldBe BottomBarStyle.CLASSIC
        restored.glass.first() shouldBe 60
        restored.startDayOfMonth() shouldBe 27
        restored.categorySortOrder(default = 0) shouldBe 2
        restored.cornerRadius.first() shouldBe 8
        restored.appLockDelay.first() shouldBe AppLockDelay.FIVE_MINUTES
        restored.declinedAutomaticPayments() shouldBe setOf("rent", "gym")
    }

    @Test
    fun `a setting the backup has at its default goes back to it`() = runTest {
        // given
        val defaults = SettingsInBackup(AppPreferences(InMemoryPreferencesDataStore())).current()
        here.changeEverySetting()
        here.setDeclinedAutomaticPayments(emptySet())

        // when
        SettingsInBackup(here).restore(defaults)

        // then
        SettingsInBackup(here).current() shouldBe defaults
        here.cornerRadius.first() shouldBe null
    }

    @Test
    fun `a value a setting can't have leaves it as it is`() = runTest {
        // given
        here.changeEverySetting()
        val before = SettingsInBackup(here).current()

        // when: a file made by hand, or by a version with more choices
        listOf("", "yes", "MAGENTA", "-1", "32", "1.5").forEach { value ->
            SettingsInBackup(here).restore(
                before.keys
                    .minus(listOf("declined_automatic_payments", "categorySortOrder", "corner_radius", "glass"))
                    .associateWith { value }
            )
        }
        listOf("", "round", "-1").forEach { SettingsInBackup(here).restore(mapOf("corner_radius" to it)) }
        listOf("", "clear", "-1", "101", "1.5").forEach { SettingsInBackup(here).restore(mapOf("glass" to it)) }

        // then
        SettingsInBackup(here).current() shouldBe before
    }

    @Test
    fun `a backup made with Sunset, which came down to its accent, brings Pink`() = runTest {
        SettingsInBackup(here).restore(mapOf("color_palette" to "SUNSET"))

        here.colorPalette.first() shouldBe ColorPalette.PINK
    }

    @Test
    fun `the lock is never taken from a backup, nor how long it waits while it's on`() = runTest {
        // given
        here.setAppLockEnabled(true)
        here.setAppLockDelay(AppLockDelay.IMMEDIATELY)

        // when
        SettingsInBackup(here).restore(mapOf("lock_app" to "false", "lock_delay" to "FIVE_MINUTES"))

        // then
        here.isAppLockEnabled() shouldBe true
        here.appLockDelay.first() shouldBe AppLockDelay.IMMEDIATELY
    }

    @Test
    fun `the payments taken back stay so, here and in the backup`() = runTest {
        // given
        here.setDeclinedAutomaticPayments(setOf("rent"))

        // when
        SettingsInBackup(here).restore(mapOf("declined_automatic_payments" to "gym,phone"))

        // then
        here.declinedAutomaticPayments() shouldBe setOf("rent", "gym", "phone")
    }

    @Test
    fun `a backup from before Hide amounts hides them when the balance or the income was hidden in it`() = runTest {
        listOf(
            mapOf("hide_current_balance" to "true", "hide_income" to "false") to true,
            mapOf("hide_current_balance" to "false", "hide_income" to "true") to true,
            mapOf("hide_current_balance" to "true", "hide_income" to "true") to true,
            mapOf("hide_current_balance" to "false", "hide_income" to "false") to false,
            mapOf("hide_current_balance" to "yes") to false,
            emptyMap<String, String>() to false,
        ).forEach { (inFile, hidden) ->
            // given
            val restored = AppPreferences(InMemoryPreferencesDataStore())

            // when
            SettingsInBackup(restored).restore(inFile)

            // then
            withClue(inFile) { restored.hideAmounts.first() shouldBe hidden }
        }
    }

    @Test
    fun `a backup from before Hide amounts never shows the amounts hidden here`() = runTest {
        // given
        here.setHideAmounts(true)

        // when
        SettingsInBackup(here).restore(mapOf("hide_current_balance" to "false", "hide_income" to "false"))

        // then
        here.hideAmounts.first() shouldBe true
    }

    @Test
    fun `a backup with Hide amounts goes by it alone`() = runTest {
        // given
        here.setHideAmounts(true)

        // when
        SettingsInBackup(here).restore(mapOf("hide_amounts" to "false", "hide_income" to "true"))

        // then
        here.hideAmounts.first() shouldBe false
    }

    @Test
    fun `a backup has Hide amounts, not the two settings it took the place of`() = runTest {
        // given: a phone that hid its balance before the update
        val before = InMemoryPreferencesDataStore()
        before.edit { it[booleanPreferencesKey("hide_current_balance")] = true }

        // when
        val backup = SettingsInBackup(AppPreferences(before)).current()

        // then
        backup["hide_amounts"] shouldBe "true"
        backup.keys.filter { it.startsWith("hide_") } shouldBe listOf("hide_amounts")
    }

    @Test
    fun `a backup has the amounts to hide by name, all of them until some are chosen`() = runTest {
        // given
        val written = SettingsInBackup(here)
        written.current()["amounts_to_hide"] shouldBe "BALANCES,INCOME,SPENDING"

        // when
        here.setAmountsToHide(setOf(AmountGroup.SPENDING, AmountGroup.INCOME))

        // then
        written.current()["amounts_to_hide"] shouldBe "INCOME,SPENDING"
    }

    @Test
    fun `the amounts to hide a backup has that this version knows are taken from it, and none leaves them`() = runTest {
        // given
        here.setAmountsToHide(setOf(AmountGroup.BALANCES))

        listOf(
            "" to setOf(AmountGroup.BALANCES),
            "SAVINGS" to setOf(AmountGroup.BALANCES),
            "INCOME,SAVINGS" to setOf(AmountGroup.INCOME),
        ).forEach { (inFile, hidden) ->
            // when
            SettingsInBackup(here).restore(mapOf("amounts_to_hide" to inFile))

            // then
            withClue(inFile) { here.amountsToHide.first() shouldBe hidden }
        }
    }

    @Test
    fun `a backup from before the choice of what to hide leaves the one made here`() = runTest {
        // given
        here.setAmountsToHide(setOf(AmountGroup.INCOME))

        // when
        SettingsInBackup(here).restore(mapOf("hide_amounts" to "true"))

        // then
        here.hideAmounts.first() shouldBe true
        here.amountsToHide.first() shouldBe setOf(AmountGroup.INCOME)
    }

    private suspend fun AppPreferences.changeEverySetting() {
        setShowNotifications(false)
        setTellPayments(false)
        setHideAmounts(true)
        setAmountsToHide(setOf(AmountGroup.SPENDING, AmountGroup.BALANCES))
        setTransfersAsIncomeExpense(true)
        setMinimalColors(true)
        setPieChartByAccount(true)
        setPeriodChartExpanded(false)
        setDateFormat(DateDisplayFormat.ISO)
        setNumberFormat(NumberDisplayFormat.POINT)
        setColorPalette(ColorPalette.OCEAN)
        setColorStrength(ColorStrength.STRONG)
        setBottomBarStyle(BottomBarStyle.CLASSIC)
        setGlass(60)
        setStartDayOfMonth(27)
        setCategorySortOrder(2)
        setCornerRadius(8)
        setAppLockDelay(AppLockDelay.FIVE_MINUTES)
        setDeclinedAutomaticPayments(setOf("rent", "gym"))
    }
}
