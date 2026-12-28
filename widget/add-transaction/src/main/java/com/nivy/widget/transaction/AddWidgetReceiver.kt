package com.nivy.widget.transaction

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * What the launcher asks for either of the two add widgets. They're one widget, [AddWidget], that the
 * launcher offers at two sizes: how large it's made decides what it shows, not which of the two it is.
 */
abstract class AddWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AddWidget()
}
