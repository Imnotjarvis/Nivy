package com.nivy.settings

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.nivy.base.SaveHaptics
import com.nivy.base.Toaster
import com.nivy.base.model.AppLockDelay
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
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
    private val progressState = mutableStateOf(false)
    private val notificationsAllowed = mutableStateOf(false)
    private val hasScreenLock = mutableStateOf(true)
    private val showsReminder = mutableStateOf(true)

    // As they're stored, as that changes. Null until they're first read, for the two that a row opens under.
    private val lockApp = appPreferences.appLockEnabled.kept(until = null)
    private val lockDelay = appPreferences.appLockDelay.kept(until = AppLockDelay.Default)
    private val showNotifications = appPreferences.dailyReminder.kept(until = null)
    private val countTransfers = appPreferences.countTransfers.kept(until = false)
    private val startDay = appPreferences.monthStartDay.kept(until = 1)
    private val addsPayments = appPreferences.paymentsFromNotifications.kept(until = false)
    private val insightsKeyAdded = insightsSettings.keyAdded.kept(until = false)
    private val insightsModel = insightsSettings.model.kept(until = InsightsSettings.DefaultModel)
    private val weeklyBackup = backupSettings.weekly.kept(until = null)
    private val lastBackupAt = backupSettings.lastBackupAt.kept(until = null)

    // What Insights' key was charged this month, as last told, and the asking for it.
    private val insightsSpent = mutableStateOf<InsightsSpent>(InsightsSpent.Asked)
    private var askingSpent: Job? = null

    @Composable
    override fun uiState(): SettingsState {
        // The view model is the same one each time Settings shows, still holding what it showed last: what
        // the phone allows and the currency are this showing's once they're read again.
        var opened by remember { mutableStateOf(false) }
        // On another day too, as what's charged this month goes on.
        LaunchedEffect(LocalOutsideChanges.current) { askInsightsSpent() }
        LaunchedEffect(Unit) {
            onStart()
            opened = true
        }
        val keyAdded by insightsKeyAdded.collectAsState()
        val locks by lockApp.collectAsState()
        val reminds by showNotifications.collectAsState()

        return SettingsState(
            currencyCode = currencyCode.value,
            currentTheme = themeState.theme,
            lockApp = locks ?: false,
            lockDelay = lockDelay.collectAsState().value,
            showNotifications = reminds ?: true,
            // As it changes, from Home's eye too; from the first frame as the app already has it.
            hideAmounts = appPreferences.hideAmounts.collectAsState(initial = AmountPrivacy.hidden).value,
            amountsToHide = appPreferences.amountsToHide.collectAsState(initial = AmountPrivacy.groups).value
                .toImmutableSet(),
            treatTransfersAsIncomeExpense = countTransfers.collectAsState().value,
            startDateOfMonth = startDay.collectAsState().value,
            dateFormat = dateFormatState.format,
            numberFormat = AppNumberFormat.chosen,
            progressState = progressState.value,
            featuresOn = SettingFeature.entries.filter { it.across(it.flag.asEnabledState()) }.toImmutableSet(),
            // With the lock and the reminder that are drawn: a row that comes after would slide in.
            loaded = opened && locks != null && reminds != null,
            insightsKeyAdded = keyAdded,
            insightsModel = insightsModel.collectAsState().value,
            insightsSpent = if (keyAdded) insightsSpent.value else InsightsSpent.NoKey,
            weeklyBackup = weeklyBackup.collectAsState().value,
            lastBackupAt = lastBackupAt.collectAsState().value,
            paymentsFromNotifications = paymentsFromNotifications(),
            hasScreenLock = hasScreenLock.value,
            showsReminder = showsReminder.value,
        )
    }

    // Followed from the first time Settings shows, so that the next times have it from their first frame: a row
    // that came after would push down what Back finds.
    private fun <T> Flow<T>.kept(until: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.Lazily, until)

    @Composable
    private fun paymentsFromNotifications(): PaymentsFromNotifications? {
        if (!paymentReader.available) return null
        val on by addsPayments.collectAsState()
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
    }

    private suspend fun initializeCurrency() {
        currencyCode.value = currencyRepository.getBaseCurrency().code
    }

    override fun onEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.SetCurrency -> setCurrency(event.newCurrency)
            is SettingsEvent.ExportToCsv -> exportToCSV(event.rootScreen)
            is SettingsEvent.BackupData -> exportToZip(event.rootScreen)
            is SettingsEvent.SetWeeklyBackup -> setWeeklyBackup(event.on, event.rootScreen)
            // Saved; the root view model updates the theme the app is drawn in.
            is SettingsEvent.SetTheme -> save { appPreferences.setTheme(event.theme) }
            is SettingsEvent.SetLockApp -> save { appPreferences.setAppLockEnabled(event.lockApp) }
            is SettingsEvent.OpenScreenLock -> phoneSettings.openScreenLock(from = event.rootScreen)
            is SettingsEvent.SetLockDelay -> save { appPreferences.setAppLockDelay(event.delay) }
            is SettingsEvent.SetShowNotifications -> setShowNotifications(event.showNotifications, event.rootScreen)
            is SettingsEvent.AllowReminder -> phoneSettings.allowReminder(from = event.rootScreen)

            // Saved; the root view model hides or shows the amounts, and the balance widget is drawn again.
            is SettingsEvent.SetHideAmounts -> save { appPreferences.setHideAmounts(event.hide) }
            is SettingsEvent.SetAmountsToHide -> save { appPreferences.setAmountsToHide(event.groups) }

            is SettingsEvent.SetTransfersAsIncomeExpense -> save {
                appPreferences.setTransfersAsIncomeExpense(event.treatTransfersAsIncomeExpense)
            }

            is SettingsEvent.SetStartDateOfMonth -> save { startDayOfMonthUseCase.setStartDay(event.startDate) }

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

    private fun setShowNotifications(notificationsShow: Boolean, rootScreen: RootScreen) {
        if (notificationsShow && !phoneSettings.showsReminder()) phoneSettings.allowReminder(from = rootScreen)
        save { appPreferences.setShowNotifications(notificationsShow) }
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
