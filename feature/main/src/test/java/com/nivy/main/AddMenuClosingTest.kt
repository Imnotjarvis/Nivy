package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewQuickAdd
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith

/** What a finger still does on the add menu that's closing, as it shrinks and fades out. */
@RunWith(TestParameterInjector::class)
class AddMenuClosingTest : FingerTest() {
    private val cash = previewAccount("Cash", Palette.Green, currency = "EUR")
    private val quickAdds = persistentListOf("Metro", "Coffee", "Lunch").map {
        previewQuickAdd(it, TransactionType.EXPENSE, cash, amount = 2.0, category = null)
    }.toImmutableList()

    private var open by mutableStateOf(true)
    private val added = mutableListOf<String>()

    // 80 to 200 ms after the first one, as the row's still under the finger, and as another one is.
    @Test
    fun `a second tap on a quick add adds nothing more`(@TestParameter("0", "2", "3") framesApart: Int) {
        // when
        touches({ Menu() }) {
            val coffee = part("Coffee").center
            touch(listOf(coffee))
            repeat(framesApart) { withFrameNanos {} }
            touch(listOf(coffee))
        }

        // then
        added shouldBe listOf(BarAction.add(quickAdds[1]))
    }

    @Composable
    private fun Menu() = NivyPreview {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            SampleBottomBar(
                expanded = open,
                quickAdds = quickAdds,
                baseData = AppBaseData("EUR", persistentListOf(cash), persistentListOf()),
                actions = { if (it == BarAction.CLOSE) open = false else added += it },
            )
        }
    }
}
