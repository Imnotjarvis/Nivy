package com.nivy.widget.balance

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.LocalContext
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import com.nivy.domain.AppStarter
import com.nivy.widget.balance.WalletBalanceWidgetNumbers.Shown
import com.nivy.widget.look.WidgetLook
import com.nivy.widget.look.WidgetLookSettings
import com.nivy.widget.look.widgetNeeds
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

// What it draws, as one text. Phones have it under this name.
internal val ShownKey = stringPreferencesKey("shown")

// Written whole, what's at its default too: a default that changes doesn't change what was read before it.
private val Format = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
    coerceInputValues = true
}

/** Keeps what the worker read for the widget to draw, and nothing else: what versions before this one kept goes. */
internal fun MutablePreferences.store(shown: Shown) {
    clear()
    this[ShownKey] = Format.encodeToString(shown)
}

/**
 * What the worker last kept. Until it has read anything, and for what can't be read, as what versions before this
 * one kept: every amount at 0 and nothing hidden, no month's name, and numbers written like the phone's.
 */
internal fun Preferences.shown(): Shown = try {
    this[ShownKey]?.let { Format.decodeFromString<Shown>(it) }
} catch (_: SerializationException) {
    null
} ?: Shown()

class WalletBalanceWidget(
    private val getAppStarter: (Context) -> AppStarter = { it.widgetNeeds().appStarter() },
    private val getLookSettings: (Context) -> WidgetLookSettings = { it.widgetNeeds().lookSettings() },
) : GlanceAppWidget() {
    // Drawn for the very size it has, and again as that changes: how large its text is comes from its room.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val settings = getLookSettings(context)
        val first = settings.look.first()
        provideContent {
            val look by settings.look.collectAsState(first)
            Kept(look)
        }
    }

    /** What the worker last kept, drawn in [look]. */
    @Composable
    internal fun Kept(look: WidgetLook) {
        val context = LocalContext.current
        val appStarter = getAppStarter(context)

        WalletBalanceWidgetContent(
            words = currentState<Preferences>().shown().words(context.resources),
            look = look,
            // Activity actions, so a tap opens the app directly instead of going through a
            // broadcast receiver.
            actions = WidgetActions(
                onAdd = { add -> actionStartActivity(appStarter.addTransactionIntent(add.type)) },
                onWidgetClick = actionStartActivity(appStarter.homeIntent()),
            ),
        )
    }
}
