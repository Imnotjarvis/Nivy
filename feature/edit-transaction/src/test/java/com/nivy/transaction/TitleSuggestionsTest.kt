package com.nivy.transaction

import com.nivy.base.TestDispatchersProvider
import com.nivy.wallet.domain.logic.SmartTitleSuggestionsLogic
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class TitleSuggestionsTest {
    private val account = UUID.randomUUID()
    private val logic = mockk<SmartTitleSuggestionsLogic> {
        coEvery { suggest(any(), any(), any()) } returns emptyList()
    }

    private fun TestScope.titleSuggestions(turnedOn: Boolean) = TitleSuggestions(
        smartTitleSuggestionsLogic = logic,
        features = mockk { coEvery { showTitleSuggestions.isEnabled(any()) } returns turnedOn },
        context = mockk(),
        scope = this,
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `a title typed quickly is looked up once, as it was typed last, once typing pauses`() = runTest {
        // given
        val suggestions = titleSuggestions(turnedOn = true)

        // when
        listOf("L", "Lu", "Lun").forEach {
            suggestions.update(title = it, categoryId = null, accountId = account)
            advanceTimeBy(149)
            runCurrent()
        }

        // then
        verify { logic wasNot Called }

        // when
        advanceTimeBy(1)
        runCurrent()

        // then
        coVerify(exactly = 1) { logic.suggest(any(), any(), any()) }
        coVerify(exactly = 1) { logic.suggest(title = "Lun", categoryId = null, accountId = account) }
    }

    @Test
    fun `no title is looked up while suggestions are turned off`() = runTest {
        // given
        val suggestions = titleSuggestions(turnedOn = false)

        // when
        suggestions.update(title = "Lunch", categoryId = null, accountId = account)
        advanceUntilIdle()

        // then
        verify { logic wasNot Called }
    }
}
