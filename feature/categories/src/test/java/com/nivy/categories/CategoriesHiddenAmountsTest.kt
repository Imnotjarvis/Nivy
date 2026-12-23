package com.nivy.categories

import com.nivy.ui.testing.HiddenAmountsTest
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Categories with their amounts hidden: none can be read on the cards, whole or compact. */
class CategoriesHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `no amount can be read on the categories' cards`() {
        // when
        val left = amountsLeftOn { CategoriesScreenUiTest(isDark = false) }

        // then
        left shouldBe emptySet()
        said shouldContain "Hidden"
    }

    @Test
    fun `nor on the compact ones`() {
        // when
        val left = amountsLeftOn { CategoriesScreenCompactUiTest(isDark = false) }

        // then
        left shouldBe emptySet()
        said shouldContain "Hidden"
    }
}
