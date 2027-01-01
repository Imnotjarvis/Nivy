package com.nivy.wallet

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.base.model.Theme
import javax.inject.Inject
import javax.inject.Singleton

/** The theme the user picked, AUTO until one is read; NivyTheme resolves AUTO against the system setting. */
@Singleton
class ThemeState @Inject constructor() {
    var theme: Theme by mutableStateOf(Theme.AUTO)
        private set

    fun switchTheme(theme: Theme) {
        this.theme = theme
    }
}
