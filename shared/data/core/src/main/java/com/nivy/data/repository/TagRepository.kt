package com.nivy.data.repository

import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.TagAssociationDao
import com.nivy.data.db.dao.TagDao
import com.nivy.data.db.entity.TagEntity
import com.nivy.data.model.Tag
import com.nivy.data.model.TagAssociation
import com.nivy.data.model.TagId
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.repository.mapper.TagMapper
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TagRepository @Inject constructor(
    private val mapper: TagMapper,
    private val tagDao: TagDao,
    private val tagAssociationDao: TagAssociationDao,
    private val dispatchersProvider: DispatchersProvider,
    memoFactory: RepositoryMemoFactory,
    private val databaseTransaction: DatabaseTransaction,
) {
    private val memo = memoFactory.createMemo<Tag, TagId>()

    suspend fun findByIds(ids: List<TagId>): List<Tag> = memo.findByIds(
        ids = ids,
        findByIdOperation = { id -> tagDao.findByIds(id.value)?.let { with(mapper) { it.toDomain().orLogged() } } },
    )

    suspend fun findByAssociatedId(id: AssociationId): List<Tag> = tagDao.findTagsByAssociatedId(id.value).toDomain()

    suspend fun findByAssociatedId(ids: List<AssociationId>): Map<AssociationId, List<Tag>> =
        withContext(dispatchersProvider.io) {
            ids.map { it.value }.chunked(MAX_SQL_LITE_QUERY_SIZE)
                .flatMap { tagDao.findTagsByAssociatedIds(it).entries }
                .associate { (id, tags) -> AssociationId(id) to tags.toDomain() }
        }

    suspend fun findAll(): List<Tag> = memo.findAll(
        findAllOperation = { tagDao.findAll().toDomain() },
        sortMemo = {
            sortedByDescending { it.creationTimestamp.epochSecond }
        }
    )

    suspend fun findByText(text: String): List<Tag> = tagDao.findByText(text).toDomain()

    suspend fun findByAllAssociatedIdForTagId(tagIds: List<TagId>): Map<TagId, List<TagAssociation>> =
        withContext(dispatchersProvider.io) {
            tagIds.map { it.value }.chunked(MAX_SQL_LITE_QUERY_SIZE)
                .flatMap { tagAssociationDao.findByAllAssociatedIdForTagId(it).entries }
                .associate { (id, links) -> TagId(id) to links.map { with(mapper) { it.toDomain() } } }
        }

    suspend fun associateTagToEntity(associationId: AssociationId, tagId: TagId): Unit =
        tagAssociationDao.save(with(mapper) { TagAssociation(tagId, associationId).toEntity() })

    /** Saves [links] in one write: an import's, for instance. */
    suspend fun associateMany(links: List<TagAssociation>): Unit =
        tagAssociationDao.save(links.map { with(mapper) { it.toEntity() } })

    suspend fun removeTagAssociation(associationId: AssociationId, tagId: TagId): Unit =
        tagAssociationDao.deleteId(tagId = tagId.value, associatedId = associationId.value)

    /** Deletes the links to transactions that aren't there any more: they'd only grow, and go into backups. */
    suspend fun deleteLinksOfDeletedTransactions(): Unit = tagAssociationDao.deleteLinksOfDeletedTransactions()

    suspend fun save(value: Tag): Unit = memo.save(value) {
        tagDao.save(with(mapper) { it.toEntity() })
    }

    suspend fun deleteById(id: TagId): Unit = memo.deleteById(
        id = id,
        deleteByIdOperation = {
            // One database transaction: a tag isn't left without its links, nor its links without it.
            databaseTransaction.run {
                tagAssociationDao.deleteAssociationsByTagId(it.value)
                tagDao.deleteById(it.value)
            }
        }
    )

    suspend fun deleteAll(): Unit = memo.deleteAll {
        tagAssociationDao.deleteAll()
        tagDao.deleteAll()
    }

    private fun List<TagEntity>.toDomain(): List<Tag> = mapNotNull { with(mapper) { it.toDomain().orLogged() } }
}
