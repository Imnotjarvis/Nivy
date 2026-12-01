package com.nivy.reports.trends

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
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
import com.nivy.wallet.domain.pure.simulator.Pressure
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton

/**
 * What if: the saved simulations, each with its money pressure and what it changes in a year,
 * tapped to open it in the simulator; and the button into the simulator.
 */
@Composable
internal fun WhatIfPanel(simulations: List<SimulationSummary>, currency: String, onOpen: (SimulationId?) -> Unit) {
    val panel = MaterialTheme.colorScheme.surfaceVariant
    ChartPanel(title = stringResource(R.string.simulator_what_if), legend = {}) {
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
                value = change?.let { "${signed(it, currency)} $currency" }.orEmpty(),
                valueColor = if (change != null && change < 0) expenseRed(panel) else incomeGreen(panel),
            )
        }
        if (simulations.any { it.yearChange != null }) {
            Spacer(Modifier.height(4.dp))
            Text(
                modifier = Modifier.padding(horizontal = 8.dp),
                text = stringResource(R.string.trends_what_if_in_a_year),
                style = MaterialTheme.typography.labelSmall.copy(color = Gray),
            )
        }
        Spacer(Modifier.height(16.dp))
        NivyOutlinedButton(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("trends_open_simulator"),
            text = stringResource(R.string.trends_open_simulator),
            iconStart = R.drawable.ic_vue_edu_calculator,
            solidBackground = true,
        ) { onOpen(null) }
    }
}

@Composable
@ReadOnlyComposable
private fun pressureName(pressure: Pressure): String = stringResource(
    when (pressure) {
        Pressure.Low -> R.string.simulator_pressure_low
        Pressure.Moderate -> R.string.simulator_pressure_moderate
        Pressure.High -> R.string.simulator_pressure_high
    }
)
