package com.nivy.ui.testing

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.LayoutDirection
import dagger.hilt.internal.GeneratedComponentManager
import io.mockk.mockk
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/**
 * This widget as a launcher inflates it, laid out in the direction the phone reads in. Paparazzi needs
 * `appCompatEnabled = false` for it: a launcher inflates the framework's views, and RemoteViews refuse AppCompat's.
 */
fun Paparazzi.inflated(widget: RemoteViews): View = widget.apply(context, FrameLayout(context))
    // What the launcher's own views would hand down to it.
    .apply { layoutDirection = context.resources.configuration.layoutDirection }

/** Lays [view] out in a widget [size] large, as a launcher does. */
fun Paparazzi.layOut(view: View, size: DpSize) {
    val width = pixels(size.width)
    val height = pixels(size.height)
    view.measure(
        View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
    )
    view.layout(0, 0, width, height)
}

/** [widget], [size] large, on a home screen, with 16 dp of the wallpaper around it. */
fun Paparazzi.onHomeScreen(widget: View, size: DpSize): View = FrameLayout(context).apply {
    setBackgroundColor(HomeScreen)
    pixels(16.dp).let { setPadding(it, it, it, it) }
    addView(widget, FrameLayout.LayoutParams(pixels(size.width), pixels(size.height)))
}

/** [size] in this phone's pixels. */
fun Paparazzi.pixels(size: Dp): Int = (size.value * context.resources.displayMetrics.density).roundToInt()

/**
 * What [block] gives on [phone] set to Arabic, which a launcher lays its widgets out from right to left on:
 * Paparazzi needs `supportsRtl = true` for it, as a launcher does. The phone is in its own language again
 * after it.
 */
fun <T> Paparazzi.inArabic(phone: DeviceConfig = DeviceConfig.PIXEL_6_PRO, block: () -> T): T {
    val language = Locale.getDefault()
    Locale.setDefault(Arabic)
    return try {
        unsafeUpdateConfig(
            deviceConfig = phone.copy(locale = Arabic.language, layoutDirection = LayoutDirection.RTL),
        )
        block()
    } finally {
        Locale.setDefault(language)
        unsafeUpdateConfig(deviceConfig = phone)
    }
}

/** This view and all in it, each before what it holds. */
fun View.all(): List<View> = listOf(this) +
    if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() } else emptyList()

/** What TalkBack can read of this view and all in it, in order. */
fun View.read(): List<String> = all().mapNotNull { it.contentDescription?.toString() }

/** Where [view] is in this one, which holds it. */
fun View.placeOf(view: View): Rect = Rect(0, 0, view.width, view.height)
    .also { (this as ViewGroup).offsetDescendantRectToMyCoords(view, it) }

/** The color a launcher tints this picture with. Android has it in the picture's filter, without a public name. */
fun ImageView.tint(): Color {
    val tint = checkNotNull(colorFilter)
    return Color(tint.javaClass.getDeclaredMethod("getColor").apply { isAccessible = true }.invoke(tint) as Int)
}

/**
 * [phone] with the app running on it, for what asks the app for an entry point of Hilt's: [component] is
 * that entry point, and a GeneratedComponent, as Hilt's own are. Paparazzi's phone has no service for widgets,
 * which Glance asks for as it draws one, and no folder of its own for what Glance keeps of it: here it's [files].
 */
class PhoneWithApp(
    phone: Context,
    private val component: Any,
    private val files: File,
) : Application(), GeneratedComponentManager<Any> {
    init {
        attachBaseContext(phone)
    }

    override fun getApplicationContext(): Context = this

    override fun getFilesDir(): File = files

    override fun getSystemService(name: String): Any? =
        if (name == APPWIDGET_SERVICE) mockk<AppWidgetManager>(relaxed = true) else super.getSystemService(name)

    override fun generatedComponent(): Any = component
}

private const val HomeScreen = 0xFF3A4A5C.toInt()

// As the Emirates write it, with the digits the app's fonts have.
private val Arabic = Locale.forLanguageTag("ar-AE")
