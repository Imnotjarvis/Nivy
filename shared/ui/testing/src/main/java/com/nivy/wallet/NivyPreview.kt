package com.nivy.wallet

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.nivy.base.model.Theme
import com.nivy.base.resource.AndroidResourceProvider
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.DeviceTimeProvider
import com.nivy.base.time.impl.StandardTimeConverter
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.ui.time.DateFormatState
import com.nivy.ui.time.impl.AndroidDateTimePicker
import com.nivy.ui.time.impl.AndroidDevicePreferences
import com.nivy.ui.time.impl.NivyTimeFormatter

/**
 * The app's theme and screens' setting around a screenshot test, on [timeProvider]'s clock: the
 * device's, unless a test stops it so that dates read the same on every run.
 */
@Composable
fun NivyPreview(
    theme: Theme = Theme.LIGHT,
    timeProvider: TimeProvider = remember { DeviceTimeProvider() },
    content: @Composable BoxWithConstraintsScope.() -> Unit
) {
    val context = LocalContext.current
    val timeConverter = remember(timeProvider) { StandardTimeConverter(timeProvider) }
    NivyTheme(
        theme = theme,
        periodState = remember(timeProvider) { PeriodState(timeProvider) },
        mainScreenState = remember { MainScreenState() },
        timeConverter = timeConverter,
        timeProvider = timeProvider,
        timeFormatter = NivyTimeFormatter(
            resourceProvider = AndroidResourceProvider(context),
            timeProvider = timeProvider,
            converter = timeConverter,
            devicePreferences = AndroidDevicePreferences(context),
            dateFormatState = DateFormatState(),
        ),
        dateTimePicker = remember(timeProvider) { AndroidDateTimePicker(timeProvider) },
    ) {
        NavigationRoot(navigation = Navigation()) {
            content()
        }
    }
}
