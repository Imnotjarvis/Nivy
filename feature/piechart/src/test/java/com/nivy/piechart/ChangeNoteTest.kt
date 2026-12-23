package com.nivy.piechart

import androidx.compose.runtime.withCompositionLocal
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.wordsOn
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.PeriodState
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.Locale

/** The grey line on how a month compares with the one before, as it's read on November 9, 2026. */
class ChangeNoteTest {
    private val phoneLanguage = Locale.getDefault()

    // For the app's words.
    @get:Rule
    val paparazzi = measuringPaparazzi {}

    @Before
    fun speakEnglish() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun speakPhoneLanguage() {
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `a finished month is told against the one before, by its whole name`() {
        note(86.0, month = "2026-09") shouldBe "86.00_EUR more than in September"
        note(-1_086.0, month = "2026-09") shouldBe "1,086.00_EUR less than in September"
    }

    @Test
    fun `a month of another year has its year`() {
        note(86.0, month = "2025-12") shouldBe "86.00_EUR more than in December_2025"
    }

    @Test
    fun `the running month is told against the same day`() {
        note(86.0, month = "2026-10", sameDay = "2026-10-09") shouldBe "86.00_EUR more than by Oct_9"
        note(-86.0, month = "2026-10", sameDay = "2026-10-09") shouldBe "86.00_EUR less than by Oct_9"
    }

    @Test
    fun `a month that starts on another day has no name to go by`() {
        note(86.0, month = "2026-08", startDay = 25) shouldBe "86.00_EUR more than the month before"
        note(-86.0, month = "2026-08", startDay = 25) shouldBe "86.00_EUR less than the month before"
        note(86.0, month = "2026-09", sameDay = "2026-10-10", startDay = 25) shouldBe
            "86.00_EUR more than by Oct_10"
    }

    // The line, with _ for the spaces it doesn't break at.
    private fun note(amount: Double, month: String, sameDay: String? = null, startDay: Int = 1): String {
        val change = ChangeFromBefore(amount, YearMonth.parse(month), sameDay?.let(LocalDate::parse))
        val periodState = PeriodState(November9).apply { setStartDayOfMonth(startDay) }
        return wordsOn(November9, paparazzi.context) {
            withCompositionLocal(LocalPeriodState provides periodState) { changeNote(change, "EUR") }
        }.replace('\u00A0', '_')
    }

    private companion object {
        val November9 = FixedTimeProvider(LocalDateTime.of(2026, 11, 9, 12, 0))
    }
}
