package com.nivy.data.backup

import com.nivy.base.model.AmountGroup
import com.nivy.base.model.ColorPalette
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.HideAmountsNamesBefore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlin.enums.enumEntries

/**
 * The settings a backup carries as text, under the names the app keeps them under. Restored, they
 * replace the current ones; one that the file doesn't mention, or with a value it can't have, stays
 * as it is. The theme and the base currency come in [SettingsBackup] instead, as older versions
 * read them, and [BackupDataUseCase] brings the buckets.
 */
internal class SettingsInBackup(private val preferences: AppPreferences) {
    private val settings = with(preferences) {
        listOf(
            flag("show_notifications", ::showNotifications, ::setShowNotifications),
            // Whether payments are read from notifications is never in a backup: only a person turns it on.
            flag("tell_payments", ::tellPayments, ::setTellPayments),
            flag(HideAmounts, { hideAmounts.first() }, ::setHideAmounts),
            Setting("amounts_to_hide", { amountsToHide.first().sorted().joinToString(",") { it.name } }) { text ->
                AmountGroup.stored(text.split(','))?.let { setAmountsToHide(it) }
            },
            flag("transfers_as_inc_exp", ::transfersAsIncomeExpense, ::setTransfersAsIncomeExpense),
            flag("minimal_colors", { minimalColors.first() }, ::setMinimalColors),
            flag("pie_chart_by_account", ::pieChartByAccount, ::setPieChartByAccount),
            flag("period_chart_expanded", ::periodChartExpanded, ::setPeriodChartExpanded),
            choice("date_format", dateFormat, set = ::setDateFormat),
            choice("number_format", numberFormat, set = ::setNumberFormat),
            choice("color_palette", colorPalette, ColorPalette::stored, ::setColorPalette),
            choice("color_strength", colorStrength, set = ::setColorStrength),
            choice("bottom_bar_style", bottomBarStyle, set = ::setBottomBarStyle),
            number("glass", 0..AppPreferences.MaxGlassPercent, { glass.first() }, ::setGlass),
            number("start_date_of_month", 1..LastStartDay, ::startDayOfMonth, ::setStartDayOfMonth),
            number("categorySortOrder", 0..Int.MAX_VALUE, { categorySortOrder(default = 0) }, ::setCategorySortOrder),
            Setting("corner_radius", { cornerRadius.first()?.toString() ?: LikeThePhone }) { text ->
                val radius = text.toIntOrNull()?.takeIf { it >= 0 }
                if (radius != null || text == LikeThePhone) setCornerRadius(radius)
            },
            // The lock is never taken from a file: a backup made by someone else must not switch it
            // off, nor make it wait longer.
            Setting("lock_app", { isAppLockEnabled().toString() }) {},
            choice("lock_delay", appLockDelay) { if (!isAppLockEnabled()) setAppLockDelay(it) },
            // Added to the ones taken back here, as a backup's payments are to the ones here.
            Setting("declined_automatic_payments", { declinedAutomaticPayments().joinToString(",") }) { text ->
                setDeclinedAutomaticPayments(declinedAutomaticPayments() + text.split(',').filter { it.isNotEmpty() })
            },
        )
    }

    suspend fun current(): Map<String, String> = settings.associate { it.name to it.current() }

    suspend fun restore(backedUp: Map<String, String>) {
        settings.forEach { setting -> backedUp[setting.name]?.let { setting.restore(it) } }
        // A backup made before Hide amounts has the two settings it took the place of. One that was
        // on hides the amounts here too; one that was off doesn't show the ones hidden here.
        if (HideAmounts !in backedUp && HideAmountsNamesBefore.any { backedUp[it] == "true" }) {
            preferences.setHideAmounts(true)
        }
    }

    private class Setting(
        val name: String,
        val current: suspend () -> String,
        val restore: suspend (String) -> Unit,
    )

    private fun flag(name: String, current: suspend () -> Boolean, set: suspend (Boolean) -> Unit) =
        Setting(name, { current().toString() }) { text -> text.toBooleanStrictOrNull()?.let { set(it) } }

    private fun number(name: String, range: IntRange, current: suspend () -> Int, set: suspend (Int) -> Unit) =
        Setting(name, { current().toString() }) { text -> text.toIntOrNull()?.takeIf { it in range }?.let { set(it) } }

    private inline fun <reified T : Enum<T>> choice(
        name: String,
        current: Flow<T>,
        noinline stored: (String) -> T? = { text -> enumEntries<T>().find { it.name == text } },
        noinline set: suspend (T) -> Unit,
    ) = Setting(name, { current.first().name }) { text -> stored(text)?.let { set(it) } }

    private companion object {
        const val HideAmounts = "hide_amounts"

        const val LastStartDay = 31

        // What the corner radius is until one is chosen.
        const val LikeThePhone = "phone"
    }
}
