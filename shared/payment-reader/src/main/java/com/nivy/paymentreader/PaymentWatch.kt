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

    /** Asks for no more notifications: Android ends the reader until it's asked for them again. */
    fun stopListening()

    /** Asks for the notifications again, which Android sends to a new reader. */
    fun listenAgain()
}

/** Nivy's main process, as the reader asks it. It may not answer: null, or false. */
internal interface MainProcess {
    /** The chosen apps, by package name, each with its name: none while the feature is off. */
    fun apps(): Map<String, String?>?

    fun listening()

    fun heard(time: Instant)

    fun hand(handed: Handed): Boolean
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

    /** Whether it asked Android for no more notifications, as no app is chosen. */
    @Volatile
    var stopped = false
        private set

    /** Asks which apps are chosen, then reads what they still have in the shade. */
    fun askApps(tries: Int = 0) {
        val answer = main.apps()
        apps = answer.orEmpty()
        when {
            answer == null -> later(Waits.getOrElse(tries) { Waits.last() }) { askApps(tries + 1) }
            answer.isEmpty() -> {
                stopped = true
                shade.stopListening()
            }
            // Turned on again before Android ended it: it doesn't hear any more.
            stopped -> shade.listenAgain()
            else -> {
                main.listening()
                readShade()
            }
        }
    }

    /** The main process asks whether it's listening: it isn't without knowing the apps, or once stopped. */
    fun ping() = if (stopped || apps.isEmpty()) askApps() else main.listening()

    /** Drops what isn't a chosen app's before looking at anything else of it. */
    fun posted(notification: Posted) {
        val chosen = notification.app in apps
        val test = notification.app == ownApp && notification.tag == Handover.TestTag
        if (!chosen && !test || !notification.single) return
        if (chosen) main.heard(notification.time)
        val handed = try {
            read(notification)
        } catch (_: Exception) {
            // Whatever it fails on would end this process each time it starts, as long as it's shown.
            Handed.NotAdded(notification.app, notification.time, notification.key.hashCode(), NotPayment.NoAmount)
        }
        handed?.let { hand(it) }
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
    private fun hand(handed: Handed, tries: Int = 0) {
        if (!main.hand(handed) && tries < Waits.size) later(Waits[tries]) { hand(handed, tries + 1) }
    }

    private companion object {
        val Waits = listOf(2.seconds, 10.seconds, 1.minutes, 5.minutes)
    }
}
