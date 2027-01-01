package com.nivy.transaction

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.repository.TagRepository
import com.nivy.domain.UserWrites
import com.nivy.transaction.EditTransactionViewEvent.TagEvent
import com.nivy.ui.R
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

private const val SearchDebounceMillis = 500L

/**
 * The editor's tags: those the tag dialog lists, and the transaction's own. A stored
 * transaction's tags are saved as the dialog changes them, with [transactionId] the transaction
 * they're linked to. A new one's, which [stored] says it isn't yet, wait here until it's saved, when
 * [onSaved] links them: closed without saving, it leaves nothing behind. What's shown changes on
 * [scope]'s thread. A change the database refuses shows that it failed, through [userWrites], and
 * what's shown stays.
 */
@Stable
internal class EditorTags(
    private val tagRepository: TagRepository,
    private val userWrites: UserWrites,
    private val scope: CoroutineScope,
    private val transactionId: () -> UUID,
    private val stored: () -> Boolean,
) {
    /** The tags the dialog lists: all of them, or those its search leaves. */
    var all by mutableStateOf<ImmutableList<Tag>>(persistentListOf())
        private set
    var associated by mutableStateOf<ImmutableList<TagId>>(persistentListOf())
        private set

    // Every tag, whatever the search leaves.
    private var unsearched by mutableStateOf<ImmutableList<Tag>>(persistentListOf())

    /** The transaction's own tags by name, in the list's order, whatever the search leaves of it. */
    val names: ImmutableList<String> by derivedStateOf {
        unsearched.filter { it.id in associated }.map { it.name.value }.toImmutableList()
    }

    private var searchJob: Job? = null

    /** Lists all tags, and those linked to [transaction]. */
    suspend fun show(transaction: UUID) {
        reload()
        reloadLinked(transaction)
    }

    fun onEvent(event: TagEvent) {
        when (event) {
            is TagEvent.SaveTag -> create(event.name)
            is TagEvent.OnTagSelect -> associate(event.selectedTag)
            is TagEvent.OnTagDeSelect -> removeAssociation(event.selectedTag)
            is TagEvent.OnTagSearch -> search(event.query)
            is TagEvent.OnTagDelete -> delete(event.selectedTag)
            is TagEvent.OnTagEdit -> save(event.tag)
        }
    }

    /** Links the transaction's tags to [transaction] too, before it returns: to a copy of it. */
    suspend fun linkTo(transaction: UUID) {
        if (associated.isEmpty()) return
        // One deleted since isn't there to link.
        tagRepository.findByIds(associated).forEach {
            tagRepository.associateTagToEntity(AssociationId(transaction), it.id)
        }
    }

    /** Links a new transaction's tags, now that it's saved as [transaction]; a stored one's are already. */
    suspend fun onSaved(transaction: UUID) {
        if (!stored()) linkTo(transaction)
    }

    private suspend fun reload() {
        unsearched = tagRepository.findAll().toImmutableList()
        all = unsearched
    }

    private suspend fun reloadLinked(transaction: UUID) {
        associated = tagRepository.findByAssociatedId(AssociationId(transaction)).map(Tag::id).toImmutableList()
    }

    private fun create(name: String) {
        // Spaces alone name no tag: there's nothing to save.
        val tagName = NotBlankTrimmedString.from(name.lowercase()).getOrNull() ?: return
        save(Tag(TagId(UUID.randomUUID()), name = tagName, creationTimestamp = Instant.now()))
    }

    private fun associate(tag: Tag) {
        if (stored()) {
            write {
                val transaction = transactionId()
                tagRepository.associateTagToEntity(AssociationId(transaction), tag.id)
                reloadLinked(transaction)
            }
        } else if (tag.id !in associated) {
            associated = (associated + tag.id).toImmutableList()
        }
    }

    private fun removeAssociation(tag: Tag) {
        if (stored()) {
            write {
                val transaction = transactionId()
                tagRepository.removeTagAssociation(AssociationId(transaction), tag.id)
                reloadLinked(transaction)
            }
        } else {
            associated = (associated - tag.id).toImmutableList()
        }
    }

    // Each keystroke replaces the search still waiting: only what was typed last is searched, once
    // typing pauses.
    private fun search(query: String) {
        searchJob?.cancel()
        searchJob = scope.launch {
            delay(SearchDebounceMillis)
            val text = query.lowercase().trim()
            all = (if (text.isEmpty()) tagRepository.findAll() else tagRepository.findByText(text)).toImmutableList()
        }
    }

    private fun delete(tag: Tag) = write {
        tagRepository.deleteById(tag.id)
        reload()
        // Deleted, it's on no transaction any more, this one included.
        associated = (associated - tag.id).toImmutableList()
    }

    private fun save(tag: Tag) {
        scope.launch {
            userWrites.save(R.string.msg_change_not_saved) {
                tagRepository.save(tag)
                reload()
            }
        }
    }

    private fun write(change: suspend () -> Unit) {
        scope.launch { userWrites.run(R.string.msg_change_not_saved, change) }
    }
}
