package com.nivy.paymentnotifications

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.nivy.design.utils.hideKeyboard
import com.nivy.design.utils.isKeyboardVisible
import com.nivy.design.utils.uncoveredNavigationBar
import com.nivy.ui.R
import com.nivy.wallet.ui.SearchInput
import com.nivy.wallet.ui.theme.components.BarRoom
import com.nivy.wallet.ui.theme.components.EmptyState
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogData
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet

/** Every app on the phone, or those the search finds, to pick one that isn't on the page. A tap closes it. */
@Composable
internal fun BoxWithConstraintsScope.PhoneAppsSheet(
    visible: Boolean,
    apps: ImmutableList<PhoneApp>,
    chosen: ImmutableSet<String>,
    dismiss: () -> Unit,
    onChoose: (PaymentAppsEvent.Choose) -> Unit,
) {
    // What's picked shows on the page: the sheet closes as it was.
    val ticked = dialogData(chosen, visible)

    NivyModal(
        visible = visible,
        dismiss = dismiss,
        // The rows are its action: only × at its foot.
        primaryAction = {},
        includeActionsRowPadding = false,
        scrollState = null,
    ) {
        // While the keyboard is open the list takes the title's room.
        val typing = isKeyboardVisible()
        if (!typing) {
            Spacer(Modifier.height(32.dp))
            ModalTitle(text = stringResource(R.string.payments_another_app))
        }
        Spacer(Modifier.height(if (typing) 24.dp else 16.dp))

        // Not composed while the sheet is closed, so it opens with nothing searched for.
        var search by remember { mutableStateOf(TextFieldValue()) }
        SearchInput(
            searchQueryTextFieldValue = search,
            hint = stringResource(R.string.payments_search_apps),
            sides = 24.dp,
            focus = false,
            showClearIcon = search.text.isNotEmpty(),
            onSetSearchQueryTextField = { search = it },
        )
        Spacer(Modifier.height(12.dp))

        val query = search.text.trim()
        val view = LocalView.current
        val found = remember(apps, query) { apps.filter { it.name.contains(query, ignoreCase = true) } }
        LazyColumn(
            modifier = Modifier.weight(1f),
            // What a new search finds is shown from its first.
            state = remember(query) { LazyListState() },
            contentPadding = PaddingValues(bottom = BarRoom + uncoveredNavigationBar()),
        ) {
            items(found, key = { it.packageName }) { app ->
                AppRow(
                    app = app,
                    chosen = app.packageName in ticked,
                    onChoose = {
                        hideKeyboard(view)
                        dismiss()
                        onChoose(it)
                    },
                )
            }
            if (found.isEmpty()) {
                item(key = "no_matches") {
                    EmptyState(
                        icon = R.drawable.ic_notransactions_l,
                        title = stringResource(R.string.no_matches),
                        text = stringResource(R.string.payments_no_matches_text),
                    )
                }
            }
        }
    }
}
