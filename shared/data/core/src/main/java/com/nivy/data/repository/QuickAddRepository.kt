package com.nivy.data.repository

import com.nivy.data.db.dao.QuickAddDao
import com.nivy.data.model.AccountId
import com.nivy.data.model.QuickAdd
import com.nivy.data.model.QuickAddId
import com.nivy.data.repository.mapper.QuickAddMapper
import javax.inject.Inject

/** Quick adds that aren't valid are left out. */
class QuickAddRepository @Inject constructor(
    private val quickAddDao: QuickAddDao,
    private val mapper: QuickAddMapper,
) {
    /** In their order. */
    suspend fun findAll(): List<QuickAdd> =
        quickAddDao.findAll().mapNotNull { with(mapper) { it.toDomain() }.orLogged() }

    suspend fun findById(id: QuickAddId): QuickAdd? =
        quickAddDao.findById(id.value)?.let { with(mapper) { it.toDomain() }.orLogged() }

    suspend fun save(value: QuickAdd): Unit = quickAddDao.save(with(mapper) { value.toEntity() })

    suspend fun saveMany(values: List<QuickAdd>): Unit =
        quickAddDao.saveMany(values.map { with(mapper) { it.toEntity() } })

    suspend fun deleteById(id: QuickAddId): Unit = quickAddDao.deleteById(id.value)

    suspend fun deleteAllByAccountId(accountId: AccountId): Unit = quickAddDao.deleteAllByAccountId(accountId.value)

    suspend fun deleteAll(): Unit = quickAddDao.deleteAll()
}
