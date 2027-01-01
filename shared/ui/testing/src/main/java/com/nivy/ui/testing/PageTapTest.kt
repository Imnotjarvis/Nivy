package com.nivy.ui.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import app.cash.paparazzi.DeviceConfig
import org.junit.After
import org.junit.Before
import org.junit.Rule
import java.util.Locale

/**
 * A test that taps a page and the sheets it opens as TalkBack does, by what they read, for what a tap
 * sends and what the page reads after it ([words]).
 */
abstract class PageTapTest {
    private val phoneLanguage = Locale.getDefault()
    private lateinit var root: RootForTest

    /**
     * What the page and the sheet over it read on each frame so far, as a sheet closes too: their words,
     * and what's typed in their fields.
     */
    protected val read = mutableListOf<List<String>>()

    /** What they read on the last frame. */
    protected val words get() = read.lastOrNull().orEmpty()

    /** What they read on the last frame that had [title], a sheet's, as it faded out the first time it closed. */
    protected fun lastOf(title: String): List<String> {
        val opened = read.dropWhile { title !in it }
        check(opened.any { title !in it }) { "The sheet \"$title\" never opened, or never closed" }
        return opened.takeWhile { title in it }.last()
    }

    @get:Rule
    val paparazzi = measuringPaparazzi {
        read += nodes().flatMap { it.words() + it.typed() }
        onFrame(root)
    }

    /** How many frames a step has: as long as a sheet takes to open or close, and more where a test needs it. */
    protected open val stepFrames = 4

    /** What a kind of these tests reads on each frame besides, of the page and the sheet over it in [root]. */
    internal open fun onFrame(root: RootForTest) = Unit

    @Before
    fun speakEnglish() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun speakPhoneLanguage() {
        Locale.setDefault(phoneLanguage)
    }

    /** Draws [page] on [phone] and does [steps] in turn, each once what the one before it opened is there. */
    protected fun tapThrough(
        vararg steps: () -> Unit,
        phone: DeviceConfig = phoneAt2x(),
        page: @Composable () -> Unit,
    ) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        paparazzi.gif(start = 0, end = 1_000L * (steps.size + 1) * stepFrames / Fps, fps = Fps) {
            root = LocalView.current as RootForTest
            LaunchedEffect(Unit) {
                steps.forEach { step ->
                    repeat(stepFrames) { withFrameNanos {} }
                    step()
                }
            }
            page()
        }
    }

    /** What the last that reads [text] is now, a button or a switch; null when it's only read. */
    protected fun roleOf(text: String): Role? =
        nodes().last { text in it.words() }.config.getOrNull(SemanticsProperties.Role)

    /** What the chosen one of a sheet's choices reads now; nothing with none chosen. */
    protected fun chosen(): List<String> =
        nodes().filter { it.config.getOrNull(SemanticsProperties.Selected) == true }.flatMap { it.words() }

    /** Taps the last that reads [text], as a sheet comes after the page it's over. */
    protected fun tap(text: String): () -> Unit = {
        nodes().last { text in it.words() && SemanticsActions.OnClick in it.config }.tap()
    }

    /** Taps the number keys one after another, "12.50+30". */
    protected fun keys(keys: String): Array<() -> Unit> = keys.map { tap(it.toString()) }.toTypedArray()

    /** Holds down the last that reads [text]. */
    protected fun hold(text: String): () -> Unit = {
        nodes().last { text in it.words() && SemanticsActions.OnLongClick in it.config }.hold()
    }

    /** Taps the last that has no words of its own and reads as [name], as an arrow or an icon does. */
    protected fun tapNamed(name: String): () -> Unit = { named(name).tap() }

    /** Moves the last slider that reads as [name] to [value]. */
    protected fun slide(name: String, value: Float): () -> Unit = {
        checkNotNull(named(name).config[SemanticsActions.SetProgress].action)(value)
    }

    /** Holds down the last that has no words of its own and reads as [name]. */
    protected fun holdNamed(name: String): () -> Unit = { named(name).hold() }

    /** Taps the × of the sheet that's open. */
    protected fun closeSheet(): () -> Unit = { tagged("modal_close_button").tap() }

    /** Taps the page beside the sheet that's open. */
    protected fun tapOutside(): () -> Unit = { tagged("modal_outside_blur").tap() }

    /** Types [text] in a [field], counted from 0 at the page's top, a sheet's after the page's. */
    protected fun type(text: String, field: Int): () -> Unit = {
        checkNotNull(field(field).config[SemanticsActions.SetText].action)(AnnotatedString(text))
    }

    /** Taps a [field], counted as [type] does, to type in it. */
    protected fun tapField(field: Int): () -> Unit = { field(field).tap() }

    /** Presses the phone keyboard's own key in a [field], "Done" or what else it says there. */
    protected fun pressDone(field: Int): () -> Unit = {
        checkNotNull(field(field).config[SemanticsActions.OnImeAction].action)()
    }

    /** Whether what's typed goes to [field] now. */
    protected fun isTypedIn(field: Int): Boolean =
        field(field).config.getOrNull(SemanticsProperties.Focused) == true

    private fun field(field: Int): SemanticsNode = nodes().filter { SemanticsActions.SetText in it.config }[field]

    // One that's disabled takes no tap.
    private fun SemanticsNode.tap() {
        if (SemanticsProperties.Disabled !in config) checkNotNull(config[SemanticsActions.OnClick].action)()
    }

    private fun SemanticsNode.hold() {
        checkNotNull(config[SemanticsActions.OnLongClick].action)()
    }

    private fun tagged(tag: String): SemanticsNode =
        nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == tag }

    private fun named(name: String): SemanticsNode =
        nodes().last { name in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }

    private fun nodes(): List<SemanticsNode> = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)

    private fun SemanticsNode.words(): List<String> =
        config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    private fun SemanticsNode.typed(): List<String> =
        listOfNotNull(config.getOrNull(SemanticsProperties.EditableText)?.text)

    private companion object {
        // Nobody looks at these frames, so there are no more than it takes.
        const val Fps = 10
    }
}
