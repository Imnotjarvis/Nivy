package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.shapes.PillShape
import com.nivy.ui.R

/**
 * Skip, in grey at the end of an onboarding page's header, its word at the page's edge: the room a tap
 * lights up around it goes past it.
 */
@Composable
fun SkipButton(onSkip: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier
            .offset(x = 12.dp)
            .clip(PillShape)
            .clickable(role = Role.Button, onClick = onSkip)
            .heightIn(min = PageHeaderHeight)
            .wrapContentHeight()
            .padding(horizontal = 12.dp),
        text = stringResource(R.string.skip),
        style = MaterialTheme.typography.bodyLarge.copy(color = Gray, fontWeight = FontWeight.Bold),
    )
}
