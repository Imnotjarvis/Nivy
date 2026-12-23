package com.nivy.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.LifecycleStartEffect

/**
 * A page's BackHandler for a step of its own, or for a while in which Back does nothing: Back never
 * leaves the page while it's [enabled], so swiped down, the page shows none behind it.
 */
@Composable
fun PageStepBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled, onBack)
    if (!enabled) return
    val navigation = navigation()
    LifecycleStartEffect(navigation) {
        navigation.pageSteps++
        onStopOrDispose { navigation.pageSteps-- }
    }
}
