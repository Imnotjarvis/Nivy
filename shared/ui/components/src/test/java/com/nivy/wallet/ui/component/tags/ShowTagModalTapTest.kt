package com.nivy.wallet.ui.component.tags

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** What a tap on a tag of the tags' sheet does, with Family on the transaction and Holiday not. */
class ShowTagModalTapTest : PageTapTest() {
    private val added = mutableListOf<Tag>()
    private val removed = mutableListOf<Tag>()
    private val deleted = mutableListOf<Tag>()
    private val renamed = mutableListOf<Tag>()
    private val named = mutableListOf<String>()
    private var open by mutableStateOf(true)
    private var search by mutableStateOf("")
    private var pageIsThere by mutableStateOf(true)

    @Test
    fun `a tag that isn't on it is added, and one that is comes off`() {
        // when
        onTheSheet(tap("#Holiday"), tap("#Family"))

        // then
        added shouldBe listOf(Holiday)
        removed shouldBe listOf(Family)
    }

    @Test
    fun `the dialog that deletes a tag names it until it's gone`() {
        // when
        onTheSheet(hold("#Holiday"), tapNamed("Delete"), tap("Delete"))

        // then
        deleted shouldBe listOf(Holiday)
        read.flatten().filter { it.startsWith("Delete #") }.distinct() shouldBe listOf("Delete #Holiday?")
        lastOf("Delete #Holiday?") shouldContainAll listOf(
            "It comes off every transaction that has it. This can't be undone.",
            "Delete",
        )
    }

    @Test
    fun `the dialog that renames a tag stays as you left it until it's gone`() {
        // when
        onTheSheet(hold("#Holiday"), type("Trip", field = 1), tap("Save"))

        // then
        renamed shouldBe listOf(Holiday.copy(name = NotBlankTrimmedString.unsafe("Trip")))
        lastOfItsDialog() shouldContainAll listOf("Edit Tag Name", "Trip", "Save")
    }

    @Test
    fun `the dialog that adds a tag stays as you left it until it's gone`() {
        // when
        onTheSheet(tap("Add new"), type("Trip", field = 1), tap("Add"))

        // then
        named shouldBe listOf("Trip")
        lastOfItsDialog() shouldContainAll listOf("Tag Name", "Trip", "Add")
    }

    @Test
    fun `a name typed for a new tag and given up isn't there the next time`() {
        // when
        onTheSheet(tap("Add new"), type("Trip", field = 1), closeSheet(), tap("Add new"))

        // then
        named shouldBe emptyList()
        words shouldContain "Tag Name"
        words shouldNotContain "Trip"
    }

    @Test
    fun `nor is the name of the tag renamed last`() {
        // when
        onTheSheet(hold("#Holiday"), type("Trip", field = 1), closeSheet(), hold("#Family"))

        // then
        words shouldContainAll listOf("Edit Tag Name", "Family")

        // when
        onTheSheet(hold("#Holiday"), closeSheet(), tap("Add new"))

        // then
        words shouldContain "Tag Name"
        words shouldNotContain "Holiday"
    }

    @Test
    fun `a tag needs a name to be added, more than a space`() {
        // when
        onTheSheet(tap("Add new"), type(" ", field = 1), tap("Add"))

        // then: the dialog is still there
        named shouldBe emptyList()
        words shouldContain "Tag Name"
    }

    @Test
    fun `the sheet keeps what its search found as it closes, and opens again on every tag`() {
        // when
        onTheSheet(type("fam", field = 0), tap("Done"), { open = true })

        // then
        val closing = lastOf("Tags")
        closing shouldContainAll listOf("fam", "#Family")
        closing shouldNotContain "#Holiday"
        words shouldContainAll listOf("#Family", "#Holiday")
        words shouldNotContain "fam"
    }

    @Test
    fun `gone with its page, as once the app locks, it opens again on every tag too`() {
        // when
        onTheSheet(type("fam", field = 0), { pageIsThere = false }, { pageIsThere = true })

        // then
        words shouldContainAll listOf("#Family", "#Holiday")
        words shouldNotContain "fam"
    }

    /** What the dialog with a tag's name read on the last frame it was there, as it faded out. */
    private fun lastOfItsDialog(): List<String> {
        words.filter { "Tag Name" in it } shouldBe emptyList()
        return read.last { frame -> frame.any { "Tag Name" in it } }
    }

    private fun onTheSheet(vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview {
            if (!pageIsThere) return@NivyPreview
            ShowTagModal(
                onDismiss = { open = false },
                allTagList = listOf(Holiday, Family).filter { it.name.value.startsWith(search, ignoreCase = true) }
                    .toImmutableList(),
                selectedTagList = persistentListOf(Family.id),
                onTagAdd = { named += it },
                onTagEdit = { renamed += it },
                onTagDelete = { deleted += it },
                onTagSelected = { added += it },
                onTagDeSelected = { removed += it },
                visible = open,
                focusSearch = false,
                onTagSearch = { search = it },
            )
        }
    }

    private companion object {
        val Holiday = tag("Holiday", 1)
        val Family = tag("Family", 2)

        fun tag(name: String, n: Long) = Tag(
            id = TagId(UUID(0, n)),
            name = NotBlankTrimmedString.unsafe(name),
            creationTimestamp = Instant.EPOCH,
        )
    }
}
