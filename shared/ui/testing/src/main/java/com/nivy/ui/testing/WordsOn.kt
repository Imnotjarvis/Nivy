package com.nivy.ui.testing

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.withCompositionLocals
import com.nivy.base.resource.TestResourceProvider
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.ui.time.DateFormatState
import com.nivy.ui.time.DevicePreferences
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.ui.time.impl.NivyTimeFormatter

/**
 * What [text] says when it's read at the time [on] tells, in UTC, its hours counted to 24, and in the
 * app's words, from [context]'s resources: a test's `paparazzi.context`.
 */
fun <T> wordsOn(on: TimeProvider, context: Context, text: @Composable () -> T): T {
    val converter = TestTimeConverter()
    val formatter = NivyTimeFormatter(
        resourceProvider = TestResourceProvider(),
        timeProvider = on,
        converter = converter,
        devicePreferences = object : DevicePreferences {
            override fun is24HourFormat() = true
        },
        dateFormatState = DateFormatState(),
    )
    val said = mutableListOf<T>()
    runComposeTest(
        present = {
            withCompositionLocals(
                LocalTimeProvider provides on,
                LocalTimeConverter provides converter,
                LocalTimeFormatter provides formatter,
            ) {
                text()
            }
        },
        context = context,
    ) { said += this }
    return said.single()
}
