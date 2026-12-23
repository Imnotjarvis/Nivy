package com.nivy.wallet

import android.database.sqlite.SQLiteFullException
import androidx.lifecycle.ViewModelStore
import com.nivy.base.Toaster
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.model.Category
import com.nivy.data.repository.CategoryRepository
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import com.nivy.domain.UserWrites
import com.nivy.ui.R
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UndoViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val dataObserver = DataObserver()
    private val offers = UndoOffers(dataObserver)
    private val toaster = mockk<Toaster>(relaxed = true)
    private val food = mockk<Category>()
    private val categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns listOf(food) }
    private var takenBack = 0

    private val viewModel by lazy {
        UndoViewModel(
            undoOffers = offers,
            dataObserver = dataObserver,
            categoryRepository = categoryRepository,
            userWrites = UserWrites(toaster, mockk()),
        )
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `an offer goes with the app it showed in, and isn't there as it opens again`() = runTest(dispatcher) {
        // given
        val app = ViewModelStore().apply { put("undo", viewModel) }
        offers.offer(Skipped) { takenBack++ }
        runCurrent()

        // when
        app.clear()

        // then
        offers.current.value shouldBe null
    }

    @Test
    fun `what was done shows for five seconds, with the categories that name it`() = runTest(dispatcher) {
        // given
        viewModel.offer shouldBe null

        // when
        offers.offer(Skipped) { takenBack++ }
        advanceTimeBy(4_900)

        // then
        viewModel.offer?.done shouldBe Skipped
        viewModel.categories shouldBe persistentListOf(food)

        // when
        advanceTimeBy(200)

        // then
        viewModel.offer shouldBe null
        offers.current.value shouldBe null
        takenBack shouldBe 0
    }

    @Test
    fun `what the app added by itself shows for eight seconds`() = runTest(dispatcher) {
        // given
        viewModel.offer shouldBe null

        // when
        offers.offer(Undoable.AddedAutomatically(emptyList())) { takenBack++ }
        advanceTimeBy(7_900)

        // then
        viewModel.offer?.done shouldBe Undoable.AddedAutomatically(emptyList())

        // when
        advanceTimeBy(200)

        // then
        viewModel.offer shouldBe null
    }

    @Test
    fun `the latest thing done has its own five seconds`() = runTest(dispatcher) {
        // given
        viewModel.offer shouldBe null
        offers.offer(Skipped) { takenBack++ }
        advanceTimeBy(4_000)

        // when
        offers.offer(Skipped) { takenBack += 10 }
        advanceTimeBy(4_000)
        viewModel.undo()
        runCurrent()

        // then
        takenBack shouldBe 10
    }

    @Test
    fun `Undo takes it back, and the page on screen loads again`() = runTest(dispatcher) {
        // given
        viewModel.outsideChanges shouldBe 0
        offers.offer(Skipped) { takenBack++ }
        runCurrent()

        // when: a second tap comes before the message is gone
        viewModel.undo()
        viewModel.undo()
        runCurrent()

        // then
        takenBack shouldBe 1
        viewModel.offer shouldBe null
        viewModel.outsideChanges shouldBe 1
    }

    @Test
    fun `an Undo the database refuses says so`() = runTest(dispatcher) {
        // given
        viewModel.offer shouldBe null
        offers.offer(Skipped) { throw SQLiteFullException("database or disk is full") }
        runCurrent()

        // when
        viewModel.undo()
        runCurrent()

        // then
        coVerify { toaster.show(R.string.msg_change_not_saved) }
        viewModel.outsideChanges shouldBe 0
    }

    @Test
    fun `once all the data is replaced, nothing of it can be taken back`() = runTest(dispatcher) {
        // given
        viewModel.offer shouldBe null
        offers.offer(Skipped) { takenBack++ }
        runCurrent()

        // when: a backup restored, or all data deleted
        dataObserver.post(DataWriteEvent.AllDataChange)
        runCurrent()

        // then
        viewModel.offer shouldBe null
        offers.current.value shouldBe null
    }

    private companion object {
        val Skipped = Undoable.Skipped(emptyList())
    }
}
