package com.nivy.navigation

/**
 * Marks a screen in Nivy's navigation graph.
 * Extend it when creating a new screen.
 */
sealed interface Screen {
    /**
     * Marks whether a given screen is a legacy Nivy one, as most are.
     * If it's a legacy screen, it automatically adds a Surface to make it work.
     * New Material3 screens are NOT legacy, and say so.
     */
    val isLegacy: Boolean
        get() = true
}
