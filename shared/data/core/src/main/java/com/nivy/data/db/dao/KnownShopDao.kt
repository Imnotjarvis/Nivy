package com.nivy.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nivy.data.db.entity.KnownShopEntity

@Dao
interface KnownShopDao {
    @Query("SELECT * FROM known_shops")
    suspend fun findAll(): List<KnownShopEntity>

    @Query("SELECT * FROM known_shops WHERE name = :name")
    suspend fun findByName(name: String): KnownShopEntity?

    @Upsert
    suspend fun save(value: KnownShopEntity)

    @Upsert
    suspend fun saveMany(values: List<KnownShopEntity>)

    @Query("DELETE FROM known_shops")
    suspend fun deleteAll()
}
