package com.nivy.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.MapColumn
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nivy.data.db.entity.TagAssociationEntity
import java.util.UUID

@Dao
interface TagAssociationDao {
    @Query("SELECT * FROM tags_association")
    suspend fun findAll(): List<TagAssociationEntity>

    @Suppress(
        "ArgumentListWrapping",
        "ParameterListWrapping",
        "AnnotationOnSeparateLine",
        "MaximumLineLength",
        "MaxLineLength"
    )
    @Query("SELECT * FROM tags_association WHERE tagId in (:tagIds)")
    suspend fun findByAllAssociatedIdForTagId(tagIds: List<UUID>): Map<@MapColumn(columnName = "tagId") UUID, List<TagAssociationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(value: TagAssociationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(value: List<TagAssociationEntity>)

    @Query("DELETE FROM tags_association")
    suspend fun deleteAll()

    @Query("DELETE FROM tags_association WHERE tagId = :tagId AND associatedId = :associatedId")
    suspend fun deleteId(tagId: UUID, associatedId: UUID)

    @Query("DELETE FROM tags_association WHERE tagId = :tagId")
    suspend fun deleteAssociationsByTagId(tagId: UUID)

    /** Deletes the links to transactions that aren't there: tags are only put on transactions. */
    @Query("DELETE FROM tags_association WHERE associatedId NOT IN (SELECT id FROM transactions)")
    suspend fun deleteLinksOfDeletedTransactions()
}
