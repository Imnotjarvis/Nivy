package com.nivy.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.base.model.AmountGroup
import com.nivy.design.system.motion.SwapInPlace
import com.nivy.ui.R
import com.nivy.wallet.ui.component.SettingSwitchRow
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.SheetLine

/** The groups hidden as the settings show them: "Everything", "Balances" or "All but balances". */
@Composable
@ReadOnlyComposable
internal fun Set<AmountGroup>.label(): String = stringResource(
    when (size) {
        AmountGroup.All.size -> R.string.hides_everything
        1 -> single().title
        else -> (AmountGroup.All - this).first().allBut
    }
)

/**
 * Which amounts the eye on Home hides, and Hide amounts with it: a switch for each group, on while it's
 * one of those [hidden], saved as it's turned. The last one on can't be turned off, or the eye would hide
 * nothing. Under them, in grey, what still tells an amount, or what hides with them.
 */
@Composable
internal fun BoxWithConstraintsScope.AmountsToHideModal(
    visible: Boolean,
    hidden: Set<AmountGroup>,
    dismiss: () -> Unit,
    onChange: (Set<AmountGroup>) -> Unit,
) {
    NivyModal(visible = visible, dismiss = dismiss, primaryAction = { }) {
        Spacer(Modifier.height(32.dp))
        ModalTitle(text = stringResource(R.string.what_the_eye_hides))
        Spacer(Modifier.height(16.dp))

        val groups = AmountGroup.entries
        groups.forEachIndexed { index, group ->
            SettingSwitchRow(
                icon = group.icon,
                name = stringResource(group.title),
                description = stringResource(group.description),
                on = group in hidden,
                enabled = hidden != setOf(group),
                piece = PanelPiece(first = index == 0, last = index == groups.lastIndex),
                onChange = { on -> onChange(if (on) hidden + group else hidden - group) },
            )
        }

        SwapInPlace(note(hidden), Modifier.fillMaxWidth()) { note ->
            if (note != null) {
                Spacer(Modifier.height(16.dp))
                SheetLine(stringResource(note))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// With everything hidden there's nothing to say.
@StringRes
private fun note(hidden: Set<AmountGroup>): Int? = when {
    AmountGroup.BALANCES !in hidden -> R.string.hides_balances_show
    hidden != AmountGroup.All -> R.string.hides_percentages_too
    else -> null
}

@get:DrawableRes
private val AmountGroup.icon: Int
    get() = when (this) {
        AmountGroup.BALANCES -> R.drawable.ic_accounts
        AmountGroup.INCOME -> R.drawable.ic_income
        AmountGroup.SPENDING -> R.drawable.ic_expense
    }

@get:StringRes
private val AmountGroup.title: Int
    get() = when (this) {
        AmountGroup.BALANCES -> R.string.hides_balances
        AmountGroup.INCOME -> R.string.hides_income
        AmountGroup.SPENDING -> R.string.hides_spending
    }

@get:StringRes
private val AmountGroup.description: Int
    get() = when (this) {
        AmountGroup.BALANCES -> R.string.hides_balances_description
        AmountGroup.INCOME -> R.string.hides_income_description
        AmountGroup.SPENDING -> R.string.hides_spending_description
    }

// What's hidden while this group is the one that shows.
@get:StringRes
private val AmountGroup.allBut: Int
    get() = when (this) {
        AmountGroup.BALANCES -> R.string.hides_all_but_balances
        AmountGroup.INCOME -> R.string.hides_all_but_income
        AmountGroup.SPENDING -> R.string.hides_all_but_spending
    }
