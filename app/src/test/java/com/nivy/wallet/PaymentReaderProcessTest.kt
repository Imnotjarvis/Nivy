package com.nivy.wallet

import com.nivy.paymentreader.Handover
import io.kotest.matchers.collections.shouldBeIn
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * What reads notifications runs in a process of its own, which Android keeps offline. Read from the
 * manifest that's installed, with what every module and library adds to it.
 */
class PaymentReaderProcessTest {
    private val manifest = DocumentBuilderFactory.newInstance()
        .apply { isNamespaceAware = true }
        .newDocumentBuilder()
        .parse(File(System.getProperty("mergedManifest").shouldNotBeNull()))
        .documentElement
    private val application = manifest.children("application").single()
    private val components = ComponentTags.flatMap { application.children(it) }
    private val processes = application.children("processes").single().children("process")

    // Android keeps notification access under this name: it must never change.
    private val reader = application.children("service")
        .single { it.android("name") == "com.nivy.paymentreader.PaymentListener" }

    @Test
    fun `the reader runs in a process without internet, and nothing else runs there`() {
        val offline = processes.filter { process ->
            process.children("deny-permission").any { it.android("name") == "android.permission.INTERNET" } &&
                process.children("allow-permission").isEmpty()
        }

        offline.map { it.android("process") } shouldContainExactly listOf(ReaderProcess)
        components.filter { it.android("process") == ReaderProcess } shouldContainExactly listOf(reader)
    }

    @Test
    fun `every process a component runs in is declared, or Android refuses to install the app`() {
        val declared = processes.map { it.android("process") }

        // The app's own, which has no name.
        (components + application).forEach { it.android("process") shouldBeIn declared }
    }

    @Test
    fun `only Android can connect to the reader`() {
        reader.android("exported") shouldBe "false"
        reader.android("permission") shouldBe "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"
    }

    @Test
    fun `the reader finds the app's own process where it hands payments over, and nobody else does`() {
        // It fails to start without it, so it's never off.
        val handover = application.children("provider")
            .single { it.android("authorities") == Handover.authority(manifest.getAttribute("package")) }

        handover.android("name") shouldBe "com.nivy.paymentnotifications.PaymentHandover"
        handover.android("process") shouldBe null
        handover.android("enabled") shouldBe null
        handover.android("exported") shouldBe "false"
        handover.android("grantUriPermissions") shouldBe "false"
    }

    @Test
    fun `only Nivy's own notification takes a payment back`() {
        application.children("receiver")
            .single { it.android("name") == "com.nivy.paymentnotifications.UndoPaymentReceiver" }
            .android("exported") shouldBe "false"
    }

    private fun Element.children(tag: String): List<Element> =
        generateSequence(firstChild, Node::getNextSibling)
            .filterIsInstance<Element>()
            .filter { it.tagName == tag }
            .toList()

    private fun Element.android(name: String): String? =
        getAttributeNodeNS("http://schemas.android.com/apk/res/android", name)?.value

    private companion object {
        const val ReaderProcess = ":reader"
        val ComponentTags = listOf("activity", "activity-alias", "service", "receiver", "provider")
    }
}
