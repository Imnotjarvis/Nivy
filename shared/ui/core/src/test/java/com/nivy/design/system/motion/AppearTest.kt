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
}

// How long screens and dialogs take to come and go, in ms.
private const val AppearMillis = 200
