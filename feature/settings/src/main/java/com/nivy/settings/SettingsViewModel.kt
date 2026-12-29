package com.nivy.settings

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.base.SaveHaptics
import com.nivy.base.Toaster
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.Theme
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeProvider
import com.nivy.data.backup.BackupDataUseCase
import com.nivy.data.backup.BackupSettings
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.OpenRouterDataSource
import com.nivy.data.model.MissingRate
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.RootScreen
import com.nivy.domain.UserWrites
import com.nivy.domain.features.BoolFeature
import com.nivy.domain.features.Features
import com.nivy.domain.notification.PaymentReader
import com.nivy.domain.usecase.backup.WeeklyBackupUseCase
import com.nivy.domain.usecase.csv.ExportCsvUseCase
import com.nivy.domain.usecase.data.DeleteAllDataUseCase
import com.nivy.domain.usecase.exchange.BaseCurrencyAmountsUseCase
import com.nivy.domain.usecase.exchange.SyncExchangeRatesUseCase
import com.nivy.navigation.Navigation
import com.nivy.navigation.OnboardingScreen
import com.nivy.ui.ComposeViewModel
import com.nivy.ui.LocalOutsideChanges
import com.nivy.ui.R
import com.nivy.ui.time.DateFormatState
import com.nivy.wallet.ThemeState
import com.nivy.wallet.domain.usecase.StartDayOfMonthUseCase
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.AppNumberFormat
import com.nivy.wallet.utils.getISOFormattedDateTime
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject

@Stable
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val currencyRepository: CurrencyRepository,
    private val themeState: ThemeState,
    private val deleteAllDataUseCase: DeleteAllDataUseCase,
    private val nav: Navigation,
    private val appPreferences: AppPreferences,
    private val backupDataUseCase: BackupDataUseCase,
    private val weeklyBackupUseCase: WeeklyBackupUseCase,
    private val backupSettings: BackupSettings,
    private val startDayOfMonthUseCase: StartDayOfMonthUseCase,
    private val syncExchangeRatesUseCase: SyncExchangeRatesUseCase,
    private val baseCurrencyAmountsUseCase: BaseCurrencyAmountsUseCase,
    private val exportCsvUseCase: ExportCsvUseCase,
    private val timeProvider: TimeProvider,
    private val toaster: Toaster,
    private val dateFormatState: DateFormatState,
    private val userWrites: UserWrites,
    private val saveHaptics: SaveHaptics,
    private val features: Features,
    private val insightsSettings: InsightsSettings,
    private val openRouter: OpenRouterDataSource,
    private val dispatchers: DispatchersProvider,
    private val paymentReader: PaymentReader,
    private val phoneSettings: PhoneSettings,
    @ApplicationContext
    private val context: Context,
) : ComposeViewModel<SettingsState, SettingsEvent>() {

    private val currencyCode = mutableStateOf("")
    private val currentTheme = mutableStateOf<Theme>(Theme.AUTO)
    private val lockApp = mutableStateOf(false)
    private val lockDelay = mutableStateOf(AppLockDelay.Default)
    private val showNotifications = mutableStateOf(true)
    private val treatTransfersAsIncomeExpense = mutableStateOf(false)
    private val startDateOfMonth = mutableIntStateOf(1)
    private val progressState = mutableStateOf(false)
    private val notificationsAllowed = mutableStateOf(false)
    private val hasScreenLock = mutableStateOf(true)
    private val showsReminder = mutableStateOf(true)

    // What Insights' key was charged this month, as last told, and the asking for it.
    private val insightsSpent = mutableStateOf<InsightsSpent>(InsightsSpent.Asked)
    private var askingSpent: Job? = null

    @Composable
    override fun uiState(): SettingsState {
        // The view model is the same one each time Settings shows, still holding what it showed last:
        // its values are this showing's once they're read again.
        var loaded by remember { mutableStateOf(false) }
        // On another day too, as what's charged this month goes on.
        LaunchedEffect(LocalOutsideChanges.current) { askInsightsSpent() }
        LaunchedEffect(Unit) {
            onStart()
            loaded = true
        }
        val keyAdded by insightsSettings.keyAdded.collectAsState(initial = false)

        return SettingsState(
            currencyCode = currencyCode.value,
            currentTheme = currentTheme.value,
            lockApp = lockApp.value,
            lockDelay = lockDelay.value,
            showNotifications = showNotifications.value,
            // As it changes, from Home's eye too; from the first frame as the app already has it.
            hideAmounts = appPreferences.hideAmounts.collectAsState(initial = AmountPrivacy.hidden).value,
            amountsToHide = appPreferences.amountsToHide.collectAsState(initial = AmountPrivacy.groups).value
                .toImmutableSet(),
            treatTransfersAsIncomeExpense = treatTransfersAsIncomeExpense.value,
            startDateOfMonth = startDateOfMonth.intValue,
            dateFormat = dateFormatState.format,
            numberFormat = AppNumberFormat.chosen,
            progressState = progressState.value,
            featuresOn = SettingFeature.entries.filter { it.across(it.flag.asEnabledState()) }.toImmutableSet(),
            loaded = loaded,
            insightsKeyAdded = keyAdded,
            insightsModel = insightsSettings.model.collectAsState(initial = InsightsSettings.DefaultModel).value,
            insightsSpent = if (keyAdded) insightsSpent.value else InsightsSpent.NoKey,
            weeklyBackup = backupSettings.weekly.collectAsState(initial = null).value,
            lastBackupAt = backupSettings.lastBackupAt.collectAsState(initial = null).value,
            paymentsFromNotifications = paymentsFromNotifications(),
            hasScreenLock = hasScreenLock.value,
            showsReminder = showsReminder.value,
        )
    }

    @Composable
    private fun paymentsFromNotifications(): PaymentsFromNotifications? {
        if (!paymentReader.available) return null
        val on by appPreferences.paymentsFromNotifications.collectAsState(initial = false)
        return when {
            !on -> PaymentsFromNotifications.Off
            notificationsAllowed.value -> PaymentsFromNotifications.On
            else -> PaymentsFromNotifications.Stopped
        }
    }

    /** Settings opens, or is at the front again: the phone's own pages may have changed what Nivy can do. */
    fun onShown() {
        notificationsAllowed.value = paymentReader.allowed()
        hasScreenLock.value = phoneSettings.hasScreenLock()
        showsReminder.value = phoneSettings.showsReminder()
    }

    // The flag [this] is kept as.
    private val SettingFeature.flag: BoolFeature
        get() = when (this) {
            SettingFeature.CompactAccounts -> features.compactAccountsMode
            SettingFeature.CompactCategories -> features.compactCategoriesMode
            SettingFeature.CompactTransactions -> features.compactTransactionsMode
            SettingFeature.AccountColors -> features.showAccountColorsInTransactions
            SettingFeature.TotalAboveAccounts -> features.hideTotalBalance
            SettingFeature.LeftADayOnHome -> features.leftADayOnHome
            SettingFeature.CategorySearch -> features.showCategorySearchBar
            SettingFeature.PhoneKeypad -> features.standardKeypadLayout
            SettingFeature.TitleSuggestions -> features.showTitleSuggestions
        }

    // The setting's value for its flag's [value], or the flag's for the setting's: the opposite for
    // the total, whose flag hides it, and the same for the others, whose flags turn on what they name.
    private fun SettingFeature.across(value: Boolean) = if (this == SettingFeature.TotalAboveAccounts) !value else value

    private suspend fun onStart() {
        // Under a page that's held back, Settings shows before it's at the front.
        onShown()
        initializeCurrency()
        initializeCurrentTheme()
        initializeLockApp()
        initializeShowNotifications()
        initializeTransfersAsIncomeExpense()
        initializeStartDateOfMonth()
    }

    private suspend fun initializeCurrency() {
        currencyCode.value = currencyRepository.getBaseCurrency().code
    }

    private suspend fun initializeCurrentTheme() {
        currentTheme.value = themeState.theme
    }

    private suspend fun initializeLockApp() {
        lockApp.value = appPreferences.isAppLockEnabled()
        lockDelay.value = appPreferences.appLockDelay.first()
    }

    private suspend fun initializeShowNotifications() {
        showNotifications.value = appPreferences.showNotifications()
    }

    private suspend fun initializeTransfersAsIncomeExpense() {
        treatTransfersAsIncomeExpense.value = appPreferences.transfersAsIncomeExpense()
    }

    private suspend fun initializeStartDateOfMonth() {
        startDateOfMonth.intValue = startDayOfMonthUseCase.startDay()
    }

    override fun onEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.SetCurrency -> setCurrency(event.newCurrency)
            is SettingsEvent.ExportToCsv -> exportToCSV(event.rootScreen)
            is SettingsEvent.BackupData -> exportToZip(event.rootScreen)
            is SettingsEvent.SetWeeklyBackup -> setWeeklyBackup(event.on, event.rootScreen)
            is SettingsEvent.SetTheme -> setTheme(event.theme)
            is SettingsEvent.SetLockApp -> setLockApp(event.lockApp)
            is SettingsEvent.OpenScreenLock -> phoneSettings.openScreenLock(from = event.rootScreen)
            is SettingsEvent.SetLockDelay -> setLockDelay(event.delay)
            is SettingsEvent.SetShowNotifications -> setShowNotifications(event.showNotifications, event.rootScreen)
            is SettingsEvent.AllowReminder -> phoneSettings.allowReminder(from = event.rootScreen)

            // Saved; the root view model hides or shows the amounts, and the balance widget is drawn again.
            is SettingsEvent.SetHideAmounts -> save { appPreferences.setHideAmounts(event.hide) }
            is SettingsEvent.SetAmountsToHide -> save { appPreferences.setAmountsToHide(event.groups) }

            is SettingsEvent.SetTransfersAsIncomeExpense -> setTransfersAsIncomeExpense(
                event.treatTransfersAsIncomeExpense
            )

            is SettingsEvent.SetStartDateOfMonth -> setStartDateOfMonth(event.startDate)

            // Saved; the root view model updates the format the app's dates use.
            is SettingsEvent.SetDateFormat -> save { appPreferences.setDateFormat(event.format) }

            // Saved; the root view model updates the format the app's numbers use, typed ones too.
            is SettingsEvent.SetNumberFormat -> save { appPreferences.setNumberFormat(event.format) }

            // Saved; the root view model updates the radius the app's shapes use.
            is SettingsEvent.SetCornerRadius -> save { appPreferences.setCornerRadius(event.dp) }
            SettingsEvent.SetMinimalColors -> save { appPreferences.setMinimalColors(true) }
            // Saved, out of minimal colors; the root view model updates the colors the app draws with.
            is SettingsEvent.SetColorPalette -> save {
                appPreferences.setColorPalette(event.palette)
                appPreferences.setMinimalColors(false)
            }
            // Saved; the root view model updates how much of their color items show.
            is SettingsEvent.SetColorStrength -> save { appPreferences.setColorStrength(event.strength) }
            is SettingsEvent.SetBottomBarStyle -> save { appPreferences.setBottomBarStyle(event.style) }

            // Saved; the screens that read the flag follow it.
            is SettingsEvent.SetFeature -> save {
                event.feature.flag.set(context, event.feature.across(event.on))
            }

            is SettingsEvent.SaveInsightsKey -> saveInsightsKey(event.key)
            // Gone, Insights leaves quick access, which reads whether a key is kept.
            SettingsEvent.RemoveInsightsKey -> {
                forgetInsightsSpent()
                save(readAgain = { askInsightsSpent() }) { insightsSettings.removeKey() }
            }
            is SettingsEvent.SetInsightsModel -> viewModelScope.launch {
                userWrites.save(R.string.msg_change_not_saved) { insightsSettings.setModel(event.id) }
            }

            SettingsEvent.DeleteAllUserData -> deleteAllUserData()
        }
    }

    // Writes a setting. When the phone refuses, its storage full, a message says so, and [readAgain] shows
    // the setting as it's kept, where the page doesn't follow that by itself.
    private fun save(readAgain: suspend () -> Unit = {}, write: suspend () -> Unit) {
        viewModelScope.launch {
            if (!userWrites.run(R.string.msg_change_not_saved, write)) readAgain()
        }
    }

    // Kept sealed; when the phone's Keystore won't seal it, nothing is kept, and a message says so.
    private fun saveInsightsKey(key: String) {
        if (key.isBlank()) return
        viewModelScope.launch {
            // First, so that what the key before was charged is never shown for this one.
            forgetInsightsSpent()
            val kept = insightsSettings.saveKey(key)
            saveHaptics.ended(saved = kept)
            if (!kept) toaster.show(R.string.insights_key_not_kept)
            askInsightsSpent()
        }
    }

    // Asks OpenRouter what the key kept was charged this month. What it said last stays until it answers.
    private fun askInsightsSpent() {
        askingSpent?.cancel()
        if (insightsSpent.value !is InsightsSpent.Known) insightsSpent.value = InsightsSpent.Asked
        askingSpent = viewModelScope.launch {
            val key = insightsSettings.key() ?: return@launch
            val dollars = withContext(dispatchers.io) { openRouter.spentThisMonth(key) }
            insightsSpent.value = dollars?.let(InsightsSpent::Known) ?: InsightsSpent.NotKnown
        }
    }

    private fun forgetInsightsSpent() {
        askingSpent?.cancel()
        insightsSpent.value = InsightsSpent.Asked
    }

    private fun setCurrency(newCurrency: String) {
        val currency = AssetCode.unsafe(newCurrency)
        currencyCode.value = newCurrency

        viewModelScope.launch {
            val switched = withContext(dispatchers.io) {
                var missingRate: MissingRate? = null
                val saved = userWrites.save(R.string.msg_change_not_saved) {
                    missingRate = baseCurrencyAmountsUseCase.changeBaseCurrency(to = currency)
                }
                if (saved) {
                    val downloaded = syncExchangeRatesUseCase.sync(currency).isRight()
                    val missing = missingRate
                    if (missing != null) {
                        toaster.show(R.string.msg_amounts_not_converted, missing.from.code, missing.to.code)
                    } else if (!downloaded) {
                        toaster.show(R.string.msg_exchange_rates_not_downloaded)
                    }
                }
                saved
            }
            // The base currency stays as it was, and the screen shows it again.
            if (!switched) initializeCurrency()
        }
    }

    private fun exportToCSV(rootScreen: RootScreen) {
        rootScreen.createNewFile(
            "NivyExport_${
                timeProvider.localNow().getISOFormattedDateTime()
            }.csv"
        ) { fileUri ->
            viewModelScope.launch {
                exportCsvUseCase.exportToFile(outputFile = fileUri).fold(
                    ifLeft = { toaster.show(R.string.msg_export_failed) },
                    ifRight = { rootScreen.shareFile(fileUri, "text/csv") },
                )
            }
        }
    }

    private fun exportToZip(rootScreen: RootScreen) {
        rootScreen.createNewFile(
            "NivyBackup_${
                timeProvider.localNow().getISOFormattedDateTime()
            }.zip"
        ) { fileUri ->
            viewModelScope.launch(dispatchers.io) {
                progressState.value = true
                // The file provider can refuse the write, or the disk be full: whatever fails is
                // shown as the export having failed.
                @Suppress("TooGenericExceptionCaught")
                val exported = try {
                    backupDataUseCase.exportToFile(zipFileUri = fileUri)
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.e(e, "Backup export failed")
                    false
                }
                progressState.value = false

                if (exported) {
                    rememberBackup()
                    withContext(dispatchers.main) {
                        rootScreen.shareFile(fileUri, "application/zip")
                    }
                } else {
                    toaster.show(R.string.msg_export_failed)
                }
            }
        }
    }

    // The backup is saved, and to be shared, also when the phone has no room to note when.
    private suspend fun rememberBackup() {
        try {
            backupSettings.savedByHand(at = timeProvider.utcNow())
        } catch (e: IOException) {
            Timber.e(e, "When the backup was saved wasn't kept")
        }
    }

    // On once the first backup is saved to the folder picked: with none picked, or one that doesn't
    // take it, it stays off.
    private fun setWeeklyBackup(on: Boolean, rootScreen: RootScreen) {
        if (!on) {
            save { weeklyBackupUseCase.turnOff() }
            return
        }
        rootScreen.openFolder { folder ->
            viewModelScope.launch {
                progressState.value = true
                val turnedOn = weeklyBackupUseCase.turnOn(folder)
                progressState.value = false
                if (!turnedOn) toaster.show(R.string.msg_weekly_backup_not_saved)
            }
        }
    }

    private fun setTheme(theme: Theme) {
        save {
            appPreferences.setTheme(theme)
            currentTheme.value = theme
        }
    }

    private fun setLockApp(lock: Boolean) {
        lockApp.value = lock
        save(readAgain = ::initializeLockApp) { appPreferences.setAppLockEnabled(lock) }
    }

    private fun setLockDelay(delay: AppLockDelay) {
        lockDelay.value = delay
        save(readAgain = ::initializeLockApp) { appPreferences.setAppLockDelay(delay) }
    }

    private fun setShowNotifications(notificationsShow: Boolean, rootScreen: RootScreen) {
        if (notificationsShow && !phoneSettings.showsReminder()) phoneSettings.allowReminder(from = rootScreen)
        showNotifications.value = notificationsShow
        save(readAgain = ::initializeShowNotifications) { appPreferences.setShowNotifications(notificationsShow) }
    }

    private fun setTransfersAsIncomeExpense(setTransfersAsIncomeExpense: Boolean) {
        treatTransfersAsIncomeExpense.value = setTransfersAsIncomeExpense
        save(readAgain = ::initializeTransfersAsIncomeExpense) {
            appPreferences.setTransfersAsIncomeExpense(setTransfersAsIncomeExpense)
        }
    }

    private fun setStartDateOfMonth(startDate: Int) {
        save {
            startDayOfMonthUseCase.setStartDay(startDate)
            startDateOfMonth.intValue = startDate
        }
    }

    // Deletes everything and starts over, from onboarding; refused by the database, nothing is
    // deleted, and the app stays where it is.
    private fun deleteAllUserData() {
        viewModelScope.launch {
            if (userWrites.run(R.string.msg_change_not_saved) { deleteAllDataUseCase() }) {
                nav.resetBackStack()
                nav.navigateTo(OnboardingScreen)
            }
        }
    }
}
