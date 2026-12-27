package com.nivy.domain

import android.content.Intent
import com.nivy.base.model.TransactionType

/**
 * Intents that open the **RootActivity** without knowing about it.
 *
 * Widgets and notifications wrap these in activity PendingIntents. Starting the activity from a
 * broadcast receiver instead (a "trampoline") is a background activity launch, which Android
 * restricts more with each release.
 */
interface AppStarter {
    /** The app as its icon opens it: where it was left, rather than a second one over it; for notifications. */
    fun openIntent(): Intent

    /** The app's home screen, in a fresh task. */
    fun homeIntent(): Intent

    /** The add-transaction screen for [type], in a fresh task. */
    fun addTransactionIntent(type: TransactionType): Intent
}
