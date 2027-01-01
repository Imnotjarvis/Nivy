package com.nivy.wallet.utils

import android.view.MotionEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.nivy.ui.testing.FingerTest
import io.kotest.matchers.shouldBe
import org.junit.Test

/** A swipe over a month: to the left for the next one, to the right for the one before. */
class HorizontalSwipeTest : FingerTest() {
    private val told = mutableListOf<String>()

    @Test
    fun `a swipe is told once it's long enough, and once however far it goes`() {
        // when
        touches({ Month() }) {
            touch(listOf(Start, Start + Offset(-Sensitivity * 3, 0f)), legFrames = Leg)
            touch(listOf(Start, Start + Offset(Sensitivity * 3, 0f)), legFrames = Leg)
            touch(listOf(Start, Start + Offset(Sensitivity / 2, 0f)), legFrames = Leg)
        }

        // then
        told shouldBe listOf("next", "before")
    }

    @Test
    fun `the swipe after one that the phone took away is told too`() {
        // given
        val left = listOf(Start, Start + Offset(-Sensitivity * 3, 0f))

        // when
        touches({ Month() }) {
            touch(left, legFrames = Leg, end = MotionEvent.ACTION_CANCEL)
            touch(left, legFrames = Leg)
        }

        // then
        told shouldBe listOf("next", "next")
    }

    @Composable
    private fun Month() = Box(
        Modifier.fillMaxSize().horizontalSwipeListener(
            sensitivity = Sensitivity.toInt(),
            onSwipeLeft = { told += "next" },
            onSwipeRight = { told += "before" },
        )
    )

    private companion object {
        // In px, as the finger's points are.
        const val Sensitivity = 75f
        val Start = Offset(360f, 400f)
        const val Leg = 10
    }
}
