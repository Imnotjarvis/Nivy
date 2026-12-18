package com.nivy.settings

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nivy.base.model.AppLockDelay
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.ColorStrength
import com.nivy.base.model.DateDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.data.insights.InsightsSettings
import com.nivy.design.system.typography.numberLabelMedium
import com.nivy.navigation.rememberOnBack
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.rootScreen
import com.nivy.wallet.ui.theme.components.NivyToolbar
import com.nivy.wallet.ui.theme.modal.ChooseStartDateOfMonthModal
import com.nivy.wallet.ui.theme.modal.CurrencyModal
import com.nivy.wallet.ui.theme.modal.DeleteModal
import com.nivy.wallet.ui.theme.modal.ProgressModal
import com.nivy.wallet.ui.theme.modal.startDayOfMonthLine
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf

@ExperimentalFoundationApi
@Composable
fun BoxWithConstraintsScope.SettingsScreen() {
    val viewModel: SettingsViewModel = screenScopedViewModel()
    val uiState = viewModel.uiState()
    val rootScreen = rootScreen()

    UI(
        currencyCode = uiState.currencyCode,
        theme = uiState.currentTheme,
        lockApp = uiState.lockApp,
        loaded = uiState.loaded,
        lockDelay = uiState.lockDelay,
        showNotifications = uiState.showNotifications,
        hideCurrentBalance = uiState.hideCurrentBalance,
        hideIncome = uiState.hideIncome,
        progressState = uiState.progressState,
        treatTransfersAsIncomeExpense = uiState.treatTransfersAsIncomeExpense,
        startDateOfMonth = uiState.startDateOfMonth,
        dateFormat = uiState.dateFormat,
        featuresOn = uiState.featuresOn,
        insightsKeyAdded = uiState.insightsKeyAdded,
        insightsModel = uiState.insightsModel,
        onSetCurrency = {
            viewModel.onEvent(SettingsEvent.SetCurrency(it))
        },
        onSetTheme = {
            viewModel.onEvent(SettingsEvent.SetTheme(it))
        },
        onSetFeature = { feature, on ->
            viewModel.onEvent(SettingsEvent.SetFeature(feature, on))
        },
        onBackupData = {
            viewModel.onEvent(SettingsEvent.BackupData(rootScreen))
        },
        onExportToCSV = {
            viewModel.onEvent(SettingsEvent.ExportToCsv(rootScreen))
        },
        onSetLockApp = {
            viewModel.onEvent(SettingsEvent.SetLockApp(it))
        },
        onSetLockDelay = {
            viewModel.onEvent(SettingsEvent.SetLockDelay(it))
        },
        onSetShowNotifications = {
            viewModel.onEvent(SettingsEvent.SetShowNotifications(it))
        },
        onSetHideCurrentBalance = {
            viewModel.onEvent(SettingsEvent.SetHideCurrentBalance(it))
        },
        onSetHideIncome = {
            viewModel.onEvent(SettingsEvent.SetHideIncome(it))
        },
        onSetStartDateOfMonth = {
            viewModel.onEvent(SettingsEvent.SetStartDateOfMonth(it))
        },
        onSetTreatTransfersAsIncExp = {
            viewModel.onEvent(SettingsEvent.SetTransfersAsIncomeExpense(it))
        },
        onDeleteAllUserData = {
            viewModel.onEvent(SettingsEvent.DeleteAllUserData)
        },
        onSetDateFormat = {
            viewModel.onEvent(SettingsEvent.SetDateFormat(it))
        },
        onSetCornerRadius = {
            viewModel.onEvent(SettingsEvent.SetCornerRadius(it))
        },
        onSetMinimalColors = {
            viewModel.onEvent(SettingsEvent.SetMinimalColors(it))
        },
        onSetColorPalette = {
            viewModel.onEvent(SettingsEvent.SetColorPalette(it))
        },
        onSetColorStrength = {
            viewModel.onEvent(SettingsEvent.SetColorStrength(it))
        },
        onSetBottomBarStyle = {
            viewModel.onEvent(SettingsEvent.SetBottomBarStyle(it))
        },
        onSaveInsightsKey = {
            viewModel.onEvent(SettingsEvent.SaveInsightsKey(it))
        },
        onRemoveInsightsKey = {
            viewModel.onEvent(SettingsEvent.RemoveInsightsKey)
        },
        onSetInsightsModel = {
            viewModel.onEvent(SettingsEvent.SetInsightsModel(it))
        },
    )
}

/**
 * Settings: under the page's title, its sections, each a title and a panel (SettingsSections.kt),
 * and in it a row a setting, which opens its dialog or page, or is a switch.
 */
@ExperimentalFoundationApi
@Composable
@Suppress("LongMethod")
internal fun BoxWithConstraintsScope.UI(
    currencyCode: String,
    theme: Theme,
    lockApp: Boolean,
    onSetCurrency: (String) -> Unit,
    loaded: Boolean = true,
    lockDelay: AppLockDelay = AppLockDelay.Default,
    startDateOfMonth: Int = 1,
    dateFormat: DateDisplayFormat = DateDisplayFormat.Default,
    showNotifications: Boolean = true,
    hideCurrentBalance: Boolean = false,
    hideIncome: Boolean = false,
    progressState: Boolean = false,
    treatTransfersAsIncomeExpense: Boolean = false,
    featuresOn: ImmutableSet<SettingFeature> = persistentSetOf(),
    insightsKeyAdded: Boolean = false,
    insightsModel: String = InsightsSettings.DefaultModel,
    onSetTheme: (Theme) -> Unit = {},
    onSetFeature: (SettingFeature, Boolean) -> Unit = { _, _ -> },
    onBackupData: () -> Unit = {},
    onExportToCSV: () -> Unit = {},
    onSetLockApp: (Boolean) -> Unit = {},
    onSetLockDelay: (AppLockDelay) -> Unit = {},
    onSetShowNotifications: (Boolean) -> Unit = {},
    onSetTreatTransfersAsIncExp: (Boolean) -> Unit = {},
    onSetHideCurrentBalance: (Boolean) -> Unit = {},
    onSetHideIncome: (Boolean) -> Unit = {},
    onSetStartDateOfMonth: (Int) -> Unit = {},
    onDeleteAllUserData: () -> Unit = {},
    onSetDateFormat: (DateDisplayFormat) -> Unit = {},
    onSetCornerRadius: (Int?) -> Unit = {},
    onSetMinimalColors: (Boolean) -> Unit = {},
    onSetColorPalette: (ColorPalette) -> Unit = {},
    onSetColorStrength: (ColorStrength) -> Unit = {},
    onSetBottomBarStyle: (BottomBarStyle) -> Unit = {},
    onSaveInsightsKey: (String) -> Unit = {},
    onRemoveInsightsKey: () -> Unit = {},
    onSetInsightsModel: (String) -> Unit = {},
) {
    var currencyModalVisible by remember { mutableStateOf(false) }
    var chooseThemeVisible by remember { mutableStateOf(false) }
    var chooseStartDateOfMonthVisible by remember { mutableStateOf(false) }
    var chooseDateFormatVisible by remember { mutableStateOf(false) }
    var chooseLockDelayVisible by remember { mutableStateOf(false) }
    var chooseCornerRadiusVisible by remember { mutableStateOf(false) }
    var chooseColorsVisible by remember { mutableStateOf(false) }
    var chooseColorStrengthVisible by remember { mutableStateOf(false) }
    var chooseBottomBarStyleVisible by remember { mutableStateOf(false) }
    var insightsKeyVisible by remember { mutableStateOf(false) }
    var insightsModelVisible by remember { mutableStateOf(false) }
    var deleteAllDataModalVisible by remember { mutableStateOf(false) }
    var deleteAllDataModalFinalVisible by remember { mutableStateOf(false) }
    val onBack = rememberOnBack()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_lazy_column"),
        contentPadding = WindowInsets.navigationBars.asPaddingValues(),
    ) {
        stickyHeader {
            NivyToolbar(
                modifier = Modifier.statusBarsPadding(),
                onBack = { onBack() },
            ) {
                Spacer(Modifier.weight(1f))

                val rootScreen = rootScreen()
                Text(
                    text = "${rootScreen.buildVersionName} (${rootScreen.buildVersionCode})",
                    style = MaterialTheme.typography.numberLabelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                )

                Spacer(Modifier.width(32.dp))
            }
            // onboarding toolbar include paddingBottom 16.dp
        }

        item {
            Spacer(Modifier.height(8.dp))

            Text(
                modifier = Modifier.padding(start = 24.dp),
                text = stringResource(R.string.settings),
                style = MaterialTheme.typography.headlineSmall.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold
                )
            )
        }

        item {
            MoneyAndDatesSection(
                currencyCode = currencyCode,
                startDateOfMonth = startDateOfMonth,
                dateFormat = dateFormat,
                countTransfers = treatTransfersAsIncomeExpense,
                onChooseCurrency = { currencyModalVisible = true },
                onChooseStartDay = { chooseStartDateOfMonthVisible = true },
                onChooseDateFormat = { chooseDateFormatVisible = true },
                onSetCountTransfers = onSetTreatTransfersAsIncExp,
            )
        }

        item {
            AppearanceSection(
                theme = theme,
                featuresOn = featuresOn,
                onChooseTheme = { chooseThemeVisible = true },
                onChooseColors = { chooseColorsVisible = true },
                onChooseColorStrength = { chooseColorStrengthVisible = true },
                onChooseCornerRadius = { chooseCornerRadiusVisible = true },
                onChooseBottomBar = { chooseBottomBarStyleVisible = true },
                onSetFeature = onSetFeature,
            )
        }

        item {
            AddingTransactionsSection(featuresOn = featuresOn, onSetFeature = onSetFeature)
        }

        item {
            PrivacySection(
                lockApp = lockApp,
                loaded = loaded,
                lockDelay = lockDelay,
                hideCurrentBalance = hideCurrentBalance,
                hideIncome = hideIncome,
                onSetLockApp = onSetLockApp,
                onChooseLockDelay = { chooseLockDelayVisible = true },
                onSetHideCurrentBalance = onSetHideCurrentBalance,
                onSetHideIncome = onSetHideIncome,
            )
        }

        item {
            InsightsSection(
                keyAdded = insightsKeyAdded,
                model = insightsModel,
                onChooseKey = { insightsKeyVisible = true },
                onChooseModel = { insightsModelVisible = true },
            )
        }

        item {
            NotificationsSection(
                showNotifications = showNotifications,
                onSetShowNotifications = onSetShowNotifications,
            )
        }

        item {
            YourDataSection(
                onExportToCsv = onExportToCSV,
                onBackupData = onBackupData,
                onDeleteAllData = { deleteAllDataModalVisible = true },
            )
        }

        item {
            Spacer(modifier = Modifier.height(120.dp)) // last item spacer
        }
    }

    CurrencyModal(
        title = stringResource(R.string.set_currency),
        initialCurrency = NivyCurrency.fromCode(currencyCode),
        visible = currencyModalVisible,
        dismiss = { currencyModalVisible = false }
    ) {
        onSetCurrency(it)
    }

    ChooseThemeModal(
        visible = chooseThemeVisible,
        selected = theme,
        dismiss = { chooseThemeVisible = false },
        onSelect = onSetTheme,
    )

    ChooseStartDateOfMonthModal(
        visible = chooseStartDateOfMonthVisible,
        selectedStartDateOfMonth = startDateOfMonth,
        line = { startDayOfMonthLine(it) },
        dismiss = { chooseStartDateOfMonthVisible = false }
    ) {
        onSetStartDateOfMonth(it)
    }

    ChooseDateFormatModal(
        visible = chooseDateFormatVisible,
        selected = dateFormat,
        dismiss = { chooseDateFormatVisible = false },
        onSelect = onSetDateFormat,
    )

    ChooseLockDelayModal(
        visible = chooseLockDelayVisible,
        selected = lockDelay,
        dismiss = { chooseLockDelayVisible = false },
        onSelect = onSetLockDelay,
    )

    ChooseCornerRadiusModal(
        visible = chooseCornerRadiusVisible,
        dismiss = { chooseCornerRadiusVisible = false },
        onSet = onSetCornerRadius,
    )

    ChooseColorsModal(
        visible = chooseColorsVisible,
        dismiss = { chooseColorsVisible = false },
        onChoosePalette = onSetColorPalette,
        onChooseMinimal = { onSetMinimalColors(true) },
    )

    ChooseColorStrengthModal(
        visible = chooseColorStrengthVisible,
        dismiss = { chooseColorStrengthVisible = false },
        onSet = onSetColorStrength,
    )

    ChooseBottomBarStyleModal(
        visible = chooseBottomBarStyleVisible,
        dismiss = { chooseBottomBarStyleVisible = false },
        onChoose = onSetBottomBarStyle,
    )

    InsightsKeyModal(
        visible = insightsKeyVisible,
        keyAdded = insightsKeyAdded,
        dismiss = { insightsKeyVisible = false },
        onSave = onSaveInsightsKey,
        onRemove = onRemoveInsightsKey,
    )

    InsightsModelModal(
        visible = insightsModelVisible,
        model = insightsModel,
        dismiss = { insightsModelVisible = false },
        onSave = onSetInsightsModel,
    )

    DeleteModal(
        title = stringResource(R.string.delete_all_user_data_question),
        description = stringResource(
            R.string.delete_all_user_data_warning,
            stringResource(R.string.your_account)
        ),
        visible = deleteAllDataModalVisible,
        dismiss = { deleteAllDataModalVisible = false },
        onDelete = {
            deleteAllDataModalVisible = false
            deleteAllDataModalFinalVisible = true
        }
    )

    DeleteModal(
        title = stringResource(
            R.string.confirm_all_userd_data_deletion,
            stringResource(R.string.all_of_your_data)
        ),
        description = stringResource(R.string.final_deletion_warning),
        visible = deleteAllDataModalFinalVisible,
        dismiss = { deleteAllDataModalFinalVisible = false },
        onDelete = {
            onDeleteAllUserData()
        }
    )

    ProgressModal(
        title = stringResource(R.string.exporting_data),
        description = stringResource(R.string.exporting_data_description),
        visible = progressState
    )
}

@ExperimentalFoundationApi
@Preview
@Composable
private fun Preview(theme: Theme = Theme.LIGHT) {
    NivyPreview(theme) {
        UI(
            theme = Theme.AUTO,
            lockApp = false,
            currencyCode = "BGN",
            onSetCurrency = {}
        )
    }
}
