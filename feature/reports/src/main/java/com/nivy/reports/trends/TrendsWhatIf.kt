package com.nivy.reports.trends

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.data.model.SimulationId
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.domain.usecase.simulator.SimulationSummary
import com.nivy.ui.R
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.pressureName
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.signedAmount

/**
 * What if: the saved simulations, each with its money pressure and what it changes in a year,
 * tapped to open it in the simulator; and the button into the simulator. The legend, over the
 * changes, says what they are.
 */
@Composable
internal fun WhatIfPanel(simulations: List<SimulationSummary>, currency: String, onOpen: (SimulationId?) -> Unit) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    ChartPanel(
        title = stringResource(R.string.simulator_what_if),
        legend = {
            if (simulations.any { it.yearChange != null }) LegendText(stringResource(R.string.trends_what_if_in_a_year))
        },
    ) {
        Text(
            modifier = Modifier.padding(horizontal = 8.dp),
            text = stringResource(R.string.trends_what_if_note),
            style = MaterialTheme.typography.labelMedium.copy(color = Gray),
        )
        simulations.forEach { simulation ->
            Spacer(Modifier.height(12.dp))
            val change = simulation.yearChange
            InfoRow(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.large)
                    .clickable { onOpen(simulation.id) }
                    .padding(vertical = 4.dp),
                title = simulation.name,
                note = simulation.pressure?.let { stringResource(R.string.trends_what_if_pressure, pressureName(it)) },
                value = change?.let { "${signedAmount(it, currency)} $currency" }.orEmpty(),
                valueColor = when {
                    AmountPrivacy.hidesSign(AmountKind.Mixed) -> MaterialTheme.colorScheme.onSurface
                    change != null && change < 0 -> expenseRed(panel)
                    else -> incomeGreen(panel)
                },
                wrapsTitle = true,
            )
        }
        Spacer(Modifier.height(16.dp))
        NivyOutlinedButton(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("trends_open_simulator"),
            text = stringResource(R.string.trends_open_simulator),
            iconStart = R.drawable.ic_calculator,
            solidBackground = true,
        ) { onOpen(null) }
    }
}
