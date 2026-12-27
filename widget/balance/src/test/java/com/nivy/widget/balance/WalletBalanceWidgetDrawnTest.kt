package com.nivy.widget.balance

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.domain.AppStarter
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/** The words the balance widget is drawn with from what the worker kept for it, in the widget's order. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
class WalletBalanceWidgetDrawnTest {
    // A launcher inflates the framework's views; RemoteViews refuse AppCompat's.
    @get:Rule
    val paparazzi = Paparazzi(appCompatEnabled = false)

    private val phoneLanguage = Locale.getDefault()

    @Before
    fun english() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun restore() {
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `the widget draws its three figures as the settings hide or show them`() {
        // given
        val kept = mutablePreferencesOf().apply { store(Shown) }

        // then
        wordsOf(kept) shouldBe listOf("-2,419.50", "EUR", "December", "2,500.00 EUR", "80.50 EUR")

        // when
        kept.store(Shown.copy(hidden = AmountGroup.All))

        // then
        wordsOf(kept) shouldBe Hidden
    }

    @Test
    fun `each figure hides with its own group of amounts, the others still showing`() {
        val balance = setOf(AmountGroup.BALANCES)
        val income = setOf(AmountGroup.INCOME)
        val spending = setOf(AmountGroup.SPENDING)
        val drawn = mapOf(
            balance to listOf("-****", "EUR", "December", "2,500.00 EUR", "80.50 EUR"),
            income to listOf("-2,419.50", "EUR", "December", "**** EUR", "80.50 EUR"),
            spending to listOf("-2,419.50", "EUR", "December", "2,500.00 EUR", "**** EUR"),
            balance + income to listOf("-****", "EUR", "December", "**** EUR", "80.50 EUR"),
        )
        for ((hidden, words) in drawn) {
            withClue(hidden) {
                wordsOf(mutablePreferencesOf().apply { store(Shown.copy(hidden = hidden)) }) shouldBe words
            }
        }
    }

    @Test
    fun `the widget draws its three figures in the number format the settings choose`() {
        // given
        val kept = mutablePreferencesOf().apply { store(Shown.copy(numberFormat = NumberDisplayFormat.COMMA)) }

        // then
        wordsOf(kept) shouldBe listOf("-2.419,50", "EUR", "December", "2.500,00 EUR", "80,50 EUR")
    }

    @Test
    fun `a widget kept with its amounts, only its balance or only its income hidden is drawn with no amount`() {
        listOf("hideAmounts", "hideBalance", "hideIncome").forEach { before ->
            // given: kept before the app was updated, so without which amounts are hidden
            val kept = mutablePreferencesOf().apply {
                store(Shown)
                remove(stringSetPreferencesKey(PrefsKey.HIDDEN_AMOUNTS))
                this[booleanPreferencesKey(before)] = true
            }

            // then
            wordsOf(kept) shouldBe Hidden
        }
    }

    private fun wordsOf(kept: Preferences): List<String> {
        val context = paparazzi.context
        val starter = mockk<AppStarter> {
            every { homeIntent() } returns Intent()
            every { addTransactionIntent(any()) } returns Intent()
        }
        val widget = WalletBalanceWidget(getAppStarter = { starter })
        val views = runBlocking {
            GlanceRemoteViews().compose(context, DpSize(320.dp, 200.dp), state = kept) { widget.Kept() }
        }.remoteViews
        return views.apply(context, FrameLayout(context)).words()
    }

    private fun View.words(): List<String> = when (this) {
        is TextView -> listOf(text.toString())
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).words() }
        else -> emptyList()
    }

    private companion object {
        val Shown = WalletBalanceWidgetNumbers.Shown(
            appLocked = false,
            currency = "EUR",
            balance = -2_419.5,
            income = 2_500.0,
            expense = 80.5,
            period = "December",
            hidden = emptySet(),
            numberFormat = NumberDisplayFormat.PHONE,
            theme = Theme.AUTO,
            palette = ColorPalette.NIVY,
            minimalColors = false,
        )
        val Hidden = listOf("-****", "EUR", "December", "**** EUR", "**** EUR")
    }
}
