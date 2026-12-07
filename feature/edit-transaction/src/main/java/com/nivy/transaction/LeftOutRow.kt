package com.nivy.transaction

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.NivyIcon
import com.nivy.wallet.ui.theme.components.NivySwitch

/**
 * Leaves the transaction out of the statistics, still counted in the balance: in the form of the
 * "Created on" block above it, 12 dp under it, its switch on the right, the whole of it toggling
 * the switch.
 */
@Composable
internal fun LeftOutRow(
    leftOut: Boolean,
    onLeftOutChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .padding(start = 16.dp, top = 12.dp, end = 16.dp)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
            .toggleable(value = leftOut, role = Role.Switch, onValueChange = onLeftOutChange)
            .testTag("editor_left_out")
            .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // In the 32 dp the calendar above is drawn in, as big to the eye.
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            NivyIcon(icon = R.drawable.home_more_menu_reports, modifier = Modifier.size(22.dp))
        }

        Spacer(Modifier.width(8.dp))

        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.leave_out_of_statistics),
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Text(
                text = stringResource(R.string.leave_out_of_statistics_description),
                style = MaterialTheme.typography.bodyMedium.copy(color = Gray),
            )
        }

        Spacer(Modifier.width(12.dp))

        NivySwitch(enabled = leftOut, onEnabledChange = null)
    }
}
