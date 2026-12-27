package com.nivy.wallet

import android.content.Context
import android.content.Intent
import com.ivy.wallet.RootActivity
import com.nivy.base.model.TransactionType
import com.nivy.domain.AppStarter
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class NivyAppStarter @Inject constructor(
    @ApplicationContext
    private val context: Context
) : AppStarter {

    override fun openIntent(): Intent {
        return rootIntent().apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    override fun homeIntent(): Intent {
        return rootIntent().apply {
            applyFreshTaskFlags()
        }
    }

    override fun addTransactionIntent(type: TransactionType): Intent {
        return rootIntent().apply {
            // The action tells PendingIntents apart: two PendingIntents are the same when their
            // intents match by component, action, data and categories, and extras don't count.
            // Without it, a widget's button and another start of RootActivity could share one
            // PendingIntent and cancel or rewrite each other's.
            action = RootViewModel.ACTION_ADD_TRANSACTION
            putExtra(RootViewModel.EXTRA_ADD_TRANSACTION_TYPE, type)
            applyFreshTaskFlags()
        }
    }

    private fun rootIntent() = Intent(context, RootActivity::class.java)

    private fun Intent.applyFreshTaskFlags() {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
    }
}
