package com.nivy.data.repository

import com.nivy.base.model.AccountType
import com.nivy.base.TestDispatchersProvider
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.db.dao.AccountDao
import com.nivy.data.db.entity.AccountEntity
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.repository.fake.fakeRepositoryMemoFactory
import com.nivy.data.repository.mapper.AccountMapper
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.util.UUID

class AccountRepositoryTest {
    val accountDao = mockk<AccountDao>()

    private lateinit var repository: AccountRepository

    @Before
    fun setup() {
        val appPreferences = mockk<AppPreferences> { coEvery { baseCurrency() } returns null }
        repository = AccountRepository(
            mapper = AccountMapper(
                CurrencyRepository(
                    appPreferences = appPreferences,
                    dispatchersProvider = TestDispatchersProvider
                )
            ),
            accountDao = accountDao,
            memoFactory = fakeRepositoryMemoFactory(),
        )
    }

    @Test
    fun `find by id - null AccountEntity`() = runTest {
        // given
        val accountId = AccountId(UUID.randomUUID())
        coEvery { accountDao.findById(accountId.value) } returns null

        // when
        val res = repository.findById(accountId)

        // then
        res shouldBe null
    }

    @Test
    fun `find by id - valid AccountEntity`() = runTest {
        // given
        val accountId = AccountId(UUID.randomUUID())
        coEvery { accountDao.findById(accountId.value) } returns AccountEntity(
            name = "Bank",
            currency = "BGN",
            color = 1,
            icon = null,
            orderNum = 1.0,
            includeInBalance = true,
            isDeleted = false,
            id = accountId.value
        )

        // when
        val res = repository.findById(accountId)

        // then
        res shouldBe Account(
            id = accountId,
            name = NotBlankTrimmedString.unsafe("Bank"),
            asset = AssetCode.unsafe("BGN"),
            color = ColorInt(1),
            icon = null,
            includeInBalance = true,
            type = AccountType.OTHER,
            archived = false,
            orderNum = 1.0,
        )
    }

    @Test
    fun `find by id - invalid AccountEntity`() = runTest {
        // given
        val accountId = AccountId(UUID.randomUUID())
        coEvery { accountDao.findById(accountId.value) } returns AccountEntity(
            name = " ",
            currency = "BGN",
            color = 1,
            icon = null,
            orderNum = 2.0,
            includeInBalance = true,
            isDeleted = false,
            id = accountId.value
        )

        // when
        val res = repository.findById(accountId)

        // then
        res shouldBe null
    }

    @Test
    fun `find all - empty list`() = runTest {
        // given
        coEvery { accountDao.findAll() } returns emptyList()

        // when
        val res = repository.findAll()

        // then
        res shouldBe emptyList()
    }

    @Test
    fun `find all - list of valid accounts`() = runTest {
        // given
        val account1Id = AccountId(UUID.randomUUID())
        val account2Id = AccountId(UUID.randomUUID())
        coEvery { accountDao.findAll() } returns listOf(
            AccountEntity(
                name = "Bank",
                currency = "BGN",
                color = 1,
                icon = null,
                orderNum = 1.0,
                includeInBalance = true,
                isDeleted = false,
                id = account1Id.value
            ),
            AccountEntity(
                name = "Cash",
                currency = "BGN",
                color = 2,
                icon = null,
                orderNum = 2.0,
                includeInBalance = true,
                isDeleted = false,
                id = account2Id.value
            )
        )

        // when
        val res = repository.findAll()

        // then
        res shouldBe listOf(
            Account(
                id = account1Id,
                name = NotBlankTrimmedString.unsafe("Bank"),
                asset = AssetCode.unsafe("BGN"),
                color = ColorInt(1),
                icon = null,
                includeInBalance = true,
                type = AccountType.OTHER,
                archived = false,
                orderNum = 1.0,
            ),
            Account(
                id = account2Id,
                name = NotBlankTrimmedString.unsafe("Cash"),
                asset = AssetCode.unsafe("BGN"),
                color = ColorInt(2),
                icon = null,
                includeInBalance = true,
                type = AccountType.OTHER,
                archived = false,
                orderNum = 2.0,
            )
        )
    }

    @Test
    fun `find all - list with valid and invalid accounts`() = runTest {
        // given
        val account1Id = AccountId(UUID.randomUUID())
        val account2Id = AccountId(UUID.randomUUID())
        coEvery { accountDao.findAll() } returns listOf(
            AccountEntity(
                name = "Bank",
                currency = "BGN",
                color = 1,
                icon = null,
                orderNum = 1.0,
                includeInBalance = true,
                isDeleted = false,
                id = account1Id.value
            ),
            AccountEntity(
                name = "  ",
                currency = "BGN",
                color = 2,
                icon = null,
                orderNum = 2.0,
                includeInBalance = true,
                isDeleted = false,
                id = account2Id.value
            )
        )

        // when
        val res = repository.findAll()

        // then
        res shouldBe listOf(
            Account(
                id = account1Id,
                name = NotBlankTrimmedString.unsafe("Bank"),
                asset = AssetCode.unsafe("BGN"),
                color = ColorInt(1),
                icon = null,
                includeInBalance = true,
                type = AccountType.OTHER,
                archived = false,
                orderNum = 1.0,
            )
        )
    }

    @Test
    fun `finds max order num - no accounts`() = runTest {
        // given
        coEvery { accountDao.findAll() } returns emptyList()

        // when
        val orderNum = repository.findMaxOrderNum()

        // then
        orderNum shouldBe 0.0
    }

    @Test
    fun `finds max order num - existing account`() = runTest {
        // given
        coEvery { accountDao.findAll() } returns listOf(
            AccountEntity(name = "Bank", currency = "BGN", color = 1, orderNum = 42.0),
            AccountEntity(name = "Cash", currency = "BGN", color = 1, orderNum = 1.0),
        )

        // when
        val orderNum = repository.findMaxOrderNum()

        // then
        orderNum shouldBe 42.0
    }

    @Test
    fun save() = runTest {
        // given
        val accountId = AccountId(UUID.randomUUID())
        coEvery { accountDao.save(any()) } just runs
        val account = Account(
            id = accountId,
            name = NotBlankTrimmedString.unsafe("Bank"),
            asset = AssetCode.unsafe("BGN"),
            color = ColorInt(1),
            icon = null,
            includeInBalance = true,
            type = AccountType.OTHER,
            archived = false,
            orderNum = 1.0,
        )

        // when
        repository.save(account)

        // then
        coVerify(exactly = 1) {
            accountDao.save(
                AccountEntity(
                    name = "Bank",
                    currency = "BGN",
                    color = 1,
                    icon = null,
                    orderNum = 1.0,
                    includeInBalance = true,
                    isDeleted = false,
                    id = accountId.value
                )
            )
        }
    }

    @Test
    fun `save many`() = runTest {
        // given
        val account1Id = AccountId(UUID.randomUUID())
        val account2Id = AccountId(UUID.randomUUID())
        coEvery { accountDao.saveMany(any()) } just runs
        val accounts = listOf(
            Account(
                id = account1Id,
                name = NotBlankTrimmedString.unsafe("Bank"),
                asset = AssetCode.unsafe("BGN"),
                color = ColorInt(1),
                icon = null,
                includeInBalance = true,
                type = AccountType.OTHER,
                archived = false,
                orderNum = 1.0,
            ),
            Account(
                id = account2Id,
                name = NotBlankTrimmedString.unsafe("Cash"),
                asset = AssetCode.unsafe("BGN"),
                color = ColorInt(2),
                icon = null,
                includeInBalance = true,
                type = AccountType.OTHER,
                archived = false,
                orderNum = 2.0,
            )
        )

        // when
        repository.saveMany(accounts)

        // then
        coVerify(exactly = 1) {
            accountDao.saveMany(
                listOf(
                    AccountEntity(
                        name = "Bank",
                        currency = "BGN",
                        color = 1,
                        icon = null,
                        orderNum = 1.0,
                        includeInBalance = true,
                        isDeleted = false,
                        id = account1Id.value
                    ),
                    AccountEntity(
                        name = "Cash",
                        currency = "BGN",
                        color = 2,
                        icon = null,
                        orderNum = 2.0,
                        includeInBalance = true,
                        isDeleted = false,
                        id = account2Id.value
                    )
                )
            )
        }
    }

    @Test
    fun `delete by id`() = runTest {
        // given
        val accountId = AccountId(UUID.randomUUID())
        coEvery { accountDao.deleteById(any()) } just runs

        // when
        repository.deleteById(accountId)

        // then
        coVerify(exactly = 1) {
            accountDao.deleteById(accountId.value)
        }
    }

    @Test
    fun `delete all`() = runTest {
        // given
        coEvery { accountDao.deleteAll() } just runs

        // when
        repository.deleteAll()

        // then
        coVerify(exactly = 1) {
            accountDao.deleteAll()
        }
    }
}
