package com.nivy.widget.transaction

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.widget.ImageView
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.runComposition
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.cash.turbine.test
import com.ivy.widget.transaction.AddTransactionWidget
import com.ivy.widget.transaction.AddTransactionWidgetCompact
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import com.nivy.design.system.colors.TrueBlack
import com.nivy.design.system.colors.White
import com.nivy.domain.AppStarter
import com.nivy.ui.testing.PhoneWithApp
import com.nivy.ui.testing.all
import com.nivy.ui.testing.inflated
import com.nivy.ui.testing.tint
import com.nivy.widget.look.WidgetLookSettings
import com.nivy.widget.look.WidgetNeeds
import dagger.hilt.internal.GeneratedComponent
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalGlanceApi::class)
class AddWidgetTest {
    // A launcher inflates the framework's views; RemoteViews refuse AppCompat's.
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6_PRO, appCompatEnabled = false)

    @get:Rule
    val files = TemporaryFolder()

    private val preferences = AppPreferences(InMemoryPreferencesDataStore())
    private val opened = mutableListOf<TransactionType>()
    private val appStarter = mockk<AppStarter> {
        every { addTransactionIntent(capture(opened)) } answers { Intent() }
    }

    private val lookSettings = WidgetLookSettings(preferences, mockk { coEvery { dp() } returns 28f })

    // What the app has for a widget that asks for it.
    private val app = mockk<WidgetNeeds>(moreInterfaces = arrayOf(GeneratedComponent::class)) {
        every { appStarter() } returns appStarter
        every { lookSettings() } returns lookSettings
    }

    @Test
    fun `its buttons open a new transaction, one of each type`() = runBlocking<Unit> {
        // when
        drawn().first()

        // then
        opened.toSet() shouldBe TransactionType.entries.toSet()
    }

    // As vivo's phones have Glance draw before Android 15: from a receiver that no broadcast ever reached.
    @Test
    fun `a receiver that Glance makes itself has a widget that draws, with nothing injected`() = runBlocking<Unit> {
        for (receiver in listOf(AddTransactionWidget(), AddTransactionWidgetCompact())) {
            // given
            opened.clear()

            // when
            drawn(receiver.glanceAppWidget).first()

            // then
            opened.toSet() shouldBe TransactionType.entries.toSet()
        }
    }

    // Glance keeps a widget composed for a while, and doesn't ask it for its content again meanwhile.
    @Test
    fun `while it's composed it takes another theme as soon as it's chosen`() = runBlocking {
        drawn().map(::pageColor).distinctUntilChanged().test(timeout = 30.seconds) {
            // given
            awaitItem() shouldBe White

            // when
            preferences.setTheme(Theme.DARK)

            // then
            awaitItem() shouldBe TrueBlack
        }
    }

    private fun drawn(
        widget: GlanceAppWidget = AddWidget(getAppStarter = { appStarter }, getLookSettings = { lookSettings }),
    ): Flow<RemoteViews> = widget.runComposition(
        PhoneWithWidgets(paparazzi.context, app, files.root),
        // As a launcher that turns with the phone has it: upright and on its side.
        sizes = listOf(DpSize(360.dp, 102.dp), DpSize(640.dp, 60.dp)),
    )

    // What the launcher tints the widget's page with, the first picture in it.
    private fun pageColor(widget: RemoteViews): Color =
        paparazzi.inflated(widget).all().filterIsInstance<ImageView>().first().tint()

    // Paparazzi's phone has no service for widgets, which Glance asks for as it draws one, and no folder of
    // its own for what Glance keeps of it.
    private class PhoneWithWidgets(phone: Context, app: Any, private val files: File) : PhoneWithApp(phone, app) {
        override fun getFilesDir(): File = files

        override fun getSystemService(name: String): Any? =
            if (name == APPWIDGET_SERVICE) mockk<AppWidgetManager>(relaxed = true) else super.getSystemService(name)
    }
}
