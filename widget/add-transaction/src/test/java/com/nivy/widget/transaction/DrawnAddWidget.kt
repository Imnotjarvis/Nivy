package com.nivy.widget.transaction

import android.content.Intent
import android.view.View
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.glance.appwidget.action.actionStartActivity
import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.Theme
import com.nivy.ui.testing.inflated
import com.nivy.widget.look.WidgetLook
import kotlinx.coroutines.runBlocking

/** How the widget looks before anything is chosen, on a phone whose corners are 28 dp. */
internal val UsualLook = WidgetLook(Theme.LIGHT, ColorPalette.NIVY, minimal = false, cornerRadius = 28.dp)

/** The add widget in [look], [size] large, as a launcher inflates it. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
internal fun Paparazzi.addWidget(size: DpSize, look: WidgetLook = UsualLook): View = inflated(
    runBlocking {
        GlanceRemoteViews().compose(context, size) { AddWidgetContent(look) { actionStartActivity(Intent()) } }
    }.remoteViews,
)
