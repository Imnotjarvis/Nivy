package com.nivy.categories

import com.nivy.ui.testing.OpenedPageHeaderTest
import org.junit.Test

/** Categories' arrow and title sit where every page's do. */
class CategoriesHeaderLayoutTest : OpenedPageHeaderTest() {
    @Test
    fun `the header is where every page has it`() = assertHeader { CategoriesScreenUiTest(isDark = false) }
}
