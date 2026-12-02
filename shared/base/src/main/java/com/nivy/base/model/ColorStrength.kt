package com.nivy.base.model

import androidx.annotation.Keep

/**
 * How much of their color accounts, categories and loans show on chips, icons and headers, chosen
 * in the settings: from a light tint of the color to the color itself.
 */
@Keep
enum class ColorStrength { SOFT, MEDIUM, STRONG, FULL }
