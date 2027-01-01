package com.nivy.wallet

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.biometric.AuthenticationResult
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivy.base.Toaster
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.file.FileSystem
import com.nivy.data.preferences.AppPreferences
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.design.system.colors.ColorMode
import com.nivy.domain.features.Features
import com.nivy.domain.notification.KeptNotifications
import com.nivy.domain.notification.PaymentReader
import com.nivy.domain.usecase.backup.WeeklyBackupUseCase
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.AppNumberFormat
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.OnboardingScreen
import com.nivy.ui.R
import com.nivy.ui.time.DateFormatState
import com.nivy.wallet.domain.logic.notification.TransactionReminderScheduler
import com.nivy.wallet.migrations.MigrationsManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class RootViewModel @Inject constructor(
    private val periodState: PeriodState,
    private val themeState: ThemeState,
    private val nav: Navigation,
    private val appPreferences: AppPreferences,
    private val transactionReminderScheduler: TransactionReminderScheduler,
    private val weeklyBackupUseCase: WeeklyBackupUseCase,
    private val paymentReader: PaymentReader,
    private val keptNotifications: KeptNotifications,
    private val toaster: Toaster,
    private val migrationsManager: MigrationsManager,
    private val dateFormatState: DateFormatState,
    private val features: Features,
    private val dispatchers: DispatchersProvider,
    private val clock: ElapsedClock,
    private val fileSystem: FileSystem,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    companion object {
        /** The action the launcher shortcuts and the widgets open the app with (AndroidManifest). */
        const val ACTION_ADD_TRANSACTION = "ivy.wallet.intent.action.add_transaction"
        const val EXTRA_ADD_TRANSACTION_TYPE = "add_transaction_type_extra"
    }

    // Kept current from start() on; read by the activity on the main thread.
    private val lockOn = MutableStateFlow(false)

    /** Whether the lock is on, as the settings change it. */
    val appLockOn = lockOn.asStateFlow()

    @Volatile
    private var appLockDelay = AppLockDelay.Default

    // When the app left the screen unlocked, on the clock; null while it's on screen.
    private var leftAt: Long? = null

    // A file picker the app opened is on screen: the app gives it a minute at least before it locks.
    private var pickingFile = false

    // The activity is recreated on configuration changes (dark mode, language, and from
    // Android 16 rotation on tablets, where the portrait lock no longer applies) and calls
    // start() again. This ViewModel outlives that, so the first navigation, which would
    // otherwise send the user back to the home or add-transaction screen, and the migrations
    // run once.
    private var started = false

    private val _appLocked = MutableStateFlow<Boolean?>(null)
    val appLocked = _appLocked.asStateFlow()

    // The phone's own prompt to unlock the app is on screen. It lives here rather than in the
    // activity, which Android may recreate (a theme change) while the prompt is open.
    private var unlockPromptOpen = false

    // The export, import or folder waiting for the system file picker. It lives here rather than in the
    // activity, which Android may recreate (a rotation on a tablet) while the picker is open.
    private var onFilePicked: ((Uri) -> Unit)? = null

    // Whether the app asked for a file since Android last closed it.
    private var askedForFile = false

    fun awaitFile(onPicked: (Uri) -> Unit) {
        onFilePicked = onPicked
        askedForFile = true
        pickingFile = true
    }

    // Hands [uri] to what asked for it: once, as a double tap can open the picker twice. False when nothing
    // asked: Android closed the app while the picker was open, and what waited for it went with it.
    private fun filePicked(uri: Uri): Boolean {
        val onPicked = onFilePicked ?: return askedForFile
        onFilePicked = null
        onPicked(uri)
        return true
    }

    /**
     * The empty file an export asked for. If Android closed the app meanwhile there's no export left to
     * fill it: it's deleted, and the person is told to start again.
     */
    fun fileCreated(file: Uri) {
        if (filePicked(file)) return
        viewModelScope.launch {
            toaster.show(R.string.msg_export_app_closed)
            withContext(dispatchers.io) { fileSystem.deleteIfEmpty(file) }
        }
    }

    /** The file to import, chosen by the person: told likewise if Android closed the app meanwhile. */
    fun fileOpened(file: Uri) {
        if (filePicked(file)) return
        viewModelScope.launch { toaster.show(R.string.msg_import_app_closed) }
    }

    /**
     * A folder for the weekly backup, the one thing that asks for one. If Android closed the app
     * meanwhile it's turned on here: unlike a file, a folder says all there is to know.
     */
    fun folderPicked(folder: Uri) {
        if (filePicked(folder)) return
        viewModelScope.launch {
            if (!weeklyBackupUseCase.turnOn(folder)) toaster.show(R.string.msg_weekly_backup_not_saved)
        }
    }

    fun start(intent: Intent) {
        if (started) return
        started = true

        // The app follows its settings for as long as it runs, as the person or a restored backup changes them.
        val settings = listOf(
            // It says nothing until a theme is stored: until then the app follows the phone's light or dark.
            appPreferences.theme.onStart { emit(appPreferences.settings()?.theme ?: Theme.AUTO) }
                .follow(themeState::switchTheme),
            appPreferences.monthStartDay.follow(periodState::setStartDayOfMonth),
            appPreferences.appLockEnabled.follow { lockOn.value = it },
            appPreferences.appLockDelay.follow { appLockDelay = it },
            appPreferences.dateFormat.follow { dateFormatState.format = it },
            appPreferences.numberFormat.follow { AppNumberFormat.chosen = it },
            appPreferences.cornerRadius.follow { AppCornerRadius.setting = it?.dp },
            appPreferences.minimalColors.follow { ColorMode.minimal = it },
            appPreferences.colorPalette.follow { ColorMode.palette = it },
            appPreferences.colorStrength.follow { ColorMode.strength = it },
            appPreferences.hideAmounts.follow { AmountPrivacy.hidden = it },
            appPreferences.amountsToHide.follow { AmountPrivacy.groups = it },
            appPreferences.bottomBarStyle.follow { AppBottomBar.style = it },
        )

        viewModelScope.launch {
            withContext(dispatchers.io) {
                // initial app locked state
                _appLocked.value = appPreferences.isAppLockEnabled()

                // Before the first screen, so that it starts from what's stored, not from the defaults: a
                // compact list would open as cards, amounts to hide would show for a moment, and one typed
                // at once would be read otherwise than it was written, and saved wrong.
                features.allFeatures.forEach { it.isEnabled(appContext) }
                settings.joinAll()

                // Navigation is a singleton that outlives activities: a widget's task-clearing
                // launch would otherwise put the old activity's screens behind the new one.
                nav.resetBackStack()
                if (isOnboardingCompleted()) {
                    navigateOnboardedUser(intent)
                } else {
                    nav.navigateTo(OnboardingScreen)
                }
            }
        }

        viewModelScope.launch {
            migrationsManager.executeMigrations()
        }

        viewModelScope.launch {
            weeklyBackupUseCase.keepScheduled()
        }

        viewModelScope.launch {
            // A backup restored, or all data deleted, changes which apps' payments are read.
            paymentReader.tellOfChanges()
        }

        viewModelScope.launch {
            // What was read from notifications is kept for 30 days: also once nothing is read any more.
            keptNotifications.deleteOld()
        }
    }

    // Has [use] take each value of a setting, as it changes. The job is done once the first is in use.
    private fun <T> Flow<T>.follow(use: (T) -> Unit): Job {
        val first = Job()
        viewModelScope.launch {
            collect {
                use(it)
                first.complete()
            }
        }
        return first
    }

    private suspend fun navigateOnboardedUser(intent: Intent) {
        if (!handleSpecialStart(intent)) {
            nav.navigateTo(MainScreen)
            transactionReminderScheduler.scheduleReminder()
        }
    }

    /**
     * The open app is asked for again, as it is by its icon and its notifications: it stays as it was
     * left. Asked for a transaction to add, as by another app, it opens that over the page there, unless
     * it isn't set up yet. One that isn't started yet starts with the activity's intent, in [start].
     */
    fun openAgain(intent: Intent) {
        if (!started) return
        viewModelScope.launch {
            if (isOnboardingCompleted()) handleSpecialStart(intent)
        }
    }

    @Suppress("SwallowedException")
    private fun handleSpecialStart(intent: Intent): Boolean {
        val addTrnType: TransactionType? = try {
            IntentCompat.getSerializableExtra(
                intent,
                EXTRA_ADD_TRANSACTION_TYPE,
                TransactionType::class.java
            )
                ?: TransactionType.valueOf(intent.getStringExtra(EXTRA_ADD_TRANSACTION_TYPE) ?: "")
        } catch (e: IllegalArgumentException) {
            null
        }

        if (addTrnType != null) {
            nav.navigateTo(
                EditTransactionScreen(
                    initialTransactionId = null,
                    type = addTrnType
                )
            )

            return true
        }

        return false
    }

    private suspend fun isOnboardingCompleted(): Boolean {
        return appPreferences.isOnboardingCompleted()
    }

    // App lock and time away ----------------------------------------------------------------------
    fun isAppLocked(): Boolean {
        // by default we assume that the app is locked
        return appLocked.value ?: true
    }

    fun lockApp() {
        _appLocked.value = true
    }

    fun unlockApp() {
        _appLocked.value = false
    }

    fun isUnlockPromptOpen(): Boolean = unlockPromptOpen

    fun onUnlockPromptOpened() {
        unlockPromptOpen = true
    }

    /** The prompt closed: with a success, or an error such as the user cancelling it. */
    fun onUnlockResult(result: AuthenticationResult) {
        unlockPromptOpen = false
        if (result is AuthenticationResult.Success) unlockApp()
    }

    /**
     * The app left the screen: home, another app, or the screen turned off. With the lock on, it
     * locks at once if the settings say so; otherwise it notes when, for [onAppShown], as it does for a
     * file picker the app opened, whatever they say. A locked app has nothing to count: its unlock can
     * show the phone's own PIN screen.
     */
    fun onAppHidden() {
        if (!lockOn.value || isAppLocked()) return
        if (appLockDelay == AppLockDelay.IMMEDIATELY && !pickingFile) {
            lockApp()
        } else {
            leftAt = clock.millis()
        }
    }

    /**
     * The app is back on screen: it locks if it was away at least as long as the settings allow, and a
     * minute at least for a file picker. What was picked still goes to what asked for it. The time away
     * is measured on the clock, not counted while the app runs, as Android freezes the apps it moves to
     * the background.
     */
    fun onAppShown() {
        val atLeast = if (pickingFile) AppLockDelay.ONE_MINUTE else AppLockDelay.IMMEDIATELY
        val allowed = maxOf(appLockDelay.millis, atLeast.millis)
        pickingFile = false
        val left = leftAt ?: return
        leftAt = null
        if (lockOn.value && clock.millis() - left >= allowed) lockApp()
    }

    /**
     * Runs [show], which puts something of the wallet over the app, once the app is unlocked: at once, or
     * after the lock it came back to with a file picked.
     */
    fun onceUnlocked(show: () -> Unit) {
        viewModelScope.launch {
            appLocked.first { it == false }
            show()
        }
    }
}
