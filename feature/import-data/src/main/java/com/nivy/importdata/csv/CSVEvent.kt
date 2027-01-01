package com.nivy.importdata.csv

import android.net.Uri
import com.nivy.onboarding.viewmodel.OnboardingViewModel

sealed interface CSVEvent {
    data class FilePicked(val uri: Uri) : CSVEvent

    /** A field's column chosen, or let go, and how it's read. */
    data class MapColumn(val field: CSVField, val column: CSVColumn) : CSVEvent

    data object Continue : CSVEvent

    /** The page was left: after a result, it starts over the next time it's opened. */
    data class Left(
        val launchedFromOnboarding: Boolean,
        val onboardingViewModel: OnboardingViewModel
    ) : CSVEvent

    data class FinishImport(
        val launchedFromOnboarding: Boolean,
        val onboardingViewModel: OnboardingViewModel
    ) : CSVEvent
}
