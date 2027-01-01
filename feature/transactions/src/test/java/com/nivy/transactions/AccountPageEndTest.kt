package com.nivy.transactions

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** An account's page scrolled to its end: its last row is 24 dp above the phone's navigation bar. */
class AccountPageEndTest {
    private lateinit var root: RootForTest

    // From the last row to the bottom of the screen, on the last frame, in dp.
    private var underLastRow = 0f

    @get:Rule
    val paparazzi = measuringPaparazzi { frame ->
        val row = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).lastOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Coffee 1" }
        }
        if (row != null) underLastRow = (frame.height - row.positionInRoot.y - row.size.height) / PxPerDp.toFloat()
    }

    @Test
    fun `the last row is 24 dp above the navigation bar`() {
        // when
        paparazzi.gif(start = 0, end = 500, fps = 20) {
            root = LocalView.current as RootForTest
            LaunchedEffect(Unit) {
                withFrameNanos {}
                val list = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
                    .single { SemanticsActions.ScrollBy in it.config }
                checkNotNull(list.config[SemanticsActions.ScrollBy].action)(0f, 100_000f)
            }
            WithNavigationBar(height = 48.dp) {
                NivyPreview(timeProvider = PageSample.Today24) {
                    SamplePage(PageSample.State.copy(content = PageSample.Content.copy(history = Coffees)))
                }
            }
        }

        // then
        underLastRow shouldBe (24f + 48f plusOrMinus HalfPixel)
    }

    private companion object {
        // A coffee a day, more days than a screen shows.
        val Coffees = (12 downTo 1).flatMap { day ->
            val coffee = previewTransaction(
                type = TransactionType.EXPENSE,
                account = PageSample.Bank,
                amount = 3.8,
                time = Instant.parse("2026-11-%02dT08:00:00Z".format(day)),
                title = "Coffee $day",
                id = UUID(1, day.toLong()),
            )
            listOf(
                TransactionHistoryDateDivider(PageSample.nov(day), income = 0.0, expenses = 3.8),
                TransactionHistoryEntry(coffee),
            )
        }.toImmutableList()

        const val HalfPixel = 0.15f
    }
}
