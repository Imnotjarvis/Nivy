package com.nivy.domain

import android.database.sqlite.SQLiteException
import androidx.annotation.StringRes
import com.nivy.base.SaveHaptics
import com.nivy.base.Toaster
import timber.log.Timber
import javax.inject.Inject

/**
 * Changes the person asked for, written with their failure shown. A database that can't take a
 * write, full or locked, throws; uncaught in a view model's scope, that ends the app. Here it shows
 * a message instead, and the screen stays as it was. Cancellation isn't a database failure and goes
 * on as one.
 */
class UserWrites @Inject constructor(
    private val toaster: Toaster,
    private val haptics: SaveHaptics,
) {
    /** Runs [write]; true when it went through, false when [failed] was shown instead. */
    suspend fun run(@StringRes failed: Int, write: suspend () -> Unit): Boolean = try {
        write()
        true
    } catch (e: SQLiteException) {
        Timber.e(e)
        toaster.show(failed)
        false
    }

    /**
     * [run] for what a button adds, saves or pays: the phone clicks once when it went through, and
     * twice when it didn't. What's deleted or reordered, or what the app saves by itself, is silent:
     * it's only [run], or, where an editor also saves at each change, not [byButton].
     */
    suspend fun save(@StringRes failed: Int, byButton: Boolean = true, write: suspend () -> Unit): Boolean =
        run(failed, write).also { if (byButton) haptics.ended(saved = it) }

    /** Shows [why] a button's save is refused, with the phone's two clicks. */
    suspend fun refuse(@StringRes why: Int) {
        haptics.ended(saved = false)
        toaster.show(why)
    }
}
