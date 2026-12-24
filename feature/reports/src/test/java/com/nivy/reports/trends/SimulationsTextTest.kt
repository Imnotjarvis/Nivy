package com.nivy.reports.trends

import app.cash.paparazzi.Paparazzi
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.ui.testing.runComposeTest
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/** How many simulations the months ahead come from, as the chart's legend says it. */
class SimulationsTextTest {
    private val phoneLanguage = Locale.getDefault()

    @get:Rule
    val paparazzi = Paparazzi()

    @After
    fun tearDown() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `their thousands are set apart as the phone's language does, or as it's chosen`() {
        text(Locale.US, NumberDisplayFormat.PHONE) shouldBe "2,000 simulations"
        text(Locale.GERMANY, NumberDisplayFormat.PHONE) shouldBe "2.000 simulations"
        text(Locale.US, NumberDisplayFormat.COMMA) shouldBe "2.000 simulations"
        text(Locale.GERMANY, NumberDisplayFormat.POINT) shouldBe "2,000 simulations"
    }

    private fun text(language: Locale, format: NumberDisplayFormat): String {
        Locale.setDefault(language)
        AppNumberFormat.chosen = format
        var said = ""
        runComposeTest(present = { simulationsText(2_000) }, context = paparazzi.context) { said = this }
        return said
    }
}
