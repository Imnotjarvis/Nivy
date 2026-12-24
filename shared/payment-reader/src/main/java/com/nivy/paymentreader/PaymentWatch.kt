package com.nivy.paymentreader

import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** A notification that's shown. Each part is taken from Android's only when it's asked for. */
internal interface Posted {
    val app: String
    val tag: String?
    val key: String
    val time: Instant

    /** Whether it's one to read: not an ongoing one, a group's summary or a conversation. */
    val single: Boolean
    val title: String?
    val text: String?

    /** The text it has when it's opened out, and the lines it lists. */
    val longText: String?
    val lines: String?
}

/** What Android does for the reader. */
internal interface Shade {
    /** Android's keys of all the notifications shown, each `user|package|id|tag|uid`. */
    fun keys(): List<String>

    /** The notifications of these [keys] alone. */
    fun posted(keys: List<String>): List<Posted>

    /** What Android writes in place of a text it hides, or null where it never does. */
    fun hiddenText(): String?

    /** Asks for no more notifications, until the main process asks for them again. */
    fun stopListening()
}

/** Nivy's main process, as the reader asks it. It may not answer: null, or false. */
internal interface MainProcess {
    /** The chosen apps, by package name, each with its name: none while the feature is off. */
    fun apps(): Map<String, String?>?

    fun listening()

    fun heard(time: Instant)

    fun hand(handed: Handed, test: Boolean): Boolean
}

/**
 * What to do with what Android tells the reader: which apps are chosen, which notifications to read,
 * and what to hand over of them. It's all done on one thread; [later] does something there after a
 * wait. [ownApp] is Nivy's own package name.
 */
internal class PaymentWatch(
    private val ownApp: String,
    private val shade: Shade,
    private val main: MainProcess,
    private val later: (Duration, () -> Unit) -> Unit,
) {
    // None until the main process answers. What's posted meanwhile is read from the shade then.
    private var apps: Map<String, String?> = emptyMap()

    /** Asks which apps are chosen, then reads what they still have in the shade. */
    fun askApps(tries: Int = 0) {
        val answer = main.apps()
        apps = answer.orEmpty()
        when {
            answer == null -> later(Waits.getOrElse(tries) { Waits.last() }) { askApps(tries + 1) }
            answer.isEmpty() -> shade.stopListening()
            else -> {
                main.listening()
                readShade()
            }
        }
    }

    /** The main process asks whether it's listening: without knowing the apps, it isn't yet. */
    fun ping() = if (apps.isEmpty()) askApps() else main.listening()

    /** Drops what isn't a chosen app's before looking at anything else of it. */
    fun posted(notification: Posted) {
        val chosen = notification.app in apps
        val test = notification.app == ownApp && notification.tag == Handover.TestTag
        if (!chosen && !test || !notification.single) return
        if (chosen) main.heard(notification.time)
        read(notification)?.let { hand(it, test) }
    }

    private fun readShade() {
        val keys = shade.keys().filter { it.split('|').getOrNull(1) in apps }
        if (keys.isNotEmpty()) shade.posted(keys).forEach(::posted)
    }

    private fun read(notification: Posted): Handed? {
        val hiddenText = shade.hiddenText()
        val said = NotificationText(
            packageName = notification.app,
            appName = apps[notification.app],
            title = notification.title,
            text = textOf(notification, hiddenText),
        )
        val keyMark = notification.key.hashCode()
        val handed = when (val reading = PaymentNotificationReader.read(said, hiddenText)) {
            is Reading.Ignored -> Handed.NotAdded(notification.app, notification.time, keyMark, reading.why)
            is Reading.Money ->
                Handed.Payment(notification.app, notification.time, keyMark, textMark(said), reading)
        }
        // Codes, offers and the like aren't told: nothing of them leaves this process.
        return handed.takeIf(Handed::isValid)
    }

    // Android can hide the text and leave the long one as it was: it's hidden all the same.
    private fun textOf(notification: Posted, hiddenText: String?): String? = hiddenText
        ?.takeIf { it == notification.text }
        ?: with(notification) { longText?.ifBlank { null } ?: text?.ifBlank { null } ?: lines }

    // One that's never answered is dropped: it's still in the shade when Android connects again.
    private fun hand(handed: Handed, test: Boolean, tries: Int = 0) {
        if (!main.hand(handed, test) && tries < Waits.size) {
            later(Waits[tries]) { hand(handed, test, tries + 1) }
        }
    }

    private companion object {
        val Waits = listOf(2.seconds, 10.seconds, 1.minutes, 5.minutes)
    }
}
