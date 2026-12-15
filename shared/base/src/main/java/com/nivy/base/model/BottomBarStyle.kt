package com.nivy.base.model

import androidx.annotation.Keep

/**
 * The bottom bar's look, chosen in the settings: its tabs and its + button in one pill, centered over
 * the page, or classic, along a bar from edge to edge under a line. Stored by name: a name never
 * changes, and a new style goes last. A phone that stored "ISLAND", a style the app no longer has,
 * reads back the pill, as the setting does for any name it doesn't know.
 */
@Keep
enum class BottomBarStyle { PILL, CLASSIC }
