package com.nivy.importdata.csvimport

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivy.base.Toaster
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.backup.BackupDataUseCase
import com.nivy.data.backup.ImportResult
import com.nivy.domain.RootScreen
import com.nivy.importdata.usecase.CashewImportResult
import com.nivy.importdata.usecase.ImportCashewUseCase
import com.nivy.navigation.ImportScreen
import com.nivy.navigation.Navigation
import com.nivy.onboarding.viewmodel.OnboardingViewModel
import com.nivy.ui.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.roundToInt

private const val Percent = 100

/** Where the data comes from: the instructions, the import and its result follow it. */
enum class ImportSource { NIVY, CASHEW }

/**
 * Imports a Nivy backup or Cashew's data file; a CSV file has a page of its own, with its own view
 * model.
 */
@HiltViewModel
class ImportViewModel @Inject internal constructor(
    private val nav: Navigation,
    private val backupDataUseCase: BackupDataUseCase,
    private val importCashew: ImportCashewUseCase,
    private val dispatchers: DispatchersProvider,
    private val toaster: Toaster,
) : ViewModel() {
    var source by mutableStateOf(ImportSource.NIVY)
        private set

    var importStep by mutableStateOf(ImportStep.IMPORT_FROM)
        private set

    var importProgressPercent by mutableIntStateOf(0)
        private set

    var importResult by mutableStateOf<ImportResult?>(null)
        private set

    /** What Cashew's import brought besides the counts every import has, and what it left out. */
    var cashewResult by mutableStateOf<CashewImportResult?>(null)
        private set

    fun onBack() {
        when (importStep) {
            ImportStep.INSTRUCTIONS, ImportStep.RESULT -> importStep = ImportStep.IMPORT_FROM
            ImportStep.IMPORT_FROM, ImportStep.LOADING -> {
                // the first step leaves the screen; back is disabled while importing
            }
        }
    }

    fun uploadFile(context: Context) {
        (context as RootScreen).openFile { fileUri ->
            viewModelScope.launch {
                // From the start: the last import's 100% would show until this one says how far it is.
                importProgressPercent = 0
                importStep = ImportStep.LOADING
                val onProgress: suspend (Double) -> Unit = { progressPercent ->
                    withContext(dispatchers.main) {
                        importProgressPercent = (progressPercent * Percent).roundToInt()
                    }
                }
                if (source == ImportSource.CASHEW) {
                    val imported = importCashew.import(fileUri, onProgress)
                    cashewResult = imported
                    importResult = imported.result
                } else {
                    cashewResult = null
                    importResult = backupDataUseCase.importBackupFile(
                        backupFileUri = fileUri,
                        onProgress = onProgress,
                    )
                }
                importStep = ImportStep.RESULT
                importResult?.missingRate?.let {
                    toaster.show(R.string.msg_earlier_amounts_not_converted, it.from.code, it.to.code)
                }
            }
        }
    }

    fun chooseNivyBackup() = choose(ImportSource.NIVY)

    fun chooseCashew() = choose(ImportSource.CASHEW)

    private fun choose(source: ImportSource) {
        this.source = source
        importStep = ImportStep.INSTRUCTIONS
    }

    fun skip(
        screen: ImportScreen,
        onboardingViewModel: OnboardingViewModel
    ) {
        if (screen.launchedFromOnboarding) {
            onboardingViewModel.importSkip()
        }

        nav.back()
        resetState()
    }

    fun finish(
        screen: ImportScreen,
        onboardingViewModel: OnboardingViewModel
    ) {
        if (screen.launchedFromOnboarding) {
            // The wallet came in as well where an import before brought it, the same file's as a rule.
            val importSuccess = importResult?.succeeded == true || cashewResult?.isAgain == true
            onboardingViewModel.importFinished(
                success = importSuccess
            )
        }

        nav.back()
        resetState()
    }

    private fun resetState() {
        importStep = ImportStep.IMPORT_FROM
    }
}
