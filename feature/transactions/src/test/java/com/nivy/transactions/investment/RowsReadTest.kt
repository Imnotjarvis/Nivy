package com.nivy.transactions.investment

import androidx.compose.runtime.Composable
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.nivy.base.model.AmountGroup
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import org.junit.After
import org.junit.Before
import org.junit.Rule
import java.util.Locale

/** A test of what TalkBack reads of a part of an investment's page, as of November 24, 2026. */
abstract class RowsReadTest {
    private lateinit var root: RootForTest
    private var rows = emptyList<String>()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        rows = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
            .map { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
            .filter { it.isNotEmpty() }
            .map { texts ->
                texts.map { it.text.replace('\u00A0', ' ') }.filter { it.isNotEmpty() }.joinToString(" | ")
            }
    }

    @Before
    fun setUp() = Locale.setDefault(Locale.US)

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
    }

    /** What it reads of a [part], what it reads together on a line, while the amounts of [hiding] are hidden. */
    protected fun rowsOf(hiding: Set<AmountGroup>? = null, part: @Composable () -> Unit): List<String> {
        AmountPrivacy.hidden = hiding != null
        AmountPrivacy.groups = hiding ?: AmountGroup.All
        paparazzi.unsafeUpdateConfig(phoneAt2x(height = Tall))
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            NivyPreview(timeProvider = Now) { part() }
        }
        return rows
    }

    private companion object {
        // 2,000 dp, in pixels: longer than any of these parts.
        const val Tall = 4_000
    }
}
