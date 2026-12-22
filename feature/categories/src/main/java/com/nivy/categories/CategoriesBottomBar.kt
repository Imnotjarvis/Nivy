package com.nivy.categories

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nivy.ui.R
import com.nivy.wallet.ui.theme.components.MainActionBar
import com.nivy.wallet.ui.theme.components.NivyButton

@Composable
internal fun BoxWithConstraintsScope.CategoriesBottomBar(
    onAddCategory: () -> Unit
) {
    MainActionBar {
        NivyButton(
            text = stringResource(R.string.add_category),
            iconStart = R.drawable.ic_plus
        ) {
            onAddCategory()
        }
    }
}
