package com.nivy.wallet.utils

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring

fun <T> springBounce() = spring<T>(
    dampingRatio = 0.75f,
    stiffness = 500f,
)

fun <T> springBounceSlow() = spring<T>(
    dampingRatio = 0.75f,
    stiffness = Spring.StiffnessVeryLow,
)
