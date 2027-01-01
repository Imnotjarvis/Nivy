package com.nivy.wallet.ui.theme.modal.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.wallet.ui.NivyColorPicker
import com.nivy.wallet.ui.displayName
import com.nivy.wallet.ui.iconName
import com.nivy.wallet.utils.isNotNullOrBlank
import com.nivy.design.utils.selectEndTextFieldValue
import com.nivy.ui.R
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Palette
import com.nivy.wallet.ui.theme.components.NivyCheckboxWithText
import com.nivy.wallet.ui.theme.components.NivyOutlinedButton
import com.nivy.wallet.ui.theme.components.SectionTitle
import com.nivy.wallet.ui.theme.modal.ChooseIconModal
import com.nivy.wallet.ui.theme.modal.CurrencyModal
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.ui.theme.modal.dialogData
import com.nivy.wallet.ui.theme.modal.ModalAddSave
import com.nivy.wallet.ui.theme.modal.ModalAmountSection
import com.nivy.wallet.ui.theme.modal.ModalTitle
import androidx.compose.foundation.layout.fillMaxWidth
import com.nivy.base.model.AccountType
import com.nivy.wallet.ui.theme.components.ListItem
import com.nivy.wallet.ui.theme.components.ListItemFlowRow
import com.nivy.wallet.utils.AmountKind
import java.util.UUID
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect

/**
 * @property creditCards the account's credit cards, edited with it; null where the dialog doesn't
 * show them.
 * @property asksCurrencyChange whether another currency asks first: the account has amounts, which keep
 * their numbers in it.
 * @property loanCurrencies the currencies of the payments its loans have from other accounts, and of the
 * loans on others its own payments go to: a payment counts at a rate where they aren't the account's.
 */
data class AccountModalData(
    val account: Account?,
    val baseCurrency: String,
    val balance: Double,
    val creditCards: List<CreditCard>? = emptyList(),
    val adjustBalanceMode: Boolean = false,
    val autoFocusKeyboard: Boolean = true,
    val asksCurrencyChange: Boolean = false,
    val loanCurrencies: Set<String> = emptySet(),
    val id: UUID = UUID.randomUUID()
)

/**
 * An account's dialog, for a new one or to edit it. While its page is [saving] what's in it, Save does nothing:
 * it doesn't ask again what was just answered.
 */
// The dialog's fields share its state; split up, each piece would take most of it as parameters.
@Suppress("LongMethod")
@Composable
fun BoxWithConstraintsScope.AccountModal(
    modal: AccountModalData?,
    onCreateAccount: (CreateAccountData) -> Unit,
    onEditAccount: (Account, balance: Double, creditCards: List<CreditCard>?) -> Unit,
    modifier: Modifier = Modifier,
    saving: Boolean = false,
    dismiss: () -> Unit,
) {
    // Closing clears the data: the dialog keeps showing the last while it fades out.
    val shown = dialogData(modal)
    val account = shown?.account
    var nameTextFieldValue by remember(shown) {
        mutableStateOf(selectEndTextFieldValue(account?.name?.value))
    }
    var color by remember(shown) {
        mutableStateOf(account?.color?.let { Color(it.value) } ?: Palette.Nivy)
    }
    var amount by remember(shown) {
        mutableDoubleStateOf(shown?.balance ?: 0.0)
    }
    var currencyCode by remember(shown) {
        mutableStateOf(account?.asset?.code ?: shown?.baseCurrency ?: "")
    }
    var icon by remember(shown) {
        mutableStateOf(account?.icon?.id)
    }
    var includeInBalance by remember(shown) {
        mutableStateOf(account?.includeInBalance ?: true)
    }
    var typeSettings by remember(shown) {
        mutableStateOf(AccountTypeSettings.of(account, shown?.creditCards))
    }
    // A new account's cards are given its id once it's created.
    val accountId = remember(shown) { account?.id ?: AccountId(UUID.randomUUID()) }

    // What's open over the dialog goes with it: a save can end, and close it, under one.
    var creditCardModalData: CreditCardModalData? by remember(modal?.id) { mutableStateOf(null) }
    var amountModalVisible by remember(modal?.id) { mutableStateOf(false) }
    var currencyModalVisible by remember(modal?.id) { mutableStateOf(false) }
    var chooseIconModalVisible by remember(modal?.id) {
        mutableStateOf(false)
    }
    var currencyQuestionVisible by remember(modal?.id) { mutableStateOf(false) }

    val saveTyped = {
        save(
            account = account,
            nameTextFieldValue = nameTextFieldValue,
            currency = currencyCode,
            color = color,
            icon = icon,
            amount = amount,
            includeInBalance = includeInBalance,
            typeSettings = typeSettings,

            onCreateAccount = onCreateAccount,
            onEditAccount = onEditAccount,
            dismiss = dismiss
        )
    }
    val saveOrAsk = {
        when {
            saving -> Unit
            shown?.asksCurrencyChange == true && currencyCode != account?.asset?.code -> currencyQuestionVisible = true
            else -> saveTyped()
        }
    }

    NivyModal(
        modifier = modifier,
        visible = modal != null,
        dismiss = dismiss,
        primaryAction = {
            ModalAddSave(
                item = shown?.account,
                enabled = nameTextFieldValue.text.isNotNullOrBlank(),
                onClick = saveOrAsk,
            )
        }
    ) {
        LaunchedEffect(shown?.id) {
            if (shown?.adjustBalanceMode == true) {
                amountModalVisible = true
            }
        }

        Spacer(Modifier.height(32.dp))

        ModalTitle(
            text = if (shown?.account != null) {
                stringResource(
                    R.string.edit_account
                )
            } else {
                stringResource(R.string.new_account)
            },
        )

        Spacer(Modifier.height(24.dp))

        IconNameRow(
            hint = stringResource(R.string.account_name),
            defaultIcon = R.drawable.ic_custom_account_m,
            color = color,
            icon = icon,

            autoFocusKeyboard = shown?.autoFocusKeyboard ?: true,

            nameTextFieldValue = nameTextFieldValue,
            setNameTextFieldValue = { nameTextFieldValue = it },
            showChooseIconModal = {
                chooseIconModalVisible = true
            }
        )

        Spacer(Modifier.height(24.dp))

        NivyColorPicker(
            selectedColor = color,
            icon = icon,
            defaultIcon = R.drawable.ic_custom_account_m,
            onColorSelected = { color = it }
        )

        Spacer(modifier = Modifier.height(24.dp))

        AccountTypeSection(
            settings = typeSettings,
            onSelectType = { typeSettings = typeSettings.copy(type = it) },
        )

        typeSettings.creditCards?.let { cards ->
            Spacer(modifier = Modifier.height(32.dp))

            CreditCardsSection(
                cards = cards,
                onCardClick = { card ->
                    creditCardModalData = CreditCardModalData(
                        card = card,
                        account = accountId,
                        currency = currencyCode,
                        saved = shown?.creditCards.orEmpty().any { it.id == card.id },
                    )
                },
                onAddCard = {
                    creditCardModalData = CreditCardModalData(
                        card = null,
                        account = accountId,
                        currency = currencyCode,
                        saved = false,
                    )
                },
            )
        }

        Spacer(modifier = Modifier.height(40.dp))

        ModalAmountSection(
            header = {
                Spacer(Modifier.height(16.dp))

                AccountCurrency(
                    currencyCode = currencyCode
                ) {
                    currencyModalVisible = true
                }

                Spacer(modifier = Modifier.height(16.dp))

                NivyCheckboxWithText(
                    modifier = Modifier.align(Alignment.Start),
                    text = stringResource(R.string.include_account),
                    checked = includeInBalance
                ) {
                    includeInBalance = it
                }

                if (account != null) {
                    NivyCheckboxWithText(
                        modifier = Modifier.align(Alignment.Start),
                        text = stringResource(R.string.archive_account),
                        checked = typeSettings.archived
                    ) {
                        typeSettings = typeSettings.copy(archived = it)
                    }
                }
            },
            label = stringResource(R.string.enter_account_balance),
            currency = currencyCode,
            amount = amount,
            saved = shown?.balance,
            amountPaddingTop = 40.dp,
            amountPaddingBottom = 40.dp,
            kind = AmountKind.Balance,
        ) {
            amountModalVisible = true
        }
    }

    val amountModalId = remember(shown, amount) {
        UUID.randomUUID()
    }
    AmountModal(
        id = amountModalId,
        visible = amountModalVisible,
        title = stringResource(R.string.enter_account_balance),
        currency = currencyCode,
        initialAmount = amount,
        canBeBelowZero = true,
        dismiss = { amountModalVisible = false }
    ) { newAmount ->
        amount = newAmount

        if (shown?.adjustBalanceMode == true) saveOrAsk()
    }

    CurrencyModal(
        title = stringResource(R.string.choose_currency),
        initialCurrency = NivyCurrency.fromCode(currencyCode),
        visible = currencyModalVisible,
        dismiss = { currencyModalVisible = false }
    ) {
        currencyCode = it
    }

    CreditCardModal(
        modal = creditCardModalData,
        onSave = { typeSettings = typeSettings.withCreditCard(it) },
        onDelete = { typeSettings = typeSettings.withoutCreditCard(it) },
        dismiss = { creditCardModalData = null },
    )

    ChooseIconModal(
        visible = chooseIconModalVisible,
        initialIcon = icon ?: "account",
        dismiss = { chooseIconModalVisible = false }
    ) {
        icon = it
    }

    AccountCurrencyQuestion(
        modal = shown,
        currency = currencyCode,
        visible = currencyQuestionVisible,
        dismiss = { currencyQuestionVisible = false },
    ) {
        currencyQuestionVisible = false
        saveTyped()
    }
}

// A new account's dialog closes at once. The page closes an edited one's, once it's saved: refused or not
// written, it stays open as typed.
private fun save(
    account: Account?,
    nameTextFieldValue: TextFieldValue,
    currency: String,
    color: Color,
    icon: String?,
    amount: Double,
    includeInBalance: Boolean,
    typeSettings: AccountTypeSettings,

    onCreateAccount: (CreateAccountData) -> Unit,
    onEditAccount: (Account, balance: Double, creditCards: List<CreditCard>?) -> Unit,
    dismiss: () -> Unit
) {
    if (account != null) {
        val name = NotBlankTrimmedString.from(nameTextFieldValue.text).getOrNull()
        val asset = AssetCode.from(currency).getOrNull()
        if (name != null && asset != null) {
            onEditAccount(
                account.copy(
                    name = name,
                    asset = asset,
                    includeInBalance = includeInBalance,
                    icon = icon?.let(IconAsset::from)?.getOrNull(),
                    color = ColorInt(color.toArgb()),
                    type = typeSettings.type,
                    archived = typeSettings.archived,
                ),
                amount,
                typeSettings.creditCards,
            )
        }
    } else {
        onCreateAccount(
            CreateAccountData(
                name = nameTextFieldValue.text.trim(),
                currency = currency,
                color = color,
                icon = icon,
                balance = amount,
                includeBalance = includeInBalance,
                type = typeSettings.type,
                creditCards = typeSettings.creditCards.orEmpty(),
            )
        )
        dismiss()
    }
}

/** The type fields of the dialog, and the account's credit cards: null where it doesn't show them. */
private data class AccountTypeSettings(
    val type: AccountType,
    val archived: Boolean,
    val creditCards: List<CreditCard>?,
) {
    /** With [card] added, or in place of the card it edits. */
    fun withCreditCard(card: CreditCard): AccountTypeSettings {
        val cards = creditCards.orEmpty()
        return copy(
            creditCards = if (cards.any { it.id == card.id }) {
                cards.map { if (it.id == card.id) card else it }
            } else {
                cards + card
            }
        )
    }

    fun withoutCreditCard(card: CreditCard): AccountTypeSettings =
        copy(creditCards = creditCards.orEmpty().filterNot { it.id == card.id })

    companion object {
        fun of(account: Account?, creditCards: List<CreditCard>?) = AccountTypeSettings(
            type = account?.type ?: AccountType.OTHER,
            archived = account?.archived ?: false,
            creditCards = creditCards,
        )
    }
}

@Composable
private fun AccountTypeSection(
    settings: AccountTypeSettings,
    onSelectType: (AccountType) -> Unit,
) {
    SectionTitle(
        modifier = Modifier.padding(start = 24.dp),
        text = stringResource(R.string.account_type),
    )

    Spacer(Modifier.height(16.dp))

    ListItemFlowRow(modifier = Modifier.testTag("account_type_row")) {
        AccountType.entries.forEach { item ->
            ListItem(
                icon = item.iconName(),
                defaultIcon = R.drawable.ic_custom_account_s,
                text = item.displayName(),
                selected = item == settings.type,
            ) {
                onSelectType(item)
            }
        }
    }
}

/** The account's credit cards, each opening its dialog, and a button to add one. */
@Composable
private fun CreditCardsSection(
    cards: List<CreditCard>,
    onCardClick: (CreditCard) -> Unit,
    onAddCard: () -> Unit,
) {
    SectionTitle(
        modifier = Modifier.padding(start = 24.dp),
        text = stringResource(R.string.credit_cards),
    )

    Spacer(Modifier.height(16.dp))

    cards.forEach { card ->
        AccountSettingRow(
            label = card.name.value,
            value = stringResource(R.string.charged_on_day, card.chargeDay.toString()),
            testTag = "account_modal_credit_card",
            onClick = { onCardClick(card) },
        )

        Spacer(Modifier.height(12.dp))
    }

    NivyOutlinedButton(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .testTag("account_modal_add_credit_card"),
        text = stringResource(R.string.add_credit_card),
        iconStart = R.drawable.ic_plus,
        padding = 16.dp,
        onClick = onAddCard,
    )
}

@Composable
fun AccountSettingRow(
    label: String,
    value: String,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(24.dp))

        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        )

        Spacer(Modifier.weight(1f))

        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = Gray,
                fontWeight = FontWeight.SemiBold
            )
        )

        Spacer(Modifier.width(24.dp))
    }
}

@Composable
private fun AccountCurrency(
    currencyCode: String,

    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .clickable {
                onClick()
            }
            .padding(vertical = 24.dp)
            .testTag("account_modal_currency"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(24.dp))

        Text(
            text = currencyCode.uppercase(),
            style = MaterialTheme.typography.titleLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold
            )
        )

        Spacer(Modifier.weight(1f))

        val currencyName = NivyCurrency.fromCode(currencyCode)?.name ?: ""
        Text(
            text = "-$currencyName".lowercase(),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = Gray,
                fontWeight = FontWeight.SemiBold
            )
        )

        Spacer(Modifier.width(24.dp))
    }
}
