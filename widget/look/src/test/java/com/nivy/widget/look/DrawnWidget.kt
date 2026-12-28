package com.nivy.widget.look

import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import app.cash.paparazzi.Paparazzi
import kotlinx.coroutines.runBlocking

/** Four cells by two, on most phones. */
internal val UsualSize = DpSize(360.dp, 220.dp)

/** What Glance hands the launcher for [content], in a widget [size] large. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
internal fun Paparazzi.remoteViews(size: DpSize = UsualSize, content: @Composable () -> Unit): RemoteViews =
    runBlocking { GlanceRemoteViews().compose(context, size, content = content) }.remoteViews
