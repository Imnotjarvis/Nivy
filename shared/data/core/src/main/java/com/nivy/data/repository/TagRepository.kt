package com.nivy.data.repository

import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.read.TagAssociationDao
import com.nivy.data.db.dao.read.TagDao
import com.nivy.data.db.dao.write.WriteTagAssociationDao
import com.nivy.data.db.dao.write.WriteTagDao
import com.nivy.data.model.Tag
import com.nivy.data.model.TagAssociation
import com.nivy.data.model.TagId
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.repository.mapper.TagMapper
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TagRepository @Inject constructor(
    private val mapper: TagMapper,
    private val tagDao: TagDao,
    private val tagAssociationDao: TagAssociationDao,
    private val writeTagDao: WriteTagDao,
    private val writeTagAssociationDao: WriteTagAssociationDao,
    private val dispatchersProvider: DispatchersProvider,
    memoFactory: RepositoryMemoFactory,
    private val databaseTransaction: DatabaseTransaction,
) {
    private val memo = memoFactory.createMemo<Tag, TagId>()

    suspend fun findByIds(ids: List<TagId>): List<Tag> = memo.findByIds(
        ids = ids,
        findByIdOperation = ::findByIdOperation,
    )

    private suspend fun findByIdOperation(id: TagId): Tag? = tagDao.findByIds(id.value)
        ?.let {
            with(mapper) { it.toDomain().orLogged() }
        }

    suspend fun findByAssociatedId(id: AssociationId): List<Tag> {
        return withContext(dispatchersProvider.io) {
            tagDao.findTagsByAssociatedId(id.value).let { entities ->
                entities.mapNotNull {
                    with(mapper) {
                        it.toDomain().orLogged()
                    }
                }
            }
        }
    }

    suspend fun findByAssociatedId(
        ids: List<AssociationId>
    ): Map<AssociationId, List<Tag>> {
        return ids.chunked(MAX_SQL_LITE_QUERY_SIZE).map {
            withContext(dispatchersProvider.io) {
                async {
                    tagDao.findTagsByAssociatedIds(it.map { it.value })
                        .entries.associate { (id, tags) ->
                            val domainTags = tags.mapNotNull {
                                with(mapper) {
                                    it.toDomain().orLogged()
                                }
                            }
                            AssociationId(id) to domainTags
                        }
                }
            }
        }.awaitAll().asSequence()
            .flatMap { it.asSequence() }
            .associate { it.key to it.value }
    }

    suspend fun findAll(): List<Tag> = memo.findAll(
        findAllOperation = {
            tagDao.findAll().let { entities ->
                entities.mapNotNull {
                    with(mapper) { it.toDomain().orLogged() }
                }
            }
        },
        sortMemo = {
            sortedByDescending { it.creationTimestamp.epochSecond }
        }
    )

    suspend fun findByText(text: String): List<Tag> {
        return withContext(dispatchersProvider.io) {
            tagDao.findByText(text).let { entities ->
                entities.mapNotNull {
                    with(mapper) { it.toDomain().orLogged() }
                }
            }
        }
    }

    suspend fun findByAllAssociatedIdForTagId(
        tagIds: List<TagId>
    ): Map<TagId, List<TagAssociation>> {
        return withContext(dispatchersProvider.io) {
            tagIds.toRawValues().chunked(MAX_SQL_LITE_QUERY_SIZE)
                .flatMap { tagAssociationDao.findByAllAssociatedIdForTagId(it).entries }
                .associate { (id, associations) ->
                    with(mapper) {
                        TagId(id) to associations.map { it.toDomain() }
                    }
                }
        }
    }

    suspend fun associateTagToEntity(associationId: AssociationId, tagId: TagId) {
        withContext(dispatchersProvider.io) {
            writeTagAssociationDao.save(
                with(mapper) {
                    createNewTagAssociation(tagId, associationId).toEntity()
                }
            )
        }
    }

    /** Saves [links] in one write: an import's, for instance. */
    suspend fun associateMany(links: List<TagAssociation>) {
        withContext(dispatchersProvider.io) {
            writeTagAssociationDao.save(links.map { with(mapper) { it.toEntity() } })
        }
    }

    suspend fun removeTagAssociation(associationId: AssociationId, tagId: TagId) {
        withContext(dispatchersProvider.io) {
            writeTagAssociationDao.deleteId(tagId = tagId.value, associatedId = associationId.value)
        }
    }

    /** Deletes the links to transactions that aren't there any more: they'd only grow, and go into backups. */
    suspend fun deleteLinksOfDeletedTransactions() {
        withContext(dispatchersProvider.io) {
            writeTagAssociationDao.deleteLinksOfDeletedTransactions()
        }
    }

    suspend fun save(value: Tag): Unit = memo.save(value) {
        writeTagDao.save(with(mapper) { it.toEntity() })
    }

    suspend fun deleteById(id: TagId): Unit = memo.deleteById(
        id = id,
        deleteByIdOperation = {
            // One database transaction: a tag isn't left without its links, nor its links without it.
            databaseTransaction.run {
                writeTagAssociationDao.deleteAssociationsByTagId(it.value)
                writeTagDao.deleteById(it.value)
            }
        }
    )

    suspend fun deleteAll(): Unit = memo.deleteAll {
        writeTagAssociationDao.deleteAll()
        writeTagDao.deleteAll()
    }

    private fun List<TagId>.toRawValues(): List<UUID> = this.map { it.value }

    companion object {
        private const val MAX_SQL_LITE_QUERY_SIZE = 999
    }
}
