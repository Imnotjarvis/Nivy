package com.nivy.data.db.dao.write

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nivy.data.db.entity.KnownShopEntity

@Dao
interface WriteKnownShopDao {
    @Upsert
    suspend fun save(value: KnownShopEntity)

    @Upsert
    suspend fun saveMany(values: List<KnownShopEntity>)

    @Query("DELETE FROM known_shops")
    suspend fun deleteAll()
}
