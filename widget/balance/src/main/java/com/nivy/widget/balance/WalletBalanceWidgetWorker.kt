package com.nivy.widget.balance

import android.content.Context
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nivy.base.time.TimeProvider
import com.nivy.domain.WidgetCornerRadius
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Duration

/**
 * Reads the balance widget's numbers and settings again and redraws each widget placed. In
 * WorkManager, the work outlives the broadcast that asked for it: a coroutine of the receiver's
 * own could be cut short once the receiver returned.
 */
@HiltWorker
class WalletBalanceWidgetWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val numbers: WalletBalanceWidgetNumbers,
    private val cornerRadius: WidgetCornerRadius,
    private val timeProvider: TimeProvider,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // First: what comes in while the numbers are read is drawn next time.
        val since = timeProvider.utcNow()
        val shown = numbers.load()
        val radius = cornerRadius.dp()
        val widget = WalletBalanceWidget()
        val ids = GlanceAppWidgetManager(applicationContext).getGlanceIds(WalletBalanceWidget::class.java)
        ids.forEach { id ->
            updateAppWidgetState(applicationContext, PreferencesGlanceStateDefinition, id) { prefs ->
                prefs.toMutablePreferences().apply {
                    store(shown)
                    if (radius != null) this[floatPreferencesKey(PrefsKey.CORNER_RADIUS)] = radius
                }
            }
            widget.update(applicationContext, id)
        }
        // While a widget is placed, it's drawn again as what it shows changes by itself.
        if (ids.isNotEmpty()) {
            enqueueNext(applicationContext, numbers.untilNextRedraw(since, shown.leftADay))
        }
        return Result.success()
    }

    companion object {
        private const val UniqueName = "wallet_balance_widget"

        // WorkManager keeps it by this name: another would leave one scheduled before an update.
        private const val NextName = "wallet_balance_widget_next_month"

        /** Reads the numbers again and redraws; a request made meanwhile replaces one still to run. */
        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                UniqueName,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<WalletBalanceWidgetWorker>().build(),
            )
        }

        /**
         * Reads and redraws once more after [delay]. Each run schedules it again, so it replaces the
         * one scheduled before: there's one at a time, by what's stored now. The run it starts
         * replaces itself too, its redraw done.
         */
        private fun enqueueNext(context: Context, delay: Duration) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                NextName,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<WalletBalanceWidgetWorker>().setInitialDelay(delay).build(),
            )
        }
    }
}
