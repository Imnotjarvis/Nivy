package com.nivy.widget.balance

import android.content.Intent
import android.widget.RemoteViews
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.domain.AppStarter
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.widget.look.WidgetLook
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
)

/** How the widget looks before anything is chosen, on a phone whose corners are 28 dp. */
internal val UsualLook = WidgetLook(Theme.AUTO, ColorPalette.NIVY, minimal = false, cornerRadius = 28.dp)

/** What the worker keeps for the widget to draw [shown]. */
internal fun kept(shown: WalletBalanceWidgetNumbers.Shown): Preferences =
    mutablePreferencesOf().apply { store(shown) }

/** What a version of the app kept as [text], by the names it has on phones, which an update must still read. */
internal fun keptAs(text: String): Preferences = mutablePreferencesOf(ShownKey to text)

/** What the widget's taps open. */
internal fun starter(): AppStarter = mockk {
    every { homeIntent() } returns Intent()
    every { addTransactionIntent(any()) } returns Intent()
}

/** The widget in [look] as Glance hands it to the launcher from what's [kept], [size] large. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
internal fun Paparazzi.remoteViews(
    kept: Preferences,
    size: DpSize = DpSize(360.dp, 220.dp),
    look: WidgetLook = UsualLook,
): RemoteViews {
    val widget = WalletBalanceWidget(getAppStarter = { starter() })
    return runBlocking { GlanceRemoteViews().compose(context, size, state = kept) { widget.Kept(look) } }.remoteViews
}
