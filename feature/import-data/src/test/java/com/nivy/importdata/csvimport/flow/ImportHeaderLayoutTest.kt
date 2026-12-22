package com.nivy.importdata.csvimport.flow

import com.nivy.ui.testing.OpenedPageHeaderTest
import com.nivy.wallet.NivyPreview
import org.junit.Test

/** The import's arrow and title sit where every page's do, in onboarding too, with Skip at the end. */
class ImportHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `the header is where every page has it`() = assertHeader {
        NivyPreview { ImportFrom(launchedFromOnboarding = false) }
    }

    @Test
    fun `the header is where every page has it in onboarding`() = assertHeader {
        NivyPreview { ImportFrom(launchedFromOnboarding = true) }
    }
}
