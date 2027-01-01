package com.nivy.onboarding

import android.database.sqlite.SQLiteFullException
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.AccountType
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.ui.R
import com.nivy.wallet.domain.logic.model.CreateAccountData
import com.nivy.wallet.domain.logic.model.CreateCategoryData
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** What a new wallet starts with, on a phone that has [room] for so many rows. */
class StarterDataTest {
    private var room = 0
    private val kept = mutableListOf<String>()
    private val accounts = mutableListOf<Account>()
    private val categories = mutableListOf<Category>()

    // Whether each change of accounts was announced inside the database transaction.
    private var inTransaction = false
    private val announced = mutableListOf<Boolean>()

    private val starterData = StarterData(
        categoryRepository = mockk {
            coEvery { save(any()) } answers { categories += firstArg<Category>().also { keep(it.name) } }
        },
        accountRepository = mockk {
            coEvery { save(any()) } answers { accounts += firstArg<Account>().also { keep(it.name) } }
        },
        currencyRepository = mockk { coEvery { getBaseCurrency() } returns AssetCode.EUR },
        resourceProvider = mockk { every { getString(any()) } answers { name(firstArg()) } },
        // As the database's: cut short, none of its writes stay.
        databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
            override suspend fun <R> run(block: suspend () -> R): R {
                val before = kept.toList()
                inTransaction = true
                return try {
                    block()
                } catch (e: SQLiteFullException) {
                    kept.clear()
                    kept += before
                    throw e
                } finally {
                    inTransaction = false
                }
            }
        },
        dataObserver = mockk<DataObserver> {
            coEvery { post(DataWriteEvent.AccountsChanged) } answers { announced += inTransaction }
        },
    )

    private fun name(@StringRes id: Int) = "Name $id"

    private fun keep(name: NotBlankTrimmedString) {
        if (kept.size == room) throw SQLiteFullException("database or disk is full")
        kept += name.value
    }

    @Test
    fun `starter accounts the phone has no room for are none of them there, to be made again`() = runTest {
        // given
        room = 1

        // when
        shouldThrow<SQLiteFullException> { starterData.preloadAccounts() }

        // then
        kept shouldBe emptyList()
        announced shouldBe emptyList()

        // when
        room = 100
        val accounts = starterData.preloadAccounts()

        // then
        kept shouldBe accounts.map { it.name.value }
        kept.size shouldBe 2
        announced shouldBe listOf(false)
    }

    @Test
    fun `starter categories the phone has no room for are none of them there, to be made again`() = runTest {
        // given
        room = 4

        // when
        shouldThrow<SQLiteFullException> { starterData.preloadCategories() }

        // then
        kept shouldBe emptyList()

        // when
        room = 100
        starterData.preloadCategories()

        // then
        kept.distinct() shouldBe kept
        kept.size shouldBe 10
    }

    @Test
    fun `Cash, Bank and Revolut are suggested, and a wallet started without any gets the first two`() = runTest {
        // given
        room = 100

        // when
        val made = starterData.preloadAccounts()

        // then
        starterData.accountSuggestions("USD") shouldBe listOf(
            CreateAccountData(name(R.string.cash), "USD", Palette.Green, "cash", balance = 0.0),
            CreateAccountData(name(R.string.bank), "USD", Palette.NivyDark, "bank", balance = 0.0),
            CreateAccountData(name(R.string.revoult), "USD", Palette.Blue, "revolut", balance = 0.0),
        )
        fun account(at: Int, @StringRes name: Int, color: Color, icon: String) = Account(
            id = made[at].id,
            name = NotBlankTrimmedString.unsafe(name(name)),
            asset = AssetCode.EUR,
            color = ColorInt(color.toArgb()),
            icon = IconAsset.unsafe(icon),
            includeInBalance = true,
            type = AccountType.OTHER,
            archived = false,
            orderNum = at.toDouble(),
        )
        made shouldBe listOf(
            account(0, R.string.cash, Palette.Green, "cash"),
            account(1, R.string.bank, Palette.NivyDark, "bank"),
        )
        accounts shouldBe made
    }

    @Test
    fun `25 categories are suggested, and a wallet started without any gets the first ten`() = runTest {
        // given
        room = 100

        // when
        starterData.preloadCategories()

        // then
        val suggested = listOf(
            CreateCategoryData(name(R.string.food_drinks), Palette.Green, "fooddrink"),
            CreateCategoryData(name(R.string.bills_fees), Palette.Red, "bills"),
            CreateCategoryData(name(R.string.transport), Palette.YellowLight, "transport"),
            CreateCategoryData(name(R.string.groceries), Palette.GreenLight, "groceries"),
            CreateCategoryData(name(R.string.entertainment), Palette.Orange, "game"),
            CreateCategoryData(name(R.string.shopping), Palette.Nivy, "shopping"),
            CreateCategoryData(name(R.string.gifts), Palette.RedLight, "gift"),
            CreateCategoryData(name(R.string.health), Palette.NivyLight, "health"),
            CreateCategoryData(name(R.string.investments), Palette.NivyDark, "leaf"),
            CreateCategoryData(name(R.string.loans), Palette.BlueDark, "loan"),
            CreateCategoryData(name(R.string.car), Palette.Blue3, "vehicle"),
            CreateCategoryData(name(R.string.work), Palette.Blue2Light, "work"),
            CreateCategoryData(name(R.string.home_category), Palette.Green2, "house"),
            CreateCategoryData(name(R.string.restaurant), Palette.Orange3, "restaurant"),
            CreateCategoryData(name(R.string.family), Palette.Red3Light, "family"),
            CreateCategoryData(name(R.string.social_life), Palette.Blue2, "people"),
            CreateCategoryData(name(R.string.order_food), Palette.Orange2, "orderfood2"),
            CreateCategoryData(name(R.string.travel), Palette.BlueLight, "travel"),
            CreateCategoryData(name(R.string.fitness), Palette.Purple2, "fitness"),
            CreateCategoryData(name(R.string.self_development), Palette.Yellow, "selfdevelopment"),
            CreateCategoryData(name(R.string.clothes), Palette.Green2Light, "clothes2"),
            CreateCategoryData(name(R.string.beauty), Palette.Red3, "makeup"),
            CreateCategoryData(name(R.string.education), Palette.Blue, "education"),
            CreateCategoryData(name(R.string.pet), Palette.Orange3Light, "pet"),
            CreateCategoryData(name(R.string.sports), Palette.Purple1, "sports"),
        )
        starterData.categorySuggestions() shouldBe suggested
        categories shouldBe suggested.take(10).mapIndexed { index, category ->
            Category(
                id = categories[index].id,
                name = NotBlankTrimmedString.unsafe(category.name),
                color = ColorInt(category.color.toArgb()),
                icon = IconAsset.unsafe(category.icon!!),
                orderNum = index.toDouble(),
            )
        }
    }
}
