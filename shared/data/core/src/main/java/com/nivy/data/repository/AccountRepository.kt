package com.nivy.data.repository

import com.nivy.data.db.dao.AccountDao
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.repository.mapper.AccountMapper
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountRepository @Inject constructor(
    private val mapper: AccountMapper,
    private val accountDao: AccountDao,
    memoFactory: RepositoryMemoFactory,
) {
    private val memo = memoFactory.createMemo<Account, AccountId>()

    suspend fun findById(id: AccountId): Account? = memo.findById(
        id = id,
        findByIdOperation = {
            accountDao.findById(id.value)?.let {
                with(mapper) { it.toDomain() }.orLogged()
            }
        }
    )

    suspend fun findAll(): List<Account> = memo.findAll(
        findAllOperation = {
            accountDao.findAll().mapNotNull {
                with(mapper) { it.toDomain() }.orLogged()
            }
        },
        sortMemo = { sortedBy(Account::orderNum) }
    )

    suspend fun findMaxOrderNum(): Double = findAll().maxOfOrNull { it.orderNum } ?: 0.0

    suspend fun save(value: Account): Unit = memo.save(value) {
        accountDao.save(
            with(mapper) { it.toEntity() }
        )
    }

    suspend fun saveMany(values: List<Account>): Unit = memo.saveMany(values) {
        accountDao.saveMany(
            it.map { with(mapper) { it.toEntity() } }
        )
    }

    suspend fun deleteById(id: AccountId): Unit = memo.deleteById(id) {
        accountDao.deleteById(id.value)
    }

    suspend fun deleteAll(): Unit = memo.deleteAll(
        deleteAllOperation = accountDao::deleteAll
    )
}
