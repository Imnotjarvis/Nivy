package com.nivy.design.system.motion

import io.kotest.matchers.shouldBe
import org.junit.Test

class AppearTest {
    @Test
    fun `appearing takes 200 ms`() {
        // when
        val spec = appearTween<Float>()

        // then
        spec.durationMillis shouldBe AppearMillis
    }

    @Test
    fun `leaving is faster than appearing, 150 ms`() {
        // when
        val spec = leaveTween<Float>()

        // then
        spec.durationMillis shouldBe LeaveMillis
    }
}

// How long screens and dialogs take to come and to go, in ms.
private const val AppearMillis = 200
private const val LeaveMillis = 150
