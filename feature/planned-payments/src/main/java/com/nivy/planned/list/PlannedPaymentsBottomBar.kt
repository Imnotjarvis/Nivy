package com.nivy.planned.list

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.wallet.NivyPreview
import com.nivy.design.utils.navigationBarInset
import com.nivy.design.utils.toDensityDp
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.BackBottomBar
import com.nivy.wallet.ui.theme.components.NivyButton

@Composable
internal fun BoxWithConstraintsScope.PlannedPaymentsBottomBar(
    onClose: () -> Unit,
    bottomInset: Dp = navigationBarInset().toDensityDp(),
    onAdd: () -> Unit
) {
    // A back arrow and the main action in the accent, as on Quick adds and Categories.
    BackBottomBar(onBack = onClose, bottomInset = bottomInset) {
        NivyButton(
            text = stringResource(R.string.add_payment),
            iconStart = R.drawable.ic_plus
        ) {
            onAdd()
        }
    }
}

@Preview
@Composable
private fun PreviewBottomBar() {
    NivyPreview {
        PlannedPaymentsBottomBar(
            bottomInset = 16.dp,
            onAdd = {},
            onClose = {}
        )
    }
}
