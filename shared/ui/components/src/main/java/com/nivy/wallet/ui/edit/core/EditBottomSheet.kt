package com.nivy.wallet.ui.edit.core

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.design.system.shapes.ShapeTop
import com.nivy.design.utils.consumeClicks
import com.nivy.design.utils.densityScope
import com.nivy.design.utils.hideKeyboard
import com.nivy.design.utils.isKeyboardVisible
import com.nivy.design.utils.keyboardHeight
import com.nivy.design.utils.lerp
import com.nivy.design.utils.rememberInteractionSource
import com.nivy.design.utils.uncoveredNavigationBar
import com.nivy.ui.R
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.theme.components.AccountsRow
import com.nivy.wallet.ui.theme.components.topOutline
import com.nivy.wallet.ui.theme.modal.edit.AmountModal
import com.nivy.wallet.ui.theme.modal.hiddenInForm
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.formatAlways
import com.nivy.wallet.utils.rememberSwipeListenerState
import com.nivy.wallet.utils.showsAsZero
import com.nivy.wallet.utils.springBounce
import com.nivy.wallet.utils.verticalSwipeListener
import java.util.UUID

private const val SWIPE_UP_EXPANDED_THRESHOLD = 200

@Suppress("LongParameterList", "ParameterNaming")
@Composable
fun BoxWithConstraintsScope.EditBottomSheet(
    initialTransactionId: UUID?,
    type: TransactionType,
    accounts: List<Account>,
    selectedAccount: Account?,
    toAccount: Account?,
    amount: Double,
    currency: String,
    amountModalShown: Boolean,
    setAmountModalShown: (Boolean) -> Unit,
    actionButton: @Composable () -> Unit,
    onAmountChanged: (Double) -> Unit,
    onSelectedAccountChanged: (Account) -> Unit,
    onToAccountChanged: (Account) -> Unit,
    onAddNewAccount: () -> Unit,
    modifier: Modifier = Modifier,
    convertedAmount: Double? = null,
    convertedAmountCurrencyCode: String? = null,
    onHeightChanged: (Dp) -> Unit = {},
    // An amount that can be left empty, as a quick add's: shown, and entered empty, as this.
    emptyAmount: String? = null,
) {
    val rootView = LocalView.current
    val keyboardShown = isKeyboardVisible()
    // Both follow the keyboard as it opens and closes, and the bar above it with it.
    val keyboardShownInsetDp = keyboardHeight()
    val navBarPadding = uncoveredNavigationBar()

    var bottomBarHeight by remember { mutableIntStateOf(0) }

    var internalExpanded by remember { mutableStateOf(true) }
    val expanded = internalExpanded && !keyboardShown

    val percentExpanded by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = springBounce()
    )
    val percentCollapsed = 1f - percentExpanded

    // The amount the keypad gave, also after a rotation. While the app hides its amounts that one shows,
    // as it was typed here, and any other is hidden: it was saved before, or filled in from what was.
    var typedAmount by rememberSaveable(initialTransactionId) { mutableStateOf<Double?>(null) }
    val untypedAmount = amount.takeUnless { it == typedAmount }
    val amountHidden = hiddenInForm(amount, saved = untypedAmount, currency = currency)

    // How high the sheet reaches above the navigation bar, for what should stay clear of it.
    val density = LocalDensity.current
    val navigationBar = WindowInsets.navigationBars.getBottom(density)
    Column(
        modifier = modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 24.dp)
            .onSizeChanged {
                onHeightChanged(with(density) { (it.height - navigationBar).coerceAtLeast(0).toDp() })
            }
            .clip(ShapeTop)
            .topOutline(MaterialTheme.colorScheme.surfaceVariant)
            .background(MaterialTheme.colorScheme.surface, ShapeTop)
            .verticalSwipeListener(
                sensitivity = SWIPE_UP_EXPANDED_THRESHOLD,
                state = rememberSwipeListenerState(),
                onSwipeUp = {
                    hideKeyboard(rootView)
                    internalExpanded = true
                },
                onSwipeDown = {
                    internalExpanded = false
                }
            )
            .consumeClicks(rememberInteractionSource())
    ) {
        // Accounts label
        val label = when (type) {
            TransactionType.INCOME -> stringResource(R.string.add_money_to)
            TransactionType.EXPENSE -> stringResource(R.string.pay_with)
            TransactionType.TRANSFER -> stringResource(R.string.from)
        }

        SheetHeader(
            percentExpanded = percentExpanded,
            label = label,
            type = type,
            accounts = accounts,
            selectedAccount = selectedAccount,
            toAccount = toAccount,
            onSelectedAccountChanged = onSelectedAccountChanged,
            onToAccountChanged = onToAccountChanged,
            onAddNewAccount = onAddNewAccount
        )

        val spacerAboveAmount = lerp(40, 16, percentCollapsed)
        Spacer(Modifier.height(spacerAboveAmount.dp))

        if (type == TransactionType.TRANSFER && percentExpanded < 1f) {
            TransferRowMini(
                percentCollapsed = percentCollapsed,
                fromAccount = selectedAccount,
                toAccount = toAccount,
                onSetExpanded = {
                    internalExpanded = true
                }
            )
        }

        Amount(
            type = type,
            amount = amount,
            currency = currency,
            label = label,
            account = selectedAccount,
            amountHidden = amountHidden,
            convertedAmountText = convertedAmount?.takeIf { type == TransactionType.TRANSFER }?.let { converted ->
                convertedAmountCurrencyCode?.let { convertedText(converted, currency = it, hidden = amountHidden) }
            },
            emptyAmount = emptyAmount,
            percentExpanded = percentExpanded,
            onShowAmountModal = {
                setAmountModalShown(true)
            },
            onAccountMiniClick = {
                hideKeyboard(rootView)
                internalExpanded = true
            },
        )

        Spacer(Modifier.height(lerp(20f, 8f, percentCollapsed).dp))
//
        // system stuff + keyboard padding
        Spacer(Modifier.height(densityScope { bottomBarHeight.toDp() }))
        Spacer(Modifier.height(keyboardShownInsetDp))
    }

    BottomBar(
        keyboardShown = keyboardShown,
        expanded = expanded,
        internalExpanded = internalExpanded,
        setInternalExpanded = {
            internalExpanded = it
        },
        setBottomBarHeight = {
            bottomBarHeight = it
        },

        keyboardShownInsetDp = keyboardShownInsetDp,
        navBarPadding = navBarPadding,

        actionButton = actionButton
    )

    val amountModalId = remember(initialTransactionId, amount) {
        UUID.randomUUID()
    }
    AmountModal(
        id = amountModalId,
        visible = amountModalShown,
        title = stringResource(R.string.account),
        currency = currency,
        initialAmount = amount.takeIf { it > 0 },
        header = {
            Spacer(Modifier.height(16.dp))

            AccountsRow(
                accounts = accounts,
                selectedAccount = selectedAccount,
                onSelectedAccountChanged = onSelectedAccountChanged,
                onAddNewAccount = onAddNewAccount,
                childrenTestTag = "amount_modal_account"
            )
        },
        emptyAmount = emptyAmount,
        dismiss = {
            setAmountModalShown(false)
        }
    ) { entered ->
        // Enter on a saved amount as it is types nothing: it stays hidden.
        if (untypedAmount == null || !(entered - untypedAmount).showsAsZero(NivyCurrency.fromCode(currency))) {
            typedAmount = entered
        }
        onAmountChanged(entered)
    }
}

// What a transfer arrives as, hidden with its amount, which it would tell.
private fun convertedText(amount: Double, currency: String, hidden: Boolean): String =
    if (hidden) amountAndCode(amount, currency) else "${amount.formatAlways(currency)} $currency"
