package com.nivy.onboarding

import com.nivy.base.model.AccountType
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import arrow.core.raise.either
import com.nivy.base.resource.ResourceProvider
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.ui.R
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.util.UUID
import javax.inject.Inject
import com.nivy.design.system.colors.Palette

/**
 * The accounts and categories a new wallet can start with. Those it makes are one database transaction:
 * cut short, none of them stays, to be made again.
 */
class StarterData @Inject constructor(
    private val categoryRepository: CategoryRepository,
    private val accountRepository: AccountRepository,
    private val currencyRepository: CurrencyRepository,
    private val resourceProvider: ResourceProvider,
    private val databaseTransaction: DatabaseTransaction,
    private val dataObserver: DataObserver,
) {
    /** Makes the accounts of a wallet started without any, in the base currency, and returns them. */
    suspend fun preloadAccounts(): List<Account> = databaseTransaction.run {
        val baseCurrency = currencyRepository.getBaseCurrency()
        accountSuggestions(baseCurrency.code).take(StarterAccounts).mapIndexedNotNull { index, suggestion ->
            either {
                Account(
                    id = AccountId(UUID.randomUUID()),
                    name = NotBlankTrimmedString.from(suggestion.name).bind(),
                    asset = baseCurrency,
                    color = ColorInt(suggestion.color.toArgb()),
                    icon = suggestion.icon?.let(IconAsset::from)?.getOrNull(),
                    includeInBalance = true,
                    type = AccountType.OTHER,
                    archived = false,
                    orderNum = index.toDouble(),
                )
            }.getOrNull()?.also { accountRepository.save(it) }
        }
    }.also { dataObserver.post(DataWriteEvent.AccountsChanged) }

    /** The first [StarterAccounts] are those [preloadAccounts] makes. */
    fun accountSuggestions(baseCurrency: String): ImmutableList<CreateAccountData> {
        fun account(@StringRes name: Int, color: Color, icon: String) =
            CreateAccountData(resourceProvider.getString(name), baseCurrency, color, icon, balance = 0.0)

        return persistentListOf(
            account(R.string.cash, Palette.Green, "cash"),
            account(R.string.bank, Palette.NivyDark, "bank"),
            account(R.string.revoult, Palette.Blue, "revolut"),
        )
    }

    /** Makes the categories of a wallet started without any. */
    suspend fun preloadCategories() = databaseTransaction.run {
        categorySuggestions().take(StarterCategories).forEachIndexed { index, suggestion ->
            either {
                Category(
                    name = NotBlankTrimmedString.from(suggestion.name).bind(),
                    color = ColorInt(suggestion.color.toArgb()),
                    icon = suggestion.icon?.let(IconAsset::from)?.getOrNull(),
                    orderNum = index.toDouble(),
                    id = CategoryId(UUID.randomUUID()),
                )
            }.getOrNull()?.also { categoryRepository.save(it) }
        }
    }

    /** The first [StarterCategories] are those [preloadCategories] makes. */
    fun categorySuggestions(): ImmutableList<CreateCategoryData> = persistentListOf(
        category(R.string.food_drinks, Palette.Green, "fooddrink"),
        category(R.string.bills_fees, Palette.Red, "bills"),
        category(R.string.transport, Palette.YellowLight, "transport"),
        category(R.string.groceries, Palette.GreenLight, "groceries"),
        category(R.string.entertainment, Palette.Orange, "game"),
        category(R.string.shopping, Palette.Nivy, "shopping"),
        category(R.string.gifts, Palette.RedLight, "gift"),
        category(R.string.health, Palette.NivyLight, "health"),
        category(R.string.investments, Palette.NivyDark, "leaf"),
        category(R.string.loans, Palette.BlueDark, "loan"),
        category(R.string.car, Palette.Blue3, "vehicle"),
        category(R.string.work, Palette.Blue2Light, "work"),
        category(R.string.home_category, Palette.Green2, "house"),
        category(R.string.restaurant, Palette.Orange3, "restaurant"),
        category(R.string.family, Palette.Red3Light, "family"),
        category(R.string.social_life, Palette.Blue2, "people"),
        category(R.string.order_food, Palette.Orange2, "orderfood2"),
        category(R.string.travel, Palette.BlueLight, "travel"),
        category(R.string.fitness, Palette.Purple2, "fitness"),
        category(R.string.self_development, Palette.Yellow, "selfdevelopment"),
        category(R.string.clothes, Palette.Green2Light, "clothes2"),
        category(R.string.beauty, Palette.Red3, "makeup"),
        category(R.string.education, Palette.Blue, "education"),
        category(R.string.pet, Palette.Orange3Light, "pet"),
        category(R.string.sports, Palette.Purple1, "sports"),
    )

    private fun category(@StringRes name: Int, color: Color, icon: String) =
        CreateCategoryData(resourceProvider.getString(name), color, icon)
}

private const val StarterAccounts = 2
private const val StarterCategories = 10
