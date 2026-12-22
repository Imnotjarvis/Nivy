package com.nivy.base.model

import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import org.junit.Test

/** Themes are stored by name: a name read back is its theme, whichever version of the app wrote it. */
class ThemeTest {
    @Test
    fun `each theme is read back from the name it's stored under`() {
        for (theme in Theme.entries) {
            withClue(theme) {
                Theme.stored(theme.name) shouldBe theme
                Json.decodeFromString<Theme>(Json.encodeToString(theme)) shouldBe theme
            }
        }
    }

    @Test
    fun `Black, the second dark theme there was, is read as Dark`() {
        Theme.stored("AMOLED_DARK") shouldBe Theme.DARK
        Json.decodeFromString<Theme>("\"AMOLED_DARK\"") shouldBe Theme.DARK
    }

    @Test
    fun `Dark is stored under its own name, which older versions read too`() {
        Json.encodeToString(Theme.DARK) shouldBe "\"DARK\""
    }

    @Test
    fun `no name, or one that isn't a theme's, is no theme`() {
        Theme.stored(null) shouldBe null
        Theme.stored("SEPIA") shouldBe null
    }
}
