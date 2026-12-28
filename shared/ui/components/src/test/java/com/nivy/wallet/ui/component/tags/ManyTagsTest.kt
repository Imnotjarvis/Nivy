package com.nivy.wallet.ui.component.tags

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.ui.testing.FingerTest
import com.nivy.ui.testing.PhoneWindow
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThan
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.util.UUID

/** The tags' sheet with 30 tags, more than fit on a phone: a finger gets to all of it, with the keyboard open too. */
@RunWith(TestParameterInjector::class)
class ManyTagsTest(@TestParameter private val keyboard: Keyboard) : FingerTest() {
    enum class Keyboard(val height: Dp) { Closed(0.dp), Open(300.dp) }

    private val picked = mutableListOf<String>()

    @Test
    fun `scrolled to its end, the last tag and Add new are over Done, and back up, the search is there`() {
        touches({ Sheet() }) {
            // when
            touch(listOf(Offset(Middle, Low), Offset(Middle, High)), legFrames = 10)
            rest()

            // then
            part("Add new").bottom shouldBeLessThan part("Done").top
            touch(listOf(part("#Tag 30").center))

            // when
            touch(listOf(Offset(Middle, High), Offset(Middle, Low)), legFrames = 10)
            rest()

            // then
            part("Search tags").top shouldBeGreaterThan part("Tags").bottom
            touch(listOf(part("#Tag 1").center))
        }
        picked shouldContainExactly listOf("Tag 30", "Tag 1")
    }

    @Composable
    private fun Sheet() = PhoneWindow(keyboard = keyboard.height) {
        NivyPreview {
            ShowTagModal(
                onDismiss = {},
                allTagList = Tags,
                selectedTagList = persistentListOf(),
                onTagSelected = { picked += it.name.value },
                onTagDeSelected = {},
                visible = true,
                focusSearch = false,
                onTagSearch = {},
            )
        }
    }

    private companion object {
        val Tags = (1..30).map {
            Tag(
                id = TagId(UUID(0, it.toLong())),
                name = NotBlankTrimmedString.unsafe("Tag $it"),
                creationTimestamp = Instant.EPOCH,
            )
        }.toImmutableList()

        // Down the middle of what the keyboard leaves of the sheet, in pixels, two a dp.
        const val Middle = 411f
        const val Low = 1_000f
        const val High = 140f
    }
}
