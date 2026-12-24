package com.nivy.planned.list

import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewPlannedPaymentRule
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/** A plan changed to repeat, or not to, can be in both sections while the page reloads them. */
class PlanInBothSectionsTest {
    private var root: RootForTest? = null
    private var texts: List<String> = emptyList()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        texts = root?.semanticsOwner?.getAllSemanticsNodes(mergingEnabled = false).orEmpty()
            .flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
    }

    @Test
    fun `a plan in both sections is a row in each`() {
        // when
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT, timeProvider = FixedTime) {
                root = LocalView.current as RootForTest
                PlannedPaymentsLazyColumn(
                    header = {},
                    currency = "EUR",
                    categories = persistentListOf(),
                    accounts = persistentListOf(Bank),
                    oneTime = persistentListOf(listed(Gym)),
                    oneTimeIncome = 0.0,
                    oneTimeExpenses = 35.0,
                    recurring = persistentListOf(listed(Gym)),
                    recurringIncome = 0.0,
                    recurringExpenses = 35.0,
                    oneTimeExpanded = true,
                    recurringExpanded = true,
                    setOneTimeExpanded = {},
                    setRecurringExpanded = {},
                )
            }
        }

        // then: with the same key twice, the list would have thrown
        texts.count { it == "Gym" } shouldBe 2
    }

    private companion object {
        /** November 16, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 16, 12, 0))

        val Bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR", id = UUID(0, 10))
        val Gym = previewPlannedPaymentRule(
            account = Bank.id,
            title = "Gym",
            category = null,
            amount = 35.0,
            startDate = Instant.parse("2026-12-01T12:00:00Z"),
            type = TransactionType.EXPENSE,
        )
    }
}
