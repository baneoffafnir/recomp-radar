package app.radar.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the code paths of a typical session (start, scroll the feed, switch topics and tabs) so the release
 * build can ship them precompiled. Regenerate with: ./gradlew :app:generateBaselineProfile
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = "app.radar", includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        device.wait(Until.hasObject(By.text("Emu Radar")), 10_000)
        // Wait for the feed (cached or freshly loaded).
        device.wait(Until.hasObject(By.text("TODAY")), 30_000)

        fun feed() = device.findObjects(By.scrollable(true)).maxByOrNull { it.visibleBounds.height() }
        feed()?.let { list ->
            list.setGestureMargin(device.displayWidth / 5)
            repeat(2) { list.fling(Direction.DOWN); device.waitForIdle() }
            list.fling(Direction.UP); device.waitForIdle()
        }

        for (topic in listOf("Releases", "Videos", "All")) {
            device.findObject(By.text(topic))?.click()
            device.waitForIdle()
            feed()?.fling(Direction.DOWN)
            device.waitForIdle()
        }
        for (tab in listOf("Saved", "Sources", "Settings", "Radar")) {
            (device.findObject(By.text(tab)) ?: device.findObject(By.desc(tab)))?.click()
            device.waitForIdle()
        }
    }
}
