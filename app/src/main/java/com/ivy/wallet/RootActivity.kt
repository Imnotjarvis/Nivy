package com.ivy.wallet

import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.viewModels
import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationRequest.Biometric
import androidx.biometric.registerForAuthenticationResult
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.retain.LocalRetainedValuesStoreProvider
import androidx.compose.runtime.retain.retainManagedRetainedValuesStore
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nivy.NivyNavGraph
import com.nivy.base.SaveHaptics
import com.nivy.base.time.TimeConverter
import com.nivy.base.time.TimeProvider
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.base.screenCornerRadiusDp
import com.nivy.design.system.haptics.SaveClicks
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.domain.RootScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.paymentnotifications.PaymentAddedNotification
import com.nivy.ui.LocalOutsideChanges
import com.nivy.ui.R
import com.nivy.ui.time.TimeFormatter
import com.nivy.ui.time.impl.DateTimePicker
import com.nivy.wallet.BuildConfig
import com.nivy.wallet.MainScreenState
import com.nivy.wallet.NivyTheme
import com.nivy.wallet.PeriodState
import com.nivy.wallet.RootViewModel
import com.nivy.wallet.ThemeState
import com.nivy.wallet.UndoViewModel
import com.nivy.wallet.isDarkTheme
import com.nivy.wallet.ui.applocked.AppLockedScreen
import com.nivy.wallet.ui.component.UndoMessage
import com.ivy.widget.balance.WalletBalanceWidgetReceiver
import com.ivy.widget.transaction.AddTransactionWidget
import com.ivy.widget.transaction.AddTransactionWidgetCompact
import dagger.hilt.android.AndroidEntryPoint
import java.time.LocalDate
import javax.inject.Inject
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.app.ActivityManager
import androidx.lifecycle.lifecycleScope
import com.nivy.data.preferences.AppPreferences
import com.nivy.navigation.MainScreen
import kotlinx.coroutines.launch

// Stays in com.ivy.wallet: launchers and pinned shortcuts store this class name; a new one would drop them on update.
@AndroidEntryPoint
class RootActivity : ComponentActivity(), RootScreen {
    @Inject
    lateinit var themeState: ThemeState

    @Inject
    lateinit var periodState: PeriodState

    @Inject
    lateinit var mainScreenState: MainScreenState

    @Inject
    lateinit var navigation: Navigation

    @Inject
    lateinit var timeConverter: TimeConverter

    @Inject
    lateinit var timeProvider: TimeProvider

    @Inject
    lateinit var timeFormatter: TimeFormatter

    @Inject
    lateinit var dateTimePicker: DateTimePicker

    @Inject
    lateinit var appPreferences: AppPreferences

    @Inject
    lateinit var saveHaptics: SaveHaptics

    @Inject
    lateinit var paymentAddedNotification: PaymentAddedNotification

    private var notificationPermissionAsked = false

    private val viewModel: RootViewModel by viewModels()
    private val undoViewModel: UndoViewModel by viewModels()

    // Registered with the activity, not as the app asks to unlock: the prompt stays open while
    // Android recreates the activity under it (a theme change), and answers the new one.
    private val unlockPrompt = registerForAuthenticationResult { viewModel.onUnlockResult(it) }

    // A backup's type too, though it's a zip: Android knows no extension for this one, so it saves
    // each file under the name it's given.
    private val createFileLauncher =
        registerForActivityResult(CreateDocument("application/csv")) { it?.let(viewModel::fileCreated) }

    private val openFileLauncher = registerForActivityResult(OpenFile) { it?.let(viewModel::fileOpened) }

    private val openFolderLauncher =
        registerForActivityResult(OpenDocumentTree()) { it?.let(viewModel::folderPicked) }

    // Nothing to do with the answer: without the permission Android drops notifications.
    private val notificationPermissionLauncher = registerForActivityResult(RequestPermission()) {}

    // Asked for by a page. Once it was refused twice, Android says no without asking: it then counts as
    // refused once neither before nor after, unlike when the person has just said no.
    private val askToNotifyLauncher = registerForActivityResult(RequestPermission()) { allowed ->
        if (!allowed && !hadRefusedOnce && !hasRefusedOnce()) openNotificationSettings()
    }
    private var hadRefusedOnce = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // The icon stays until the first screen is chosen, which reads the settings first: until
        // then the window had nothing to draw.
        splashScreen.setKeepOnScreenCondition { navigation.currentScreen == null }
        setupApp()
        setContent {
            val viewModel: RootViewModel = viewModel()
            val isSystemInDarkTheme = isSystemInDarkTheme()
            val dark = isDarkTheme(themeState.theme, isSystemInDarkTheme)

            LaunchedEffect(isSystemInDarkTheme) {
                viewModel.start(isSystemInDarkTheme, intent)
            }
            LaunchedEffect(navigation.currentScreen) {
                if (navigation.currentScreen == MainScreen) askForNotificationPermission()
            }
            SaveClicks(saveHaptics)

            val appLockOn by viewModel.appLockOn.collectAsState()
            LaunchedEffect(appLockOn) {
                // With the lock on, the recent-apps view shows a plain card instead of the app's
                // last screen (see showsAppInRecents).
                showsAppInRecents(!appLockOn)
            }

            val appLocked by viewModel.appLocked.collectAsState()
            // The pages aren't there while the app is locked: what they retain is kept, so that they come back
            // as they were left.
            val keptPages = retainManagedRetainedValuesStore()
            when (appLocked) {
                null -> { // display nothing
                }
                true -> {
                    NivyTheme(
                        theme = themeState.theme,
                        periodState = periodState,
                        mainScreenState = mainScreenState,
                        timeConverter = timeConverter,
                        timeProvider = timeProvider,
                        timeFormatter = timeFormatter,
                    ) {
                        AppLockedScreen(
                            promptOpen = viewModel.isUnlockPromptOpen(),
                            onShowOSBiometricsModal = {
                                authenticateWithOSBiometricsModal()
                            },
                            onContinueWithoutAuthentication = {
                                viewModel.unlockApp()
                            }
                        )
                    }
                }

                false -> LocalRetainedValuesStoreProvider(keptPages) {
                    // Around the pages too, for what parts one going back from the one behind it.
                    NivyMaterial3Theme(dark = dark) {
                        NavigationRoot(navigation = navigation) { screen ->
                            NivyTheme(
                                theme = themeState.theme,
                                periodState = periodState,
                                mainScreenState = mainScreenState,
                                includeSurface = screen?.isLegacy ?: true,
                                timeConverter = timeConverter,
                                timeProvider = timeProvider,
                                timeFormatter = timeFormatter,
                            ) {
                                CompositionLocalProvider(LocalOutsideChanges provides undoViewModel.outsideChanges) {
                                    NivyNavGraph(screen) { foot ->
                                        UndoMessage(
                                            // On the page on screen only: one it slides over, or that
                                            // it uncovers, has none.
                                            done = undoViewModel.offer?.done
                                                .takeIf { screen == navigation.currentScreen },
                                            categories = undoViewModel.categories,
                                            onUndo = undoViewModel::undo,
                                            foot = foot,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            NivyMaterial3Theme(dark = dark) {
                val background = MaterialTheme.colorScheme.background
                LaunchedEffect(background) {
                    recentsCard(background.toArgb())
                    // Under the screens as they come and go: the window, in their own theme.
                    window.setBackgroundDrawable(background.toArgb().toDrawable())
                }

                dateTimePicker.Content()
            }
        }
    }

    // The app is asked for while it's open, or was until Android closed it: then it starts anew, with
    // this intent rather than the one it was first opened with.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.openAgain(intent)
    }

    private fun setupApp() {
        matchScreenCorners()
        AddTransactionWidget.updateBroadcast(this)
        AddTransactionWidgetCompact.updateBroadcast(this)
        // The balance widget draws in the theme, colors, hidden amounts and month the settings
        // choose: a change of one redraws it at once, not only once the app is left.
        lifecycleScope.launch {
            appPreferences.balanceWidgetChanges.collect {
                WalletBalanceWidgetReceiver.updateBroadcast(this@RootActivity)
            }
        }
        lifecycleScope.launch { paymentAddedNotification.takeAwayOnceHidden() }
    }

    // By default blocks are as round as the screen's corners. Android reports their radius from
    // version 12, as a circle's: less the margin blocks keep from the edge, blocks looked squarer
    // than the screen's smoother corners, on Samsung phones above all.
    private fun matchScreenCorners() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val radius = display?.let { screenCornerRadiusDp(it) } ?: return
        AppCornerRadius.matchPhone = radius.dp
    }

    // Dismissing the dialog picks nothing.
    override fun pickDate(
        initialDate: LocalDate?,
        minDate: LocalDate?,
        maxDate: LocalDate?,
        onPicked: (LocalDate) -> Unit,
    ) {
        dateTimePicker.pickDate(
            initialDate = initialDate,
            minDate = minDate,
            maxDate = maxDate,
            onDatePick = onPicked,
        )
    }

    /**
     * Android 13 and newer drop notifications until the user allows them, and nothing asked, so
     * the reminders never showed. Asks once, when the user is in the app with them switched on.
     */
    private fun askForNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || notificationPermissionAsked) return
        notificationPermissionAsked = true
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) return
        lifecycleScope.launch {
            if (appPreferences.showNotifications()) notificationPermissionLauncher.launch(permission)
        }
    }

    override fun askToNotify() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            hadRefusedOnce = hasRefusedOnce()
            askToNotifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            // Before Android 13 there's nothing to ask for: only its page turns them on again.
            openNotificationSettings()
        }
    }

    // Whether the person refused notifications once: Android would still ask again.
    private fun hasRefusedOnce(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)

    private fun openNotificationSettings() {
        openPage(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        )
    }

    // From the activity, so that Back leads from it to the app.
    override fun openPage(page: Intent): Boolean = try {
        startActivity(page)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        // The phone has it, but keeps it to its own apps.
        false
    }

    override fun createNewFile(fileName: String, onCreated: (Uri) -> Unit) {
        viewModel.awaitFile(onCreated)
        createFileLauncher.launch(fileName)
    }

    override fun openFile(onOpened: (Uri) -> Unit) {
        viewModel.awaitFile(onOpened)
        openFileLauncher.launch(arrayOf("*/*"))
    }

    override fun openFolder(onOpened: (Uri) -> Unit) {
        viewModel.awaitFile(onOpened)
        openFolderLauncher.launch(null)
    }

    // From Android 13, showsAppInRecents keeps the recent-apps view from showing the app. Before,
    // the window is made secure as it loses the focus, which can come after Android has taken its
    // picture for the recent-apps view.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
        if (viewModel.appLockOn.value && !hasFocus) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    // Whether the recent-apps view may show the app's last screen. When it may not, Android draws
    // its card from the app's colors instead (recentsCard), so a locked app shows nothing there.
    private fun showsAppInRecents(shows: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(shows)
    }

    // That card: the screens' background in the app's own theme (light or dark, whatever the
    // phone's), with its bars in the same color. Android takes a transparent bar color as no color
    // and keeps the starting theme's, a band of the system's own color. Before Android 13, the
    // window theme gives these colors.
    private fun recentsCard(background: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        setTaskDescription(
            ActivityManager.TaskDescription.Builder()
                .setBackgroundColor(background)
                .setStatusBarColor(background)
                .setNavigationBarColor(background)
                .build()
        )
    }

    // Stopped and started, not paused and resumed: a dialog, the notification shade or the unlock's
    // own prompt over the app aren't leaving it.
    override fun onStart() {
        super.onStart()
        viewModel.onAppShown()
        undoViewModel.onAppShown()
    }

    override fun onStop() {
        super.onStop()
        // A rotation or a theme change recreates the activity: that's not leaving the app either.
        if (!isChangingConfigurations) {
            viewModel.onAppHidden()
            // Whatever was written meanwhile, the balance widget shows it once the app is left, and
            // every widget takes the corner radius picked meanwhile.
            WalletBalanceWidgetReceiver.updateBroadcast(this)
            AddTransactionWidget.updateBroadcast(this)
            AddTransactionWidgetCompact.updateBroadcast(this)
            // Nor do the phone's notifications go on telling of a payment that was undone meanwhile.
            paymentAddedNotification.takeAwayUndone()
        }
    }

    private fun authenticateWithOSBiometricsModal() {
        viewModel.onUnlockPromptOpened()
        unlockPrompt.launch(
            AuthenticationRequest.biometricRequest(
                getString(R.string.authentication_required),
                Biometric.Fallback.DeviceCredential,
            ) {
                setMinStrength(Biometric.Strength.Class2)
                setSubtitle(getString(R.string.authentication_required_description))
                setIsConfirmationRequired(false)
            }
        )
    }

    // A file saved while the app is locked is offered to the other apps once it's unlocked: the page to
    // choose one shows its name.
    override fun shareFile(fileUri: Uri, mimeType: String) {
        val intent = Intent(Intent.ACTION_SEND)
            .setType(mimeType)
            .putExtra(Intent.EXTRA_STREAM, fileUri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        viewModel.onceUnlocked { startActivity(Intent.createChooser(intent, null)) }
    }

    override val buildVersionName: String
        get() = BuildConfig.VERSION_NAME
    override val buildVersionCode: Int
        get() = BuildConfig.VERSION_CODE

    override fun <T> pinWidget(widget: Class<T>) {
        val appWidgetManager: AppWidgetManager = this.getSystemService(AppWidgetManager::class.java)
        val addTransactionWidget = ComponentName(this, widget)
        appWidgetManager.requestPinAppWidget(addTransactionWidget, null, null)
    }
}

// Android's page to pick a file, with those that can't be read as one, an online document say, greyed out.
private object OpenFile : OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>) =
        super.createIntent(context, input).addCategory(Intent.CATEGORY_OPENABLE)
}
