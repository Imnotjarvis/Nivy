package com.nivy.wallet

import android.content.Intent
import com.nivy.base.model.TransactionType
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** How Nivy is opened from outside its own pages, and what Android makes of it while it's open. */
class NivyAppStarterTest {
    private val starter = NivyAppStarter(context = mockk { every { packageName } returns "com.nivy.wallet" })

    @Test
    fun `a notification opens it as its icon does, where it was left`() {
        // when
        val intent = starter.openIntent()

        // then
        intent.action shouldBe Intent.ACTION_MAIN
        intent.categories shouldBe setOf(Intent.CATEGORY_LAUNCHER)
        intent.flags shouldBe Intent.FLAG_ACTIVITY_NEW_TASK
    }

    @Test
    fun `a widget opens it anew, on its main page or on a transaction to add`() {
        // when
        val home = starter.homeIntent()
        val add = starter.addTransactionIntent(TransactionType.EXPENSE)

        // then
        home.flags shouldBe Anew
        add.action shouldBe RootViewModel.ACTION_ADD_TRANSACTION
        add.flags shouldBe Anew
    }

    // Android brings a task forward for the intent it was started with. For another, as the icon's
    // after a widget's, it starts the activity in it: a second one, unless it's singleTop.
    @Test
    fun `opened by another intent than the first, the app that's open isn't opened a second time over itself`() {
        // given: the manifest that's installed
        val manifest = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(System.getProperty("mergedManifest").shouldNotBeNull()))

        // when
        val activities = manifest.getElementsByTagName("activity")
        val root = (0 until activities.length).map { activities.item(it) as Element }
            .single { it.getAttribute("android:name") == "com.ivy.wallet.RootActivity" }

        // then
        root.getAttribute("android:launchMode") shouldBe "singleTop"
    }

    private companion object {
        const val Anew = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
    }
}
