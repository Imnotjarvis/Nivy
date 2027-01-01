package com.nivy.transaction

import android.database.sqlite.SQLiteFullException
import com.nivy.base.SaveHaptics
import com.nivy.base.Toaster
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.repository.TagRepository
import com.nivy.domain.UserWrites
import com.nivy.transaction.EditTransactionViewEvent.TagEvent
import com.nivy.ui.R
import io.kotest.matchers.collections.shouldBeUnique
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class EditorTagsTest {

    private val transaction = UUID.randomUUID()
    private val holiday = tag("Holiday")
    private val work = tag("Work")
    private val tagRepository = mockk<TagRepository>(relaxUnitFun = true) {
        coEvery { findAll() } returns listOf(holiday, work)
        coEvery { findByAssociatedId(any<AssociationId>()) } returns emptyList()
    }
    private val toaster = mockk<Toaster>(relaxed = true)
    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)

    private fun TestScope.editorTags(stored: Boolean = true) = EditorTags(
        tagRepository = tagRepository,
        userWrites = UserWrites(toaster, saveHaptics),
        scope = this,
        transactionId = { transaction },
        stored = { stored },
    )

    @Test
    fun `the dialog lists all tags, the transaction's own among them`() = runTest {
        // given
        coEvery { tagRepository.findByAssociatedId(AssociationId(transaction)) } returns listOf(holiday)
        val tags = editorTags()

        // when
        tags.show(transaction)

        // then
        tags.all shouldBe persistentListOf(holiday, work)
        tags.associated shouldBe persistentListOf(holiday.id)
    }

    @Test
    fun `a new tag has its name, and an id of its own`() = runTest {
        // given
        val saved = mutableListOf<Tag>()
        coEvery { tagRepository.save(capture(saved)) } just runs
        val tags = editorTags()

        // when
        repeat(2) { tags.onEvent(TagEvent.SaveTag("Trip")) }
        advanceUntilIdle()

        // then
        saved.map { it.name.value } shouldBe listOf("trip", "trip")
        saved.map { it.id }.shouldBeUnique()
    }

    @Test
    fun `a tag the database refuses shows that it failed, and the list stays`() = runTest {
        // given
        coEvery { tagRepository.save(any()) } throws SQLiteFullException("database or disk is full")
        val tags = editorTags()
        tags.show(transaction)

        // when
        tags.onEvent(TagEvent.SaveTag("trip"))
        advanceUntilIdle()

        // then
        tags.all shouldBe persistentListOf(holiday, work)
        coVerify { toaster.show(R.string.msg_change_not_saved) }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
    }

    @Test
    fun `selecting a tag links it to the transaction`() = runTest {
        // given
        coEvery { tagRepository.findByAssociatedId(AssociationId(transaction)) } returns listOf(work)
        val tags = editorTags()

        // when
        tags.onEvent(TagEvent.OnTagSelect(work))
        advanceUntilIdle()

        // then
        coVerify { tagRepository.associateTagToEntity(AssociationId(transaction), work.id) }
        tags.associated shouldBe persistentListOf(work.id)
    }

    @Test
    fun `unselecting a tag unlinks it from the transaction`() = runTest {
        // given
        coEvery {
            tagRepository.findByAssociatedId(AssociationId(transaction))
        } returns listOf(holiday) andThen emptyList()
        val tags = editorTags()
        tags.show(transaction)

        // when
        tags.onEvent(TagEvent.OnTagDeSelect(holiday))
        advanceUntilIdle()

        // then
        coVerify { tagRepository.removeTagAssociation(AssociationId(transaction), holiday.id) }
        tags.associated shouldBe persistentListOf()
    }

    @Test
    fun `a search typed quickly runs once, for what was typed last`() = runTest {
        // given
        coEvery { tagRepository.findByText("w") } returns listOf(holiday, work)
        coEvery { tagRepository.findByText("wo") } returns listOf(work)
        val tags = editorTags()

        // when "w", then "wo" before the search waits out
        tags.onEvent(TagEvent.OnTagSearch("w"))
        advanceTimeBy(100)
        tags.onEvent(TagEvent.OnTagSearch("wo"))
        advanceUntilIdle()

        // then
        coVerify(exactly = 0) { tagRepository.findByText("w") }
        coVerify(exactly = 1) { tagRepository.findByText("wo") }
        tags.all shouldBe persistentListOf(work)
    }

    @Test
    fun `an added tag is saved and listed`() = runTest {
        // given
        val tags = editorTags()

        // when
        tags.onEvent(TagEvent.SaveTag("Work"))
        advanceUntilIdle()

        // then
        coVerify(exactly = 1) { tagRepository.save(match { it.name.value == "work" }) }
        tags.all shouldBe persistentListOf(holiday, work)
    }

    @Test
    fun `an edited or deleted tag lists the tags as they are then`() = runTest {
        // given
        val office = work.copy(name = NotBlankTrimmedString.unsafe("Office"))
        coEvery { tagRepository.findAll() } returns listOf(holiday, office) andThen listOf(office)
        val tags = editorTags()

        // when
        tags.onEvent(TagEvent.OnTagEdit(office))
        advanceUntilIdle()

        // then
        coVerify { tagRepository.save(office) }
        tags.all shouldBe persistentListOf(holiday, office)

        // when
        tags.onEvent(TagEvent.OnTagDelete(holiday))
        advanceUntilIdle()

        // then
        coVerify { tagRepository.deleteById(holiday.id) }
        tags.all shouldBe persistentListOf(office)
    }

    @Test
    fun `the phone clicks for a tag added and one renamed, not for one linked, unlinked or deleted`() = runTest {
        // given
        val tags = editorTags()

        // when
        tags.onEvent(TagEvent.OnTagSelect(work))
        tags.onEvent(TagEvent.OnTagDeSelect(work))
        tags.onEvent(TagEvent.OnTagDelete(holiday))
        advanceUntilIdle()

        // then
        verify { saveHaptics wasNot Called }

        // when
        tags.onEvent(TagEvent.SaveTag("Work"))
        tags.onEvent(TagEvent.OnTagEdit(work))
        advanceUntilIdle()

        // then
        verify(exactly = 2) { saveHaptics.ended(saved = true) }
    }

    @Test
    fun `a name of spaces adds no tag, and nothing clicks`() = runTest {
        // given
        val tags = editorTags()

        // when
        tags.onEvent(TagEvent.SaveTag("  "))
        advanceUntilIdle()

        // then
        coVerify(exactly = 0) { tagRepository.save(any()) }
        verify { saveHaptics wasNot Called }
    }

    @Test
    fun `a search lists the tags it matches, half a second after it's typed`() = runTest {
        // given
        coEvery { tagRepository.findByText("ho") } returns listOf(holiday)
        val tags = editorTags()

        // when
        tags.onEvent(TagEvent.OnTagSearch("ho"))
        advanceTimeBy(499)
        runCurrent()

        // then
        coVerify(exactly = 0) { tagRepository.findByText(any()) }

        // when
        advanceTimeBy(2)
        runCurrent()

        // then
        tags.all shouldBe persistentListOf(holiday)
    }

    @Test
    fun `a copy of the transaction has its tags once the copying is done`() = runTest {
        // given
        val copy = UUID.randomUUID()
        coEvery { tagRepository.findByAssociatedId(AssociationId(transaction)) } returns listOf(holiday)
        coEvery { tagRepository.findByIds(listOf(holiday.id)) } returns listOf(holiday)
        val tags = editorTags()
        tags.show(transaction)

        // when
        tags.linkTo(copy)

        // then
        coVerify(exactly = 1) { tagRepository.associateTagToEntity(AssociationId(copy), holiday.id) }
        coVerify(exactly = 0) { tagRepository.associateTagToEntity(AssociationId(transaction), any()) }
    }

    @Test
    fun `a new transaction's tags are kept until it's saved, then linked to it`() = runTest {
        // given
        coEvery { tagRepository.findByIds(listOf(work.id)) } returns listOf(work)
        val tags = editorTags(stored = false)
        tags.show(transaction)

        // when
        tags.onEvent(TagEvent.OnTagSelect(holiday))
        tags.onEvent(TagEvent.OnTagSelect(work))
        tags.onEvent(TagEvent.OnTagDeSelect(holiday))
        advanceUntilIdle()

        // then
        tags.associated shouldBe persistentListOf(work.id)
        coVerify(exactly = 0) { tagRepository.associateTagToEntity(any(), any()) }
        coVerify(exactly = 0) { tagRepository.removeTagAssociation(any(), any()) }

        // when
        tags.linkTo(transaction)

        // then
        coVerify(exactly = 1) { tagRepository.associateTagToEntity(AssociationId(transaction), work.id) }
        coVerify(exactly = 0) { tagRepository.associateTagToEntity(any(), holiday.id) }
    }

    @Test
    fun `a deleted tag is no longer one of the transaction's`() = runTest {
        // given
        coEvery { tagRepository.findByAssociatedId(AssociationId(transaction)) } returns listOf(holiday, work)
        coEvery { tagRepository.findAll() } returns listOf(holiday, work) andThen listOf(work)
        val tags = editorTags()
        tags.show(transaction)

        // when
        tags.onEvent(TagEvent.OnTagDelete(holiday))
        advanceUntilIdle()

        // then
        tags.all shouldBe persistentListOf(work)
        tags.associated shouldBe persistentListOf(work.id)
    }

    @Test
    fun `the transaction's tags are named in the list's order, whatever a search leaves of it`() = runTest {
        // given
        coEvery { tagRepository.findAll() } returns listOf(holiday, tag("Home"), work)
        coEvery { tagRepository.findByAssociatedId(AssociationId(transaction)) } returns listOf(work, holiday)
        coEvery { tagRepository.findByText("ho") } returns listOf(holiday)
        val tags = editorTags()
        tags.show(transaction)

        // then
        tags.names shouldBe listOf("Holiday", "Work")

        // when
        tags.onEvent(TagEvent.OnTagSearch("ho"))
        advanceUntilIdle()

        // then
        tags.all shouldBe persistentListOf(holiday)
        tags.names shouldBe listOf("Holiday", "Work")
    }

    @Test
    fun `a tag chosen, renamed or deleted is named as it is then`() = runTest {
        // given
        val office = work.copy(name = NotBlankTrimmedString.unsafe("Office"))
        coEvery {
            tagRepository.findByAssociatedId(any<AssociationId>())
        } returns listOf(holiday) andThen listOf(holiday, work)
        coEvery {
            tagRepository.findAll()
        } returns listOf(holiday, work) andThen listOf(holiday, office) andThen listOf(office)
        val tags = editorTags()
        tags.show(transaction)

        listOf(
            TagEvent.OnTagSelect(work) to listOf("Holiday", "Work"),
            TagEvent.OnTagEdit(office) to listOf("Holiday", "Office"),
            TagEvent.OnTagDelete(holiday) to listOf("Office"),
        ).forEach { (event, named) ->
            // when
            tags.onEvent(event)
            advanceUntilIdle()

            // then
            tags.names shouldBe named
        }
    }
}

private fun tag(name: String) = Tag(
    id = TagId(UUID.nameUUIDFromBytes(name.toByteArray())),
    name = NotBlankTrimmedString.unsafe(name),
    creationTimestamp = Instant.EPOCH,
)
