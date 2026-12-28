package com.nivy.widget.look

import android.content.Context
import com.nivy.domain.AppStarter
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * What a widget needs of the app to be drawn, from [widgetNeeds]. Not from fields its receiver has
 * injected: Hilt sets those as Android hands the receiver a broadcast, and Glance also draws a widget from
 * a receiver it makes itself, which gets none. On vivo's phones before Android 15 it always does.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetNeeds {
    /** What a tap opens. */
    fun appStarter(): AppStarter

    /** How the settings have it look. */
    fun lookSettings(): WidgetLookSettings
}

/** What the widget drawn with this context needs. */
fun Context.widgetNeeds(): WidgetNeeds = EntryPointAccessors.fromApplication(this, WidgetNeeds::class.java)
