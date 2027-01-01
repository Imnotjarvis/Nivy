package com.nivy.widget.balance

import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.runComposition
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.cash.turbine.test
import com.ivy.widget.balance.WalletBalanceWidgetReceiver
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import com.nivy.design.system.colors.TrueBlack
import com.nivy.design.system.colors.White
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.ui.testing.PhoneWithApp
import com.nivy.ui.testing.all
import com.nivy.ui.testing.inArabic
import com.nivy.ui.testing.inflated
import com.nivy.ui.testing.layOut
import com.nivy.ui.testing.placeOf
import com.nivy.ui.testing.read
import com.nivy.ui.testing.tint
import com.nivy.widget.look.WidgetCorners
import com.nivy.widget.look.WidgetLookSettings
import com.nivy.widget.look.WidgetNeeds
import dagger.hilt.internal.GeneratedComponent
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.comparables.shouldBeGreaterThanOrEqualTo
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Locale
import kotlin.time.Duration.Companion.seconds

/** What the balance widget is drawn with from what the worker kept for it, as TalkBack reads it, in its order. */
class WalletBalanceWidgetDrawnTest {
    // A launcher inflates the framework's views; RemoteViews refuse AppCompat's. It lays them out from right to
    // left where the phone reads so, unlike the app.
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = Phone, appCompatEnabled = false, supportsRtl = true)

    @get:Rule
    val files = TemporaryFolder()

    private val preferences = AppPreferences(InMemoryPreferencesDataStore())
    private val starter = starter()
    private val phoneLanguage = Locale.getDefault()

    @Before
    fun english() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun restore() {
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `the widget draws its three figures as the settings hide or show them`() {
        // given
        val kept = mutablePreferencesOf().apply { store(Shown) }

        // then
        amountsOf(kept) shouldBe listOf("-2,419.50 EUR", "2,500.00 EUR", "80.50 EUR")

        // when
        kept.store(Shown.copy(hidden = AmountGroup.All))

        // then
        amountsOf(kept) shouldBe Hidden
    }

    @Test
    fun `each figure hides with its own group of amounts, the others still showing`() {
        val balance = setOf(AmountGroup.BALANCES)
        val income = setOf(AmountGroup.INCOME)
        val spending = setOf(AmountGroup.SPENDING)
        val drawn = mapOf(
            balance to listOf("-**** EUR", "2,500.00 EUR", "80.50 EUR"),
            income to listOf("-2,419.50 EUR", "**** EUR", "80.50 EUR"),
            spending to listOf("-2,419.50 EUR", "2,500.00 EUR", "**** EUR"),
            balance + income to listOf("-**** EUR", "**** EUR", "80.50 EUR"),
        )
        for ((hidden, amounts) in drawn) {
            withClue(hidden) {
                amountsOf(mutablePreferencesOf().apply { store(Shown.copy(hidden = hidden)) }) shouldBe amounts
            }
        }
    }

    @Test
    fun `the widget draws its three figures in the number format the settings choose`() {
        // given
        val kept = mutablePreferencesOf().apply { store(Shown.copy(numberFormat = NumberDisplayFormat.COMMA)) }

        // then
        amountsOf(kept) shouldBe listOf("-2.419,50 EUR", "2.500,00 EUR", "80,50 EUR")
    }

    // Each amount once, with its code however many lines it's on, and each button by what it adds.
    @Test
    fun `TalkBack reads what each look shows, in order`() {
        readOf(UsualMonth, 172, 102) shouldBe listOf("Active balance", "4,812.35 EUR")
        // The code is on the next line.
        readOf(UsualMonth, 130, 102) shouldBe listOf("Active balance", "4,812.35 EUR")
        readOf(UsualMonth, 360, 102) shouldBe
            listOf("Active balance", "4,812.35 EUR", "Spent 1,187.65 EUR in Dec", "Add expense", "Add income")
        // On two lines, with the month's whole name.
        readOf(UsualMonth, 276, 102) shouldBe
            listOf("Active balance", "4,812.35 EUR", "Spent 1,187.65 EUR in December", "Add expense")
        // The glyphs before the two amounts say what they are.
        readOf(UsualMonth, 172, 220) shouldBe listOf(
            "Active balance", "4,812.35 EUR",
            "December", "Income", "2,400.00 EUR", "Expenses", "1,187.65 EUR",
            "Add expense",
        )
        readOf(UsualMonth, 130, 220) shouldBe
            listOf("Active balance", "4,812.35 EUR", "Spent in Dec", "1,187.65 EUR", "Add expense")
        readOf(UsualMonth, 360, 220) shouldBe PageWithoutLines
        readOf(UsualMonth, 360, 338) shouldBe PageWithoutLines.dropLast(3) +
            listOf("Cashflow: +1,212.35 EUR", "Left a day: 34.72 EUR") + PageWithoutLines.takeLast(3)
        readOf(UsualMonth.copy(appLocked = true), 360, 338) shouldBe listOf("App locked")
    }

    // The balance is all time's: read after "December", it would sound like the month's.
    @Test
    fun `TalkBack reads the balance with its label before the month at the end of the label's line`() {
        readOf(UsualMonth, 360, 220).take(3) shouldBe listOf("Active balance 4,812.35 EUR", "December", "Income")
        // On a line of its own over the tiles, the month comes after the two of them anyway.
        val yearBefore = UsualMonth.copy(period = "Dec 25, 2026 - Jan 24, 2027")
        readOf(yearBefore, 276, 220).take(4) shouldBe
            listOf("Active balance", "4,812.35 EUR", "Dec 25, 2026 - Jan 24, 2027", "Income")
    }

    @Test
    fun `the month's lines say what Home's say`() {
        val loss = UsualMonth.copy(expense = 2_487.65)
        val lines = mapOf(
            loss.copy(leftADay = LeftADay(-12.0, lastDay = false)) to
                listOf("Cashflow: -87.65 EUR", "Left a day: nothing"),
            loss.copy(leftADay = LeftADay(-12.0, lastDay = true)) to
                listOf("Cashflow: -87.65 EUR", "Left today: nothing"),
            UsualMonth.copy(leftADay = LeftADay(120.0, lastDay = true)) to
                listOf("Cashflow: +1,212.35 EUR", "Left today: 120.00 EUR"),
            // Without a line for what comes to nothing, nor for what there isn't.
            UsualMonth.copy(expense = 2_400.0) to listOf("Left a day: 34.72 EUR"),
            UsualMonth.copy(leftADay = null) to listOf("Cashflow: +1,212.35 EUR"),
            // In full, as on Home, though the tiles shorten a total from 100k on.
            UsualMonth.copy(income = 150_000.0, leftADay = null) to listOf("Cashflow: +148,812.35 EUR"),
        )
        for ((shown, expected) in lines) {
            withClue(expected) { linesOf(shown) shouldBe expected }
        }
    }

    @Test
    fun `hidden, the month's lines keep a sign only where it tells nothing`() {
        val loss = UsualMonth.copy(expense = 2_487.65, leftADay = LeftADay(-12.0, lastDay = false))
        val income = setOf(AmountGroup.INCOME)

        // With every amount hidden.
        linesOf(UsualMonth.copy(hidden = AmountGroup.All)) shouldBe
            listOf("Cashflow: +**** EUR", "Left a day: **** EUR")
        linesOf(loss.copy(hidden = AmountGroup.All)) shouldBe listOf("Cashflow: -**** EUR", "Left a day: nothing")

        // With the expenses showing, a sign would say whether more came in; so would the lines' colors.
        val gainAndLoss = listOf(UsualMonth, loss).map { it.copy(hidden = income, hidesFlowSign = true) }
        gainAndLoss.map { linesOf(it) }.distinct() shouldBe listOf(listOf("Cashflow: **** EUR", "Left a day: **** EUR"))
        gainAndLoss.map { lineTones(it) }.distinct() shouldBe listOf(listOf(Tone.Text, Tone.Text))
        // Nor is it left out where it comes to nothing.
        linesOf(UsualMonth.copy(expense = 2_400.0, hidden = income, hidesFlowSign = true)) shouldBe
            listOf("Cashflow: **** EUR", "Left a day: **** EUR")
    }

    @Test
    fun `a widget kept before it said which month its spending is of leaves its sentence out until it's read again`() {
        // given: drawn before the app was updated, and not since
        val kept = keptAs(
            """{"appLocked":false,"currency":"EUR","balance":4812.35,"income":2400.0,"expense":1187.65,""" +
                """"period":"December","hidden":[],"hidesFlowSign":false}"""
        )

        // then
        readOf(kept, 360, 102) shouldBe listOf("Active balance", "4,812.35 EUR", "Add expense", "Add income")
        readOf(kept, 172, 220).take(4) shouldBe listOf("Active balance", "4,812.35 EUR", "December", "Income")
    }

    // Worked out before it's drawn, the text has to come out as large as that said, and in its place.
    @Test
    fun `every text and glyph is drawn whole, inside the widget and what it's in, at any size and font size`() {
        for (fontScale in listOf(1f, 1.3f, 2f)) {
            paparazzi.unsafeUpdateConfig(deviceConfig = Phone.copy(fontScale = fontScale))
            for (size in Sizes) {
                for (shown in listOf(UsualMonth, Large, Crypto, UsualMonth.copy(appLocked = true))) {
                    withClue("$size, ${shown.words(paparazzi.context.resources)}, font size $fontScale") {
                        // when
                        val view = laidOut(shown, size)

                        // then
                        val pictures = view.all().filterIsInstance<ImageView>().filter { it.isText() }
                        pictures.shouldNotBeEmpty()
                        pictures.filterNot { it.isWhole() }.map { it.contentDescription }.shouldBeEmpty()
                    }
                }
            }
        }
    }

    @Test
    fun `on a phone that reads from right to left it's all as far from the right as elsewhere from the left`() {
        for (size in Sizes) {
            for (shown in listOf(UsualMonth, Large, Crypto).map { it.copy(numberFormat = NumberDisplayFormat.POINT) }) {
                withClue("$size, ${shown.balance} ${shown.currency}") {
                    // given
                    val usual = laidOut(shown, size)

                    // when
                    val view = paparazzi.inArabic(Phone) { laidOut(shown, size) }

                    // then: each line, glyph, tile and button at the other side, but for the odd pixels beside
                    // what's in the middle, which are at its right either way
                    view.places().size shouldBe usual.places().size
                    view.places().zip(usual.places()).forEach { (place, other) ->
                        view.width - place.right shouldBeInRange other.left - 2..other.left + 2
                        place.width() shouldBe other.width()
                        (place.top to place.bottom) shouldBe (other.top to other.bottom)
                    }
                    // and in a line the same pictures, from left to right
                    view.linesOfText().map { line -> line.pieces().map { it.width } } shouldBe
                        usual.linesOfText().map { line -> line.pieces().map { it.width } }
                    view.read() shouldBe usual.read()
                }
            }
        }
    }

    @Test
    fun `text keeps off the widget's edges and its corners' curve, whichever side the launcher begins at`() {
        for (size in Sizes) {
            for (cornerRadius in listOf(16.dp, 28.dp, 48.dp)) {
                withClue("$size, corners of $cornerRadius") {
                    val corners = WidgetCorners(cornerRadius, size)
                    val views = listOf(
                        laidOut(UsualMonth, size, cornerRadius),
                        paparazzi.inArabic(Phone) { laidOut(UsualMonth, size, cornerRadius) },
                    )
                    for (view in views) {
                        view.linesOfText().map { view.placeOf(it) }.forEach { line ->
                            // to the pixel, up or down and sideways
                            val fromTopOrFoot = dp(minOf(line.top, view.height - line.bottom) + 1)
                            val least = maxOf(8.dp, corners.curveAt(fromTopOrFoot))
                            dp(minOf(line.left, view.width - line.right) + 1) shouldBeGreaterThanOrEqualTo least
                        }
                    }
                }
            }
        }
    }

    // As vivo's phones have Glance draw before Android 15: from a receiver that no broadcast ever reached.
    @Test
    fun `a receiver that Glance makes itself has a widget that draws, with nothing injected`() = runBlocking {
        // when
        val drawn = drawnByGlance().first()

        // then
        paparazzi.inflated(drawn).read() shouldBe PageWithoutLines
        verify { starter.homeIntent() }
    }

    // Glance keeps a widget composed for a while, and doesn't ask it for its content again meanwhile.
    @Test
    fun `it's drawn in the settings' theme, and in another as soon as it's chosen, without its worker`() = runBlocking {
        // given
        preferences.saveSettings(AppSettings(theme = Theme.DARK, baseCurrency = "EUR", bufferAmount = 0.0))

        // when
        drawnByGlance().map(::pageColor).distinctUntilChanged().test(timeout = 30.seconds) {
            // then
            awaitItem() shouldBe TrueBlack

            // when
            preferences.setTheme(Theme.LIGHT)

            // then
            awaitItem() shouldBe White
        }
    }

    // The widget of a receiver as Glance keeps it composed, from what the worker kept and what the app has for it.
    @OptIn(ExperimentalGlanceApi::class)
    private fun drawnByGlance(): Flow<RemoteViews> {
        val app = mockk<WidgetNeeds>(moreInterfaces = arrayOf(GeneratedComponent::class)) {
            every { appStarter() } returns starter
            every { lookSettings() } returns WidgetLookSettings(preferences, mockk { coEvery { dp() } returns 28f })
        }
        return WalletBalanceWidgetReceiver().glanceAppWidget.runComposition(
            PhoneWithApp(paparazzi.context, app, files.root),
            // As a launcher that turns with the phone has it, upright and on its side: the smaller is drawn here.
            sizes = listOf(DpSize(360.dp, 220.dp), DpSize(640.dp, 160.dp)),
            state = kept(UsualMonth),
        )
    }

    // What the launcher tints the widget's page with, the first picture in it.
    private fun pageColor(widget: RemoteViews): Color =
        paparazzi.inflated(widget).all().filterIsInstance<ImageView>().first().tint()

    private fun laidOut(shown: WalletBalanceWidgetNumbers.Shown, size: DpSize, cornerRadius: Dp = 28.dp): View =
        paparazzi.inflated(paparazzi.remoteViews(kept(shown), size, UsualLook.copy(cornerRadius = cornerRadius)))
            .also { paparazzi.layOut(it, size) }

    // What's drawn on it, each line of text as one.
    private fun View.places(): List<Rect> = all().filterIsInstance<ImageView>()
        .map { if (it.isText()) it.parent as View else it }
        .distinct()
        .map { placeOf(it) }

    private fun View.linesOfText(): List<ViewGroup> = all().filterIsInstance<ImageView>().filter { it.isText() }
        .map { it.parent as ViewGroup }
        .distinct()

    private fun ViewGroup.pieces(): List<View> = (0 until childCount).map { getChildAt(it) }.sortedBy { it.left }

    private fun dp(pixels: Int): Dp = Dp(pixels / paparazzi.context.resources.displayMetrics.density)

    // A fill's as large as what it fills; a text is as large as it is, and a picture of its own.
    private fun ImageView.isText(): Boolean = drawable is BitmapDrawable

    private fun ImageView.isWhole(): Boolean {
        if (width != drawable.intrinsicWidth || height != drawable.intrinsicHeight) return false
        var left = left
        var top = top
        var inside = parent as? View
        while (inside != null) {
            val room = Rect(0, 0, inside.width, inside.height)
            if (!room.contains(Rect(left, top, left + width, top + height))) return false
            left += inside.left
            top += inside.top
            inside = inside.parent as? View
        }
        return true
    }

    private fun readOf(shown: WalletBalanceWidgetNumbers.Shown, width: Int, height: Int): List<String> =
        readOf(kept(shown), width, height)

    private fun readOf(kept: Preferences, width: Int, height: Int): List<String> =
        paparazzi.inflated(paparazzi.remoteViews(kept, DpSize(width.dp, height.dp))).read()

    // The balance, the income and the expenses.
    private fun amountsOf(kept: Preferences): List<String> =
        readOf(kept, 360, 220).filter { it.endsWith(" EUR") }.map { it.removePrefix("Active balance ") }

    private fun linesOf(shown: WalletBalanceWidgetNumbers.Shown): List<String> =
        readOf(shown, 360, 338).filter { "Cashflow" in it || "Left" in it }

    private fun lineTones(shown: WalletBalanceWidgetNumbers.Shown): List<Tone> =
        (shown.words(paparazzi.context.resources) as WidgetWords.Open).monthLines.map { it.tone }

    private companion object {
        val Phone = DeviceConfig.PIXEL_6_PRO
        val Shown = UsualMonth.copy(balance = -2_419.5, income = 2_500.0, expense = 80.5)
        val Hidden = listOf("-**** EUR", "**** EUR", "**** EUR")
        val Large = UsualMonth.copy(balance = -99_999.99, income = 99_999.99, expense = 9_999.99)
        val Crypto = UsualMonth.copy(currency = "BTC", balance = 1_234.056789, income = 0.5, expense = 0.123456789)
        val PageWithoutLines = listOf(
            "Active balance 4,812.35 EUR", "December",
            "Income", "2,400.00 EUR", "Expenses", "1,187.65 EUR",
            "Add expense", "Add income", "Add transfer",
        )
        val Sizes = listOf(
            110 to 40, 110 to 56, 130 to 102, 172 to 102, 203 to 102, 130 to 220, 172 to 160, 172 to 190, 172 to 198,
            172 to 220, 239 to 420, 240 to 48, 276 to 102, 360 to 102, 240 to 198, 276 to 220, 312 to 200, 360 to 190,
            360 to 220, 312 to 312, 360 to 338,
        ).map { (width, height) -> DpSize(width.dp, height.dp) }
    }
}
