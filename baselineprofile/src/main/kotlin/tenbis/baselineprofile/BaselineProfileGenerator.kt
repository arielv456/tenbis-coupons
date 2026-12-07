package tenbis.baselineprofile

import android.content.Intent
import android.os.Build
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The journeys that must be fast: cold start on the vouchers list, the checkout from the amount to
 * the barcodes, and the other two tabs. Runs on made-up vouchers (the "demo" launch extra), never
 * on a real 10bis account.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        // The demo launch wipes the vouchers stored on the device, and the phone is the only copy.
        check(isEmulator()) { "Run the baseline profile only on an emulator: it erases the stored vouchers." }
        collect()
    }

    private fun isEmulator(): Boolean =
        Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish") || Build.FINGERPRINT.contains("generic")

    private fun collect() =
        rule.collect(packageName = PACKAGE, includeInStartupProfile = true) {
            pressHome()
            startActivityAndWait(
                Intent(Intent.ACTION_MAIN).apply {
                    setClassName(PACKAGE, "tenbis.app.MainActivity")
                    putExtra("demo", "full")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                },
            )
            device.wait(Until.hasObject(By.text("לקופה")), TIMEOUT)

            // The vouchers list.
            device.findObject(By.scrollable(true))?.let { list ->
                list.scroll(Direction.DOWN, 1f)
                list.scroll(Direction.UP, 1f)
            }

            // The checkout: amount, a few barcodes, then out.
            tap(By.text("לקופה"))
            device.wait(Until.hasObject(By.textStartsWith("להציג")), TIMEOUT)
            device.findObject(By.clazz("android.widget.EditText"))?.text = "45"
            device.wait(Until.hasObject(By.textStartsWith("להציג")), TIMEOUT)
            tap(By.textStartsWith("להציג"))
            // The app ignores a second tap within 400 ms (double-tap guard), so the taps are spaced.
            var taps = 0
            while (!device.hasObject(By.text("סיום")) && taps++ < 10) {
                Thread.sleep(700)
                tap(By.textStartsWith("נסרק"))
                device.waitForIdle()
            }
            device.wait(Until.hasObject(By.text("סיום")), TIMEOUT)
            tap(By.text("סיום"))
            device.wait(Until.hasObject(By.text("היסטוריה")), TIMEOUT)

            // The other tabs.
            tap(By.text("היסטוריה"))
            device.waitForIdle()
            tap(By.text("הגדרות"))
            device.waitForIdle()
            tap(By.text("שוברים"))
            device.waitForIdle()
        }

    /** Clicks [selector] once it is there; the screen may redraw under the finger, so it retries. */
    private fun androidx.benchmark.macro.MacrobenchmarkScope.tap(selector: BySelector) {
        repeat(3) {
            try {
                device.wait(Until.findObject(selector), TIMEOUT)?.click() ?: return
                return
            } catch (_: StaleObjectException) {
                device.waitForIdle()
            }
        }
    }

    private companion object {
        const val PACKAGE = "app.tenbiscoupons"
        const val TIMEOUT = 5_000L
    }
}
