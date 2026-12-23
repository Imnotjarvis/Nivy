package com.nivy.wallet.ui.component.transaction

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.ui.previewAccount
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * A transfer's two accounts in a day's panel on a phone 360 dp wide, plain and in the accounts'
 * colors: side by side, and one over the other where the names are too long for that.
 */
@RunWith(TestParameterInjector::class)
class TransferAccountsPaparazziTest : PaparazziScreenshotTest() {
    private val bank = previewAccount("Main Bank", color = Palette.Blue, id = UUID(0, 10))
    private val savings = previewAccount("Savings", color = Palette.Purple1, id = UUID(0, 11))
    private val household = previewAccount("Joint household account", color = Palette.Orange, id = UUID(0, 12))
    private val rainyDays = previewAccount("Savings for a rainy day", color = Palette.Green, id = UUID(0, 13))

    @Test
    fun `snapshot two short names, then two long ones`(@TestParameter theme: PaparazziTheme) = snapshot(theme) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp)) {
            Column(
                // The panel of a phone 360 dp wide, 16 dp from each of its edges.
                modifier = Modifier
                    .width(328.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.large)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                listOf(bank to savings, household to rainyDays).forEach { (from, to) ->
                    TransferAccounts(from, to, accountColors = false)
                    TransferAccounts(from, to, accountColors = true)
                }
            }
        }
    }
}
