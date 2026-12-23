package com.nivy.wallet.ui.component.transaction

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import java.util.UUID

/**
 * The list's rows fade and slide as they come and go. Animating them must leave the list as it is
 * laid out: a section's or a day's header keeps the room above and below it, so the animated list
 * at rest draws exactly what the list without animations draws, with full cards or compact rows.
 */
class TransactionsAtRestTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `the animated list at rest is drawn as the one without animations`() {
        for (compact in listOf(false, true)) {
            frames.clear()
            paparazzi.snapshot { HomeList(animated = false, compact = compact) }
            paparazzi.snapshot { HomeList(animated = true, compact = compact) }
            val (still, animated) = frames
            assertSameImage(still, animated, "compact = $compact")
        }
    }

    private fun assertSameImage(still: BufferedImage, animated: BufferedImage, case: String) {
        assertEquals("$case: size", still.width to still.height, animated.width to animated.height)
        val rows = (0 until still.height).filter { y ->
            (0 until still.width).any { x -> still.getRGB(x, y) != animated.getRGB(x, y) }
        }
        assertTrue(
            "$case: animated drew ${rows.size} of ${still.height} rows otherwise, from row ${rows.firstOrNull()}",
            rows.isEmpty(),
        )
    }

    // As on Home: room under what's over the list, then payments to come and two days of history.
    @Composable
    private fun HomeList(animated: Boolean, compact: Boolean) {
        NivyMaterial3Theme(dark = false) {
            NivyPreview(theme = Theme.LIGHT, timeProvider = FixedTime) {
                LazyColumn {
                    item { Spacer(Modifier.height(16.dp)) }
                    transactions(
                        baseData = AppBaseData("EUR", persistentListOf(Bank), persistentListOf()),
                        upcoming = DueSection(
                            trns = persistentListOf(Gym),
                            expanded = true,
                            stats = IncomeExpensePair(income = BigDecimal.ZERO, expense = BigDecimal("35")),
                        ),
                        overdue = null,
                        history = persistentListOf(
                            TransactionHistoryDateDivider(LocalDate.of(2026, 11, 6), income = 0.0, expenses = 12.4),
                            TransactionHistoryEntry(Lunch),
                            TransactionHistoryEntry(Bus),
                            TransactionHistoryDateDivider(LocalDate.of(2026, 11, 5), income = 0.0, expenses = 42.5),
                            TransactionHistoryEntry(Dinner),
                        ),
                        emptyStateTitle = "",
                        emptyStateText = "",
                        shouldShowAccountSpecificColorInTransactions = false,
                        onPayOrGet = {},
                        setUpcomingExpanded = {},
                        setOverdueExpanded = {},
                        compact = compact,
                        motion = if (animated) RowsMotion.Each else RowsMotion.Still,
                    )
                }
            }
        }
    }

    private companion object {
        val Bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR", id = UUID(0, 10))

        private fun expense(n: Long, title: String, amount: Double, at: String, settled: Boolean = true) =
            previewTransaction(
                type = TransactionType.EXPENSE,
                account = Bank,
                amount = amount,
                time = Instant.parse(at),
                settled = settled,
                title = title,
                id = UUID(0, n),
            )

        val Gym = expense(1, "Gym", 35.0, "2026-11-10T09:00:00Z", settled = false)
        val Lunch = expense(2, "Lunch", 8.9, "2026-11-06T12:00:00Z")
        val Bus = expense(3, "Bus ticket", 3.5, "2026-11-06T08:00:00Z")
        val Dinner = expense(4, "Dinner out", 42.5, "2026-11-05T20:00:00Z")

        /** November 7, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))
    }
}
