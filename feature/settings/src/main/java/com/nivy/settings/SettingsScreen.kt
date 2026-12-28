package com.nivy.settings

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nivy.design.system.typography.numberLabelMedium
import com.nivy.navigation.rememberOnBack
import com.nivy.navigation.screenScopedViewModel
import com.nivy.ui.R
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.rootScreen
import com.nivy.wallet.ui.theme.components.PageEnd
import com.nivy.wallet.ui.theme.components.PageHeader
import com.nivy.wallet.ui.theme.modal.ChooseStartDateOfMonthModal
import com.nivy.wallet.ui.theme.modal.CurrencyModal
import com.nivy.wallet.ui.theme.modal.DeleteModal
import com.nivy.wallet.ui.theme.modal.ProgressModal
import com.nivy.wallet.ui.theme.modal.startDayOfMonthLine

@Composable
fun BoxWithConstraintsScope.SettingsScreen() {
    val viewModel: SettingsViewModel = screenScopedViewModel()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onShown() }
    UI(state = viewModel.uiState(), onEvent = viewModel::onEvent)
}

/**
 * Settings: under the page's title, its sections, each a title and a panel (SettingsSections.kt),
 * and in it a row a setting, which opens its dialog or page, or is a switch.
 */
@Composable
@Suppress("LongMethod")
internal fun BoxWithConstraintsScope.UI(state: SettingsState, onEvent: (SettingsEvent) -> Unit) {
    var currencyModalVisible by remember { mutableStateOf(false) }
    var chooseThemeVisible by remember { mutableStateOf(false) }
    var chooseStartDateOfMonthVisible by remember { mutableStateOf(false) }
    var chooseDateFormatVisible by remember { mutableStateOf(false) }
    var chooseNumberFormatVisible by remember { mutableStateOf(false) }
    var chooseLockDelayVisible by remember { mutableStateOf(false) }
    var chooseAmountsToHideVisible by remember { mutableStateOf(false) }
    var chooseCornerRadiusVisible by remember { mutableStateOf(false) }
    var chooseColorsVisible by remember { mutableStateOf(false) }
    var chooseColorStrengthVisible by remember { mutableStateOf(false) }
    var chooseBottomBarStyleVisible by remember { mutableStateOf(false) }
    var chooseGlassVisible by remember { mutableStateOf(false) }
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
        item {
            PageHeader(
                modifier = Modifier.statusBarsPadding(),
                title = stringResource(R.string.settings),
                onBack = onBack,
            ) {
                val rootScreen = rootScreen()
                Text(
                    text = "${rootScreen.buildVersionName} (${rootScreen.buildVersionCode})",
                    // On a narrow phone the build goes under the version, both at the page's edge.
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.numberLabelMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        item {
            MoneyAndDatesSection(
                state = state,
                onEvent = onEvent,
                onChooseCurrency = { currencyModalVisible = true },
                onChooseStartDay = { chooseStartDateOfMonthVisible = true },
                onChooseDateFormat = { chooseDateFormatVisible = true },
                onChooseNumberFormat = { chooseNumberFormatVisible = true },
            )
        }

        item {
            AppearanceSection(
                state = state,
                onEvent = onEvent,
                onChooseTheme = { chooseThemeVisible = true },
                onChooseColors = { chooseColorsVisible = true },
                onChooseColorStrength = { chooseColorStrengthVisible = true },
                onChooseCornerRadius = { chooseCornerRadiusVisible = true },
                onChooseBottomBar = { chooseBottomBarStyleVisible = true },
                onChooseGlass = { chooseGlassVisible = true },
            )
        }

        item { AddingTransactionsSection(state, onEvent) }

        item {
            PrivacySection(
                state = state,
                onEvent = onEvent,
                onChooseLockDelay = { chooseLockDelayVisible = true },
                onChooseAmountsToHide = { chooseAmountsToHideVisible = true },
            )
        }

        item {
            InsightsSection(
                keyAdded = state.insightsKeyAdded,
                model = state.insightsModel,
                spent = state.insightsSpent,
                onChooseKey = { insightsKeyVisible = true },
                onChooseModel = { insightsModelVisible = true },
            )
        }

        item { NotificationsSection(state, onEvent) }

        item { YourDataSection(state, onEvent, onDeleteAllData = { deleteAllDataModalVisible = true }) }

        item {
            Spacer(Modifier.height(PageEnd))
        }
    }

    CurrencyModal(
        title = stringResource(R.string.set_currency),
        initialCurrency = NivyCurrency.fromCode(state.currencyCode),
        visible = currencyModalVisible,
        dismiss = { currencyModalVisible = false }
    ) {
        onEvent(SettingsEvent.SetCurrency(it))
    }

    ChooseThemeModal(
        visible = chooseThemeVisible,
        selected = state.currentTheme,
        dismiss = { chooseThemeVisible = false },
        onSelect = { onEvent(SettingsEvent.SetTheme(it)) },
    )

    ChooseStartDateOfMonthModal(
        visible = chooseStartDateOfMonthVisible,
        selectedStartDateOfMonth = state.startDateOfMonth,
        line = { startDayOfMonthLine(it) },
        dismiss = { chooseStartDateOfMonthVisible = false }
    ) {
        onEvent(SettingsEvent.SetStartDateOfMonth(it))
    }

    ChooseDateFormatModal(
        visible = chooseDateFormatVisible,
        selected = state.dateFormat,
        dismiss = { chooseDateFormatVisible = false },
        onSelect = { onEvent(SettingsEvent.SetDateFormat(it)) },
    )

    ChooseNumberFormatModal(
        visible = chooseNumberFormatVisible,
        selected = state.numberFormat,
        dismiss = { chooseNumberFormatVisible = false },
        onSelect = { onEvent(SettingsEvent.SetNumberFormat(it)) },
    )

    ChooseLockDelayModal(
        visible = chooseLockDelayVisible,
        selected = state.lockDelay,
        dismiss = { chooseLockDelayVisible = false },
        onSelect = { onEvent(SettingsEvent.SetLockDelay(it)) },
    )

    AmountsToHideModal(
        visible = chooseAmountsToHideVisible,
        hidden = state.amountsToHide,
        dismiss = { chooseAmountsToHideVisible = false },
        onChange = { onEvent(SettingsEvent.SetAmountsToHide(it)) },
    )

    ChooseCornerRadiusModal(
        visible = chooseCornerRadiusVisible,
        dismiss = { chooseCornerRadiusVisible = false },
        onSet = { onEvent(SettingsEvent.SetCornerRadius(it)) },
    )

    ChooseColorsModal(
        visible = chooseColorsVisible,
        dismiss = { chooseColorsVisible = false },
        onChoosePalette = { onEvent(SettingsEvent.SetColorPalette(it)) },
        onChooseMinimal = { onEvent(SettingsEvent.SetMinimalColors) },
    )

    ChooseColorStrengthModal(
        visible = chooseColorStrengthVisible,
        dismiss = { chooseColorStrengthVisible = false },
        onSet = { onEvent(SettingsEvent.SetColorStrength(it)) },
    )

    ChooseBottomBarStyleModal(
        visible = chooseBottomBarStyleVisible,
        dismiss = { chooseBottomBarStyleVisible = false },
        onChoose = { onEvent(SettingsEvent.SetBottomBarStyle(it)) },
    )

    ChooseGlassModal(
        visible = chooseGlassVisible,
        dismiss = { chooseGlassVisible = false },
        onSet = { onEvent(SettingsEvent.SetGlass(it)) },
    )

    InsightsKeyModal(
        visible = insightsKeyVisible,
        keyAdded = state.insightsKeyAdded,
        dismiss = { insightsKeyVisible = false },
        onSave = { onEvent(SettingsEvent.SaveInsightsKey(it)) },
        onRemove = { onEvent(SettingsEvent.RemoveInsightsKey) },
    )

    InsightsModelModal(
        visible = insightsModelVisible,
        model = state.insightsModel,
        dismiss = { insightsModelVisible = false },
        onSave = { onEvent(SettingsEvent.SetInsightsModel(it)) },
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
            onEvent(SettingsEvent.DeleteAllUserData)
        }
    )

    ProgressModal(
        title = stringResource(R.string.exporting_data),
        description = stringResource(R.string.exporting_data_description),
        visible = state.progressState
    )
}
