package com.nivy.accounts

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.tooling.preview.Preview
import com.nivy.base.model.AccountType
import com.nivy.base.model.Theme
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.AccountData
import kotlinx.collections.immutable.persistentListOf
import java.util.UUID

/** Four accounts, for the previews and the screenshot tests. */
@Composable
private fun AccountsTabSample(theme: Theme, compact: Boolean) {
    NivyPreview(theme = theme) {
        val acc1 = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Phyre"),
            color = ColorInt(Palette.Green.toArgb()),
            asset = AssetCode.unsafe("USD"),
            icon = null,
            includeInBalance = true,
            type = AccountType.OTHER,
            archived = false,
            orderNum = 0.0,
        )

        val acc2 = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("DSK"),
            color = ColorInt(Palette.GreenLight.toArgb()),
            asset = AssetCode.unsafe("USD"),
            icon = null,
            includeInBalance = true,
            type = AccountType.OTHER,
            archived = false,
            orderNum = 0.0,
        )

        val acc3 = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Revolut"),
            color = ColorInt(Palette.Green.toArgb()),
            asset = AssetCode.unsafe("USD"),
            icon = IconAsset.unsafe("revolut"),
            includeInBalance = true,
            type = AccountType.OTHER,
            archived = false,
            orderNum = 0.0,
        )

        val acc4 = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Cash"),
            color = ColorInt(Palette.Green.toArgb()),
            asset = AssetCode.unsafe("USD"),
            icon = IconAsset.unsafe("cash"),
            includeInBalance = true,
            type = AccountType.OTHER,
            archived = false,
            orderNum = 0.0,
        )
        val accounts = persistentListOf(
            AccountData(
                account = acc1,
                balance = 2125.0,
                balanceBaseCurrency = null,
                monthlyExpenses = 920.0,
                monthlyIncome = 3045.0,
                creditCards = persistentListOf()
            ),
            AccountData(
                account = acc2,
                balance = 12125.21,
                balanceBaseCurrency = null,
                monthlyExpenses = 1350.50,
                monthlyIncome = 8000.48,
                creditCards = persistentListOf()
            ),
            AccountData(
                account = acc3,
                balance = 1200.0,
                balanceBaseCurrency = 1979.64,
                monthlyExpenses = 750.0,
                monthlyIncome = 1000.30,
                creditCards = persistentListOf()
            ),
            AccountData(
                account = acc4,
                balance = 820.0,
                balanceBaseCurrency = null,
                monthlyExpenses = 340.0,
                monthlyIncome = 400.0,
                creditCards = persistentListOf()
            ),
        )
        val state = AccountsState(
            baseCurrency = "BGN",
            accountsData = accounts,
            shownAccountsData = accounts,
            accountTypes = persistentListOf(),
            typeFilter = null,
            archivedCount = 0,
            showArchived = false,
            totalBalanceWithExcluded = "25.54",
            totalBalanceWithoutExcluded = "25.54",
            reorderVisible = false,
            compactAccountsModeEnabled = compact,
            hideTotalBalance = false,
            loaded = true,
        )
        // Previews and screenshots draw one frame: the cards as shown, not as they start to fade in.
        UI(state = state, animated = false)
    }
}

@Preview
@Composable
private fun PreviewAccountsTabCompactModeDisabled() = AccountsTabSample(Theme.LIGHT, compact = false)

@Preview
@Composable
private fun PreviewAccountsTabCompactModeEnabled() = AccountsTabSample(Theme.LIGHT, compact = true)

/** For screen shot testing **/
@Composable
fun AccountsTabNonCompactUITest(dark: Boolean) =
    AccountsTabSample(theme = if (dark) Theme.DARK else Theme.LIGHT, compact = false)

/** For screen shot testing **/
@Composable
fun AccountsTabCompactUITest(dark: Boolean) =
    AccountsTabSample(theme = if (dark) Theme.DARK else Theme.LIGHT, compact = true)
