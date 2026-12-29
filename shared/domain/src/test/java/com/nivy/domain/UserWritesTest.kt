package com.nivy.domain

import android.database.sqlite.SQLiteFullException
import com.nivy.base.SaveHaptics
import com.nivy.base.Toaster
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException

class UserWritesTest {

    private val toaster = mockk<Toaster>(relaxed = true)
    private val saveHaptics = mockk<SaveHaptics>(relaxed = true)
    private val userWrites = UserWrites(toaster, saveHaptics)

    @Test
    fun `a write that goes through shows nothing`() = runTest {
        // given
        var written = false

        // when
        val result = userWrites.run(Failed) { written = true }

        // then
        result shouldBe true
        written shouldBe true
        coVerify(exactly = 0) { toaster.show(any<Int>()) }
        verify { saveHaptics wasNot Called }
    }

    @Test
    fun `a write the database refuses shows that it failed`() = runTest {
        // when
        val result = userWrites.run(Failed) { throw SQLiteFullException("database or disk is full") }

        // then
        result shouldBe false
        coVerify { toaster.show(Failed) }
        verify { saveHaptics wasNot Called }
    }

    @Test
    fun `a setting that can't be written shows that it failed`() = runTest {
        // when
        val result = userWrites.run(Failed) { throw IOException("No space left on device") }

        // then
        result shouldBe false
        coVerify { toaster.show(Failed) }
    }

    @Test
    fun `a button's save clicks once it's written`() = runTest {
        // when
        val result = userWrites.save(Failed) {
            verify { saveHaptics wasNot Called }
        }

        // then
        result shouldBe true
        verify(exactly = 1) { saveHaptics.ended(saved = true) }
    }

    @Test
    fun `a button's save the database refuses shows that it failed, with two clicks`() = runTest {
        // when
        val result = userWrites.save(Failed) { throw SQLiteFullException("database or disk is full") }

        // then
        result shouldBe false
        coVerify { toaster.show(Failed) }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
    }

    @Test
    fun `an editor's own save, made as things change, is silent`() = runTest {
        // when
        val saved = userWrites.save(Failed, byButton = false) {}
        val refused = userWrites.save(Failed, byButton = false) { throw SQLiteFullException("disk is full") }

        // then
        saved shouldBe true
        refused shouldBe false
        coVerify(exactly = 1) { toaster.show(Failed) }
        verify { saveHaptics wasNot Called }
    }

    @Test
    fun `a save that can't be made says why, with two clicks`() = runTest {
        // when
        userWrites.refuse(Failed)

        // then
        coVerify(exactly = 1) { toaster.show(Failed) }
        verify(exactly = 1) { saveHaptics.ended(saved = false) }
    }

    @Test
    fun `why a save can't be made can name what it's about`() = runTest {
        // when
        userWrites.refuse(Failed, "GBP", "USD")

        // then
        coVerify(exactly = 1) { toaster.show(Failed, "GBP", "USD") }
    }

    @Test
    fun `a write cut short by leaving the screen is cancelled, not failed`() = runTest {
        // when
        shouldThrow<CancellationException> {
            userWrites.save(Failed) { throw CancellationException("The screen closed") }
        }

        // then
        coVerify(exactly = 0) { toaster.show(any<Int>()) }
        verify { saveHaptics wasNot Called }
    }

    private companion object {
        const val Failed = 1
    }
}
