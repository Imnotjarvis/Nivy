package com.nivy.data.db.dao.fake

import com.nivy.data.db.dao.KnownShopDao
import com.nivy.data.db.entity.KnownShopEntity
import org.jetbrains.annotations.VisibleForTesting

@VisibleForTesting
class FakeKnownShopDao : KnownShopDao {
    private val items = mutableListOf<KnownShopEntity>()

    override suspend fun findAll(): List<KnownShopEntity> = items.toList()

    override suspend fun findByName(name: String): KnownShopEntity? = items.find { it.name == name }

    override suspend fun save(value: KnownShopEntity) {
        items.upsert(value) { it.name == value.name }
    }

    override suspend fun saveMany(values: List<KnownShopEntity>) {
        values.forEach { save(it) }
    }

    override suspend fun deleteAll() {
        items.clear()
    }
}
