package com.nivy.transaction

import com.nivy.data.model.Tag
import io.kotest.matchers.collections.shouldBeUnique
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import kotlinx.coroutines.test.runTest
import org.junit.Test

class TransactionTagsTest {
    private val saved = mutableListOf<Tag>()
    private val tags = TransactionTags(
        tagRepository = mockk {
            coEvery { save(capture(saved)) } just runs
            coEvery { findAll() } returns emptyList()
        },
    )

    @Test
    fun `a new tag has its name, and an id of its own`() = runTest {
        // when
        repeat(2) { tags.saveTag("Trip") }

        // then
        saved.map { it.name.value } shouldBe listOf("trip", "trip")
        saved.map { it.id }.shouldBeUnique()
    }
}
