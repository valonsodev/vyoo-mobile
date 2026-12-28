package dev.valonso.vyoo.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Walks through the app for `./gradlew :app:generateBaselineProfile`, which records the code it runs,
 * for Android to compile ahead of time when the app is installed.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    private val server = FakeKyoo(InstrumentationRegistry.getInstrumentation().context.assets)

    @After
    fun tearDown() = server.close()

    @Test
    fun startup() = rule.collect(APP, includeInStartupProfile = true) {
        openSignedIn(isTv = false)
    }

    @Test
    fun phone() = rule.collect(APP) {
        openSignedIn(isTv = false)
        device.findObject(By.scrollable(true)).run {
            setGestureMargin(device.displayWidth / 5)
            fling(Direction.DOWN)
            fling(Direction.UP)
        }

        waitFor(By.text("Library")).click()
        waitFor(By.text("Example show 1"))
        device.findObject(By.scrollable(true)).run {
            setGestureMargin(device.displayWidth / 5)
            fling(Direction.DOWN)
            fling(Direction.UP)
        }
        waitFor(By.text("Example show 1")).click()
        waitFor(By.text("Episodes"))
        device.findObject(By.scrollable(true)).run {
            setGestureMargin(device.displayWidth / 5)
            scroll(Direction.DOWN, 1f)
            scroll(Direction.UP, 1f)
        }

        waitFor(By.textStartsWith("Play")).click()
        waitFor(By.desc("Exit player"))
        Thread.sleep(PLAYBACK_MS)
        device.click(device.displayWidth / 2, device.displayHeight / 2)
        device.pressBack()

        waitFor(By.text("Episodes"))
        device.pressBack()
        waitFor(By.desc("Search")).click()
        waitFor(By.clazz("android.widget.EditText")).text = "show"
        waitFor(By.text("Example show 3"))
        device.pressBack()
        device.pressBack()
    }

    @Test
    fun tv() = rule.collect(APP) {
        openSignedIn(isTv = true)
        repeat(3) { device.pressDPadDown() }
        repeat(6) { device.pressDPadRight() }
        repeat(2) { device.pressDPadDown() }
        device.waitForIdle()

        device.pressDPadCenter()
        waitFor(By.text("Episodes"))
        repeat(4) { device.pressDPadDown() }
        repeat(4) { device.pressDPadUp() }
        waitFor(By.textStartsWith("Play")).click()
        waitFor(By.desc("Exit player"))
        Thread.sleep(PLAYBACK_MS)
        // The controls, a seek, and the way out.
        repeat(2) { device.pressDPadCenter() }
        repeat(2) { device.pressDPadDown() }
        repeat(3) { device.pressDPadRight() }
        Thread.sleep(PLAYBACK_MS)
    }

    /** Opens the app on Home, having added the server as a guest the first time. */
    private fun MacrobenchmarkScope.openSignedIn(isTv: Boolean) {
        pressHome()
        startActivityAndWait { it.putExtra("force_tv", isTv) }
        val first = waitFor(By.text(HOME_OR_CONNECT))
        if (first.text == "Connect") {
            waitFor(By.clazz("android.widget.EditText")).text = server.address
            waitFor(By.text("Connect")).click()
            waitFor(By.text("Continue as guest")).click()
        }
        waitFor(By.text("Latest episodes"))
        device.waitForIdle()
    }

    private fun MacrobenchmarkScope.waitFor(selector: BySelector): UiObject2 =
        checkNotNull(device.wait(Until.findObject(selector), TIMEOUT_MS)) { "Not on screen: $selector" }

    private companion object {
        const val APP = "dev.valonso.vyoo"
        const val TIMEOUT_MS = 10_000L
        const val PLAYBACK_MS = 2_000L
        val HOME_OR_CONNECT: java.util.regex.Pattern = java.util.regex.Pattern.compile("Connect|Latest episodes")
    }
}
