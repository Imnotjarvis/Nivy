package com.nivy.home

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContainOnly
import io.kotest.matchers.collections.shouldExist
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.LocalDateTime

/**
 * Home's list under a finger, as its search bar comes out from under the header and goes back: the
 * transactions move with the totals, as far under them on every frame as at rest. Once the bar is
 * still, they slide to their new places again when what's over them changes.
 */
@OptIn(ExperimentalAnimationApi::class, ExperimentalFoundationApi::class)
class PullToSearchMotionTest : FingerTest() {
    // Where the totals and the last transaction are on a frame, in px from the screen's top.
    private data class Frame(val totals: Float, val transaction: Float)

    private val frames = mutableListOf<Frame>()

    // Few enough days for the last one to stay on screen, enough for the list to scroll.
    private var days by mutableIntStateOf(3)

    @Test
    fun `the transactions move with the totals as the search bar is pulled out, and pushed back`() {
        // when: past all of the bar, then back up, the list scrolling on once it's gone
        touches({ Home() }) {
            touch(listOf(Middle, Middle + Offset(0f, 1.25f * Slot)))
            rest()
            touch(listOf(Middle, Middle - Offset(0f, 1.5f * Slot)))
        }

        // then
        frames.maxOf { it.totals } shouldBe frames.first().totals + Slot
        frames.last().totals shouldBeLessThan frames.first().totals
        assertTogether()
    }

    @Test
    fun `they move with them as the bar comes and goes in a frame`() {
        // when
        touches({ Home() }) {
            touch(listOf(Middle, Middle + Offset(0f, 1.5f * Slot)), legFrames = 1)
            rest()
            touch(listOf(Middle, Middle - Offset(0f, 1.5f * Slot)), legFrames = 1)
        }

        // then
        frames.maxOf { it.totals } shouldBe frames.first().totals + Slot
        assertTogether()
    }

    @Test
    fun `they move with them as the bar, let go part way, opens or closes`() {
        // when
        touches({ Home() }) {
            touch(listOf(Middle, Middle + Offset(0f, 0.75f * Slot)), legFrames = 5)
            rest()
            touch(listOf(Middle, Middle - Offset(0f, 0.75f * Slot)), legFrames = 5)
        }

        // then
        frames.maxOf { it.totals } shouldBe frames.first().totals + Slot
        frames.last().totals shouldBe frames.first().totals
        assertTogether()
    }

    @Test
    fun `once the bar is still, a day added over them slides them down`() {
        // given
        days = 1

        // when
        var added = 0
        touches({ Home() }) {
            touch(listOf(Middle, Middle + Offset(0f, 1.25f * Slot)))
            rest()
            added = frames.size
            days = 2
            rest()
        }

        // then
        val places = frames.drop(added).map { it.transaction }
        places shouldExist { it > places.first() && it < places.last() }
    }

    private fun assertTogether() {
        val atRest = frames.first()
        frames.map { it.transaction - it.totals } shouldContainOnly setOf(atRest.transaction - atRest.totals)
    }

    @Composable
    private fun Home() {
        NivyPreview(theme = Theme.LIGHT, timeProvider = Today) {
            NivyMaterial3Preview {
                HomeUi(uiState = homeWith(days), onEvent = {}, listState = rememberLazyListState())
            }
        }
        LaunchedEffect(Unit) {
            while (true) {
                withFrameNanos {}
                frames += Frame(part("home_balance").top, part("transaction_card").top)
            }
        }
    }
}

// The sample's month with its first [days], a transaction each, the latest over the others.
private fun homeWith(days: Int) = ScrollableHome.copy(
    history = ScrollableHome.history.takeLast(2 * days).toImmutableList(),
)

// January 24, 2023, noon, in UTC: the sample's month is this one.
private val Today = FixedTimeProvider(LocalDateTime.of(2023, 1, 24, 12, 0))

// In px at 2 a dp: on the list, clear of its header, and all of the search bar's slot.
private val Middle = Offset(400f, 700f)
private const val Slot = 160f
