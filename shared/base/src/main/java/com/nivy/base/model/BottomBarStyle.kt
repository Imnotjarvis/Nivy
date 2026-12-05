package com.nivy.base.model

import androidx.annotation.Keep

/**
 * The bottom bar's look, chosen in the settings: its tabs in a pill-shaped tray beside the +
 * button, classic, along a bar from edge to edge under a line, or an island, one floating block
 * holding the tabs and the +. Stored by name: a name never changes, and a new style goes last.
 */
@Keep
enum class BottomBarStyle { PILL, CLASSIC, ISLAND }
