package com.nivy.wallet.ui.component.tags

import androidx.compose.foundation.ExperimentalFoundationApi
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** What a tap on a tag of the tags' sheet does, with Family on the transaction and Holiday not. */
@OptIn(ExperimentalFoundationApi::class)
class ShowTagModalTapTest : PageTapTest() {
    private val added = mutableListOf<Tag>()
    private val removed = mutableListOf<Tag>()

    @Test
    fun `a tag that isn't on it is added, and one that is comes off`() {
        // when
        onTheSheet(tap("#Holiday"), tap("#Family"))

        // then
        added shouldBe listOf(Holiday)
        removed shouldBe listOf(Family)
    }

    private fun onTheSheet(vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview {
            ShowTagModal(
                onDismiss = {},
                allTagList = persistentListOf(Holiday, Family),
                selectedTagList = persistentListOf(Family.id),
                onTagAdd = {},
                onTagEdit = { _, _ -> },
                onTagDelete = {},
                onTagSelected = { added += it },
                onTagDeSelected = { removed += it },
                visible = true,
                focusSearch = false,
                onTagSearch = {},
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
