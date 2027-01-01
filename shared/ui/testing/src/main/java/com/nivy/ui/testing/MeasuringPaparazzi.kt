package com.nivy.ui.testing

import android.os.Handler
import android.os.Looper
import androidx.compose.ui.platform.AndroidUiDispatcher
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.Snapshot
import app.cash.paparazzi.SnapshotHandler
import java.awt.image.BufferedImage
import kotlin.coroutines.ContinuationInterceptor

/**
 * Paparazzi drawing a Pixel 6 Pro's frame at its full resolution, without the system bars, and
 * handing each frame to [onFrame] for the test to measure, rather than writing or verifying it.
 * [screenHeight], in pixels, makes the frame taller, to measure a whole screen that scrolls.
 * Effects and animations run from frame to frame (`gif`), whatever the tests before left queued.
 */
fun measuringPaparazzi(
    screenHeight: Int = DeviceConfig.PIXEL_6_PRO.screenHeight,
    onFrame: (BufferedImage) -> Unit,
) = Paparazzi(
    deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(screenHeight = screenHeight),
    showSystemUi = false,
    useDeviceResolution = true,
    snapshotHandler = object : SnapshotHandler {
        override fun newFrameHandler(snapshot: Snapshot, frameCount: Int, fps: Int): SnapshotHandler.FrameHandler {
            releaseComposeMainDispatcher()
            readyForKeyboard()
            return object : SnapshotHandler.FrameHandler {
                override fun handle(image: BufferedImage) = onFrame(image)

                override fun close() = Unit
            }
        }

        override fun close() = Unit
    },
)

/**
 * Lets Compose's main dispatcher post again. Paparazzi ends each test dropping what's still queued
 * on the main thread, but the dispatcher, one for the whole test run, still counts what it posted
 * there as pending, and never posts again: after a test that left work queued (an effect started
 * on its last frame, or a setting put back once its picture is taken), the effects and animations
 * of the tests after never run, nor does what they draw compose again once it's measured. Running
 * its callback runs what it holds and clears that. The field is Compose's own: renamed, this fails
 * here, rather than the tests that go frame by frame failing for no clear reason.
 */
fun releaseComposeMainDispatcher() {
    val dispatcher = checkNotNull(AndroidUiDispatcher.Main[ContinuationInterceptor])
    val callback = dispatcher.javaClass.getDeclaredField("dispatchCallback")
        .apply { isAccessible = true }
        .get(dispatcher) as Runnable
    callback.run()
}

/**
 * Lets a field typed in ask for the phone's keyboard. Android times how long that takes, and starts a
 * background thread for it the first time in a test run. Here the thread ends as soon as it starts: on
 * a busy machine it was gone before Android had its looper, which failed that test and each later one
 * of the run with a keyboard. With a handler in its place no thread starts, and nothing is ever posted
 * to it. The field is Android's own: renamed, this fails here, rather than a test now and then.
 */
internal fun readyForKeyboard() {
    Class.forName("com.android.internal.os.BackgroundThread").getDeclaredField("sHandler")
        .apply { isAccessible = true }
        .set(null, Handler(Looper.getMainLooper()))
}
