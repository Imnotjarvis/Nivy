package com.nivy.widget.balance

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.domain.AppStarter
import com.nivy.domain.usecase.split.LeftADay
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking

/** A month in the middle of December, with money left, on a wallet in euros. */
internal val UsualMonth = WalletBalanceWidgetNumbers.Shown(
    appLocked = false,
    currency = "EUR",
    balance = 4_812.35,
    income = 2_400.0,
    expense = 1_187.65,
    period = "December",
    inMonth = "in December",
    inMonthShort = "in Dec",
    leftADay = LeftADay(amount = 34.72, lastDay = false),
    hidden = emptySet(),
    hidesFlowSign = false,
    numberFormat = NumberDisplayFormat.PHONE,
    theme = Theme.AUTO,
    palette = ColorPalette.NIVY,
    minimalColors = false,
)

/** What the worker keeps for the widget to draw [shown], with corners of [cornerRadius]. */
internal fun kept(shown: WalletBalanceWidgetNumbers.Shown, cornerRadius: Dp = 28.dp): Preferences =
    mutablePreferencesOf(floatPreferencesKey(PrefsKey.CORNER_RADIUS) to cornerRadius.value).apply { store(shown) }

/** What the widget's taps open. */
internal fun starter(): AppStarter = mockk {
    every { homeIntent() } returns Intent()
    every { addTransactionIntent(any()) } returns Intent()
}

/** The [widget] as Glance hands it to the launcher from what's [kept], [size] large, on [phone]. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
internal fun Paparazzi.remoteViews(
    kept: Preferences,
    size: DpSize = DpSize(360.dp, 220.dp),
    widget: WalletBalanceWidget = WalletBalanceWidget(getAppStarter = { starter() }),
    phone: Context = context,
): RemoteViews =
    runBlocking { GlanceRemoteViews().compose(phone, size, state = kept) { widget.Kept() } }.remoteViews
