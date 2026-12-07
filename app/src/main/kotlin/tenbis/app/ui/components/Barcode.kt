package tenbis.app.ui.components

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.oned.Code128Writer
import tenbis.app.R
import tenbis.app.ui.theme.AppColors

/**
 * Code 128 bars for a voucher number. Draw it on a white card ([AppColors.BarcodeCard]) only:
 * scanners need black on white. Bars are snapped to whole pixels so every module has the same
 * width, and a quiet zone is left on both sides.
 */
@Composable
fun Code128(barcode: String, modifier: Modifier = Modifier, height: Dp = 140.dp) {
    val modules: BooleanArray? = remember(barcode) { code128Modules(barcode) }
    val description = stringResource(R.string.barcode_to_scan)
    Ltr {
        Spacer(
            modifier.fillMaxWidth().height(height).semantics { contentDescription = description }.drawWithCache {
                // The bar positions are worked out once per size; each frame only draws them.
                val runs = modules?.let { barRuns(it, size.width) } ?: FloatArray(0)
                onDrawBehind {
                    for (i in runs.indices step 2) drawRect(AppColors.BarcodeInk, Offset(runs[i], 0f), Size(runs[i + 1], size.height))
                }
            },
        )
    }
}

/** One flag per module, true = black; null when [barcode] cannot be written as Code 128. */
private fun code128Modules(barcode: String): BooleanArray? =
    runCatching {
        val matrix = Code128Writer().encode(barcode, BarcodeFormat.CODE_128, 0, 1)
        BooleanArray(matrix.width) { matrix[it, 0] }
    }.getOrNull()

/** x and width of each black run, side by side, on whole pixels and with a quiet zone on both sides. */
private fun barRuns(bars: BooleanArray, width: Float): FloatArray {
    val unit = kotlin.math.floor(width / (bars.size + 2 * QUIET_MODULES)).coerceAtLeast(1f)
    val start = kotlin.math.floor((width - unit * bars.size) / 2f)
    val runs = ArrayList<Float>()
    var index = 0
    while (index < bars.size) {
        val run = blackRun(bars, index)
        if (run > 0) {
            runs += start + index * unit
            runs += run * unit
        }
        index += maxOf(run, 1)
    }
    return runs.toFloatArray()
}

/** How many black modules start at [from]. */
private fun blackRun(bars: BooleanArray, from: Int): Int {
    var run = 0
    while (from + run < bars.size && bars[from + run]) run++
    return run
}

private const val QUIET_MODULES = 10

/** While on screen: full brightness and no screen timeout, so the scanner reads the barcode. */
@Composable
fun KeepScreenBright() {
    val activity = LocalContext.current as? Activity ?: return
    DisposableEffect(activity) {
        val window = activity.window
        val previous = window.attributes.screenBrightness
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }
        onDispose {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.attributes = window.attributes.apply { screenBrightness = previous }
        }
    }
}
