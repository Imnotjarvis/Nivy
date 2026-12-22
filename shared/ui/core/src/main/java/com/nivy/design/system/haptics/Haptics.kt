package com.nivy.design.system.haptics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.nivy.base.SaveHaptics

// What the phone's clicks and ticks say, each the same one thing across the app. They're the phone's
// own touch feedback: its setting turns them off, a phone too old for one plays the nearest it has,
// and they need no permission.

/** One click: what was asked for is saved. */
fun HapticFeedback.saved() = performHapticFeedback(HapticFeedbackType.Confirm)

/** Two quick clicks: it isn't, and a message says why. */
fun HapticFeedback.refused() = performHapticFeedback(HapticFeedbackType.Reject)

/** A light tick: the finger passes a slider's stop, or takes a row past another. */
fun HapticFeedback.stopPassed() = performHapticFeedback(HapticFeedbackType.SegmentTick)

/** The softest tick, as many can come in a row: another day, month or amount along a chart or a wheel. */
fun HapticFeedback.pointPassed() = performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)

/** A firm click: a row is picked up. */
fun HapticFeedback.pickedUp() = performHapticFeedback(HapticFeedbackType.LongPress)

/** A light tick: the row is let go. */
fun HapticFeedback.letGo() = performHapticFeedback(HapticFeedbackType.GestureEnd)

/** Clicks as each of [saves] ends, whatever is on screen by then. */
@Composable
fun SaveClicks(saves: SaveHaptics) {
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(saves, haptics) {
        saves.ends.collect { saved -> if (saved) haptics.saved() else haptics.refused() }
    }
}
