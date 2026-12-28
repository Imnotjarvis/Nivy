package com.nivy.wallet.ui.component.transaction

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.onTint
import com.nivy.design.system.colors.tintOver
import com.nivy.design.system.shapes.PillShape
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.IconSize
import com.nivy.wallet.ui.theme.components.NivyIcon

/**
 * "Left out", on a compact row's second line: a small pill as tall as its text, in the neutral
 * grey tint of the full card's chip, for a transaction left out of the statistics.
 */
@Composable
internal fun LeftOutPill(modifier: Modifier = Modifier) {
    val fill = Gray.tintOver(MaterialTheme.colorScheme.surfaceVariant)
    Text(
        modifier = modifier
            .background(fill, PillShape)
            .padding(horizontal = 8.dp),
        text = stringResource(R.string.left_out),
        style = MaterialTheme.typography.labelMedium.copy(
            color = Gray.onTint(fill),
            fontWeight = FontWeight.Bold,
        ),
        maxLines = 1,
    )
}

/**
 * "Left out" among a card's chips, with the statistics icon the editor's switch has: a neutral grey
 * tint, unlike an account's chip or a payment to come, as the transaction is paid and counted in
 * the balance as usual.
 */
@Composable
internal fun LeftOutChip(modifier: Modifier = Modifier) {
    val fill = Gray.tintOver(MaterialTheme.colorScheme.surfaceVariant)
    val content = Gray.onTint(fill)
    Row(
        modifier = modifier
            .heightIn(min = 32.dp)
            .background(fill, PillShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(12.dp))
        NivyIcon(icon = R.drawable.home_more_menu_reports, size = IconSize.Small, tint = content)
        Spacer(Modifier.width(8.dp))
        Text(
            modifier = Modifier.padding(vertical = 8.dp),
            text = stringResource(R.string.left_out),
            style = MaterialTheme.typography.labelMedium.copy(color = content, fontWeight = FontWeight.ExtraBold),
        )
        // As much room after the text as the other chips have.
        Spacer(Modifier.width(14.dp))
    }
}
