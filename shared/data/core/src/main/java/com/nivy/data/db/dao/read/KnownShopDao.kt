package com.nivy.data.db.dao.read

import androidx.room.Dao
import androidx.room.Query
import com.nivy.data.db.entity.KnownShopEntity

@Dao
interface KnownShopDao {
    @Query("SELECT * FROM known_shops")
    suspend fun findAll(): List<KnownShopEntity>

    @Query("SELECT * FROM known_shops WHERE name = :name")
    suspend fun findByName(name: String): KnownShopEntity?
}
