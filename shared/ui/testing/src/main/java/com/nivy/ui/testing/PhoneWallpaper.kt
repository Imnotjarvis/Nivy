package com.nivy.ui.testing

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.PaparazziSdk

/** A picture to have for wallpaper: one of this module's resources, at [path]. */
enum class Wallpaper(internal val path: String) {
    GREEN("/wallpapers/green.png"),
    RED("/wallpapers/red.png"),
}

/**
 * What [block] gives on a [phone] with this [wallpaper], whose colors Android's own code works out of the
 * picture. The phone is without one again after it.
 */
fun <T> Paparazzi.onWallpaper(wallpaper: Wallpaper, phone: DeviceConfig = DeviceConfig.PIXEL_6_PRO, block: () -> T): T {
    // Paparazzi's renderer takes a wallpaper, but Paparazzi has no setting for it: it's put in what
    // each picture is drawn from, which every test shares.
    val params = PaparazziSdk::class.java.getField("sessionParamsBuilder")
    val without = checkNotNull(params.get(null))
    val key = Class.forName("com.android.layoutlib.bridge.android.RenderParamsFlags")
        .getField("FLAG_KEY_WALLPAPER_PATH").get(null)
    val plusFlag = without.javaClass.methods.single { it.name == "plusFlag" }
    params.set(null, plusFlag.invoke(without, key, wallpaper.path))
    return try {
        unsafeUpdateConfig(deviceConfig = phone)
        block()
    } finally {
        params.set(null, without)
        unsafeUpdateConfig(deviceConfig = phone)
    }
}
