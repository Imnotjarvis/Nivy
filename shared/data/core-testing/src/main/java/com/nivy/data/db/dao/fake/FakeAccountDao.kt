package com.nivy.data.db.dao.fake

import com.nivy.data.db.dao.AccountDao
import com.nivy.data.db.entity.AccountEntity
import org.jetbrains.annotations.VisibleForTesting
import java.util.UUID

@VisibleForTesting
class FakeAccountDao : AccountDao {
    private val accounts = mutableMapOf<UUID, AccountEntity>()

    override suspend fun findAll(): List<AccountEntity> {
        return accounts.values.sortedBy { it.orderNum }
    }

    override suspend fun findById(id: UUID): AccountEntity? {
        return accounts[id]
    }

    override suspend fun save(value: AccountEntity) {
        accounts[value.id] = value
    }

    override suspend fun saveMany(values: List<AccountEntity>) {
        values.forEach { save(it) }
    }

    override suspend fun deleteById(id: UUID) {
        accounts.remove(id)
    }

    override suspend fun deleteAll() {
        accounts.clear()
    }
}
