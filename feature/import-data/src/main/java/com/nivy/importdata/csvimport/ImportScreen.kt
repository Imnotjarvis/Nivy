package com.nivy.importdata.csvimport

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nivy.data.backup.ImportResult
import com.nivy.importdata.csvimport.flow.ImportFrom
import com.nivy.importdata.csvimport.flow.ImportProcessing
import com.nivy.importdata.csvimport.flow.ImportResultUI
import com.nivy.importdata.csvimport.flow.instructions.ImportInstructions
import com.nivy.importdata.csvimport.flow.whileOn
import com.nivy.importdata.usecase.CashewImportResult
import com.nivy.navigation.ImportScreen
import com.nivy.navigation.PageStepBackHandler
import com.nivy.onboarding.viewmodel.OnboardingViewModel
import com.nivy.ui.R

@Composable
fun ImportCSVScreen(screen: ImportScreen) {
    val viewModel: ImportViewModel = viewModel()
    val onboardingViewModel: OnboardingViewModel = viewModel()

    // Past the first step, back returns to it (and does nothing while importing).
    PageStepBackHandler(enabled = viewModel.importStep != ImportStep.IMPORT_FROM) {
        viewModel.onBack()
    }
    val context = LocalContext.current

    UI(
        screen = screen,
        importStep = whileOn(screen, viewModel.importStep),
        importProgressPercent = viewModel.importProgressPercent,
        importResult = viewModel.importResult,
        source = viewModel.source,
        cashewResult = viewModel.cashewResult,

        onChooseNivyBackup = viewModel::chooseNivyBackup,
        onChooseCashew = viewModel::chooseCashew,
        onChooseFile = { viewModel.uploadFile(context) },
        onSkip = {
            viewModel.skip(
                screen = screen,
                onboardingViewModel = onboardingViewModel
            )
        },
        onFinish = {
            viewModel.finish(
                screen = screen,
                onboardingViewModel = onboardingViewModel
            )
        }
    )
}

@Composable
private fun UI(
    screen: ImportScreen,

    importStep: ImportStep,
    importProgressPercent: Int,
    importResult: ImportResult?,
    source: ImportSource = ImportSource.NIVY,
    cashewResult: CashewImportResult? = null,

    onChooseNivyBackup: () -> Unit = {},
    onChooseCashew: () -> Unit = {},
    onChooseFile: () -> Unit = {},
    onSkip: () -> Unit = {},
    onFinish: () -> Unit = {},
) {
    when (importStep) {
        ImportStep.IMPORT_FROM -> {
            ImportFrom(
                launchedFromOnboarding = screen.launchedFromOnboarding,
                onSkip = onSkip,
                onNivyBackup = onChooseNivyBackup,
                onCashew = onChooseCashew,
            )
        }

        ImportStep.INSTRUCTIONS -> {
            ImportInstructions(
                hasSkip = screen.launchedFromOnboarding,
                onSkip = onSkip,
                onChooseFile = onChooseFile,
                source = source,
            )
        }

        ImportStep.LOADING -> {
            ImportProcessing(
                progressPercent = importProgressPercent,
                title = when (source) {
                    ImportSource.NIVY -> R.string.importing_the_backup
                    ImportSource.CASHEW -> R.string.importing_the_cashew_file
                },
            )
        }

        ImportStep.RESULT -> {
            ImportResultUI(
                result = importResult!!,
                launchedFromOnboarding = screen.launchedFromOnboarding,
                cashew = cashewResult,
            ) {
                onFinish()
            }
        }
    }
}
