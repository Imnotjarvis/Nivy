package com.nivy.design.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsCompat

@Composable
@ReadOnlyComposable
fun navigationBarInset(): Int {
    val rootView = LocalView.current
    return WindowInsetsCompat.toWindowInsetsCompat(rootView.rootWindowInsets, rootView)
        .getInsets(WindowInsetsCompat.Type.navigationBars())
        .bottom
}
