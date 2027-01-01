package com.nivy.budgets.buckets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.budgets.SampleSplit
import com.nivy.budgets.SampleToday
import com.nivy.data.preferences.BucketsSettings
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.split.Bills
import com.nivy.wallet.domain.pure.split.Investments
import com.nivy.wallet.domain.pure.split.MonthSplit
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The buckets' sheet's bar of the split, on the sheet's color, as wide as a phone's sheet: what's
 * under it stays inside the sheet's sides, wrapping rather than being cut. In light and dark, in
 * both color modes.
 */
@RunWith(TestParameterInjector::class)
class SplitBarPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    // The sample as it's saved: a salary of 2,000 and 400 set aside.
    private val saved = BucketsDraft(BucketsSettings(salary = 2000.0, setAside = 400.0))

    @Test
    fun `snapshot the bar with nothing edited`() {
        scene(Phone, SampleSplit, saved)
    }

    @Test
    fun `snapshot the bar with more set aside`() {
        scene(Phone, SampleSplit, saved.change { copy(setAside = 500.0) })
    }

    // Six-digit amounts a day on a narrow phone, edited: the first text takes a second line.
    @Test
    fun `snapshot the bar with long amounts on a narrow phone`() {
        val big = SampleSplit.copy(
            salary = 6_500_000.0,
            bills = Bills(paid = 1_465_000.0, due = SampleSplit.bills.due),
            investments = Investments(moved = 1_300_000.0, planned = 0.0, accounts = persistentListOf("Broker")),
            setAside = 1_300_000.0,
        )
        scene(NarrowPhone, big, BucketsDraft(BucketsSettings(salary = 6_500_000.0, setAside = 1_400_000.0)))
    }

    @Test
    fun `snapshot the bar on the month's last day`() {
        scene(Phone, SampleSplit.copy(spentByDay = List(30) { 10.0 }.toImmutableList()), saved)
    }

    @Test
    fun `snapshot the bar with more set aside than is left`() {
        scene(Phone, SampleSplit, saved.change { copy(setAside = 1500.0) })
    }

    private fun scene(width: Dp, split: MonthSplit, draft: BucketsDraft) {
        val figures = requireNotNull(splitBar(split, draft))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = SampleToday,
            ) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 24.dp)) {
                    Box(
                        Modifier
                            .width(width)
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(vertical = 24.dp)
                    ) {
                        SplitBar(figures, "EUR")
                    }
                }
            }
        }
    }
}

private val Phone = 360.dp
private val NarrowPhone = 320.dp
