package com.ivy.widget.transaction

import android.content.Context
import com.nivy.base.refreshWidget
import com.nivy.widget.transaction.AddWidgetReceiver

// Stays in com.ivy.widget.transaction: launchers store this class name, and a new one would drop the widget on update.
class AddTransactionWidgetCompact : AddWidgetReceiver() {
    companion object {
        fun updateBroadcast(context: Context) {
            context.refreshWidget(AddTransactionWidgetCompact::class.java)
        }
    }
}
