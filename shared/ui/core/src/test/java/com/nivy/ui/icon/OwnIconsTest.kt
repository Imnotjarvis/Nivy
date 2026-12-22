package com.nivy.ui.icon

import io.kotest.assertions.assertSoftly
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The app's own icons are one set, whoever adds one: each a drawing of Lucide's on its 24 dp grid,
 * with lines 2 dp wide and round ends. An empty page's is drawn at 48 dp, with thinner lines.
 */
class OwnIconsTest {
    @Test
    fun `each icon says which of Lucide's drawings it is`() = everyIcon { file, _ ->
        // then
        file.useLines { it.first() } shouldStartWith "<!-- Lucide: "
    }

    @Test
    fun `each icon is as big as the others, on the same grid`() = everyIcon { file, icon ->
        // given
        val size = if (file.isForEmptyPage()) "48dp" else "24dp"

        // then
        icon.documentElement.android("width") shouldBe size
        icon.documentElement.android("height") shouldBe size
        icon.documentElement.android("viewportWidth") shouldBe "24"
        icon.documentElement.android("viewportHeight") shouldBe "24"
    }

    @Test
    fun `each icon's lines are as wide as the others', with round ends`() = everyIcon { file, icon ->
        // given
        val width = if (file.isForEmptyPage()) "1.25" else "2"

        // when
        val paths = icon.getElementsByTagName("path").let { all -> List(all.length) { all.item(it) as Element } }

        // then
        paths.shouldNotBeEmpty()
        for (path in paths) {
            path.android("strokeWidth") shouldBe width
            path.android("strokeLineCap") shouldBe "round"
            path.android("strokeLineJoin") shouldBe "round"
        }
    }
}

private fun everyIcon(check: (File, Document) -> Unit) {
    val icons = File("src/main/res/drawable").listFiles { file -> file.isOwnIcon() }.orEmpty().toList()
    icons.shouldNotBeEmpty()
    assertSoftly {
        for (file in icons) {
            withClue(file.name) { check(file, DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)) }
        }
    }
}

// The icons people pick, the widget's round buttons, which hold an icon each, and Nivy's mark
// aren't of the set.
private fun File.isOwnIcon() = OwnPrefixes.any(name::startsWith) && OtherPrefixes.none(name::startsWith)

private fun File.isForEmptyPage() = nameWithoutExtension.endsWith("_l")

private fun Element.android(attribute: String) = getAttribute("android:$attribute")

private val OwnPrefixes = listOf("ic_", "home_more_menu_")
private val OtherPrefixes = listOf("ic_custom_", "ic_vue_", "ic_widget_", "ic_nivy_mark")
