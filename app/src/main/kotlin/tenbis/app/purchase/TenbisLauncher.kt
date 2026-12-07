package tenbis.app.purchase

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import tenbis.app.R
import tenbis.app.data.DeviceStateStore
import tenbis.app.notify.Notifications
import tenbis.app.runSuspendCatching
import tenbis.client.TenbisEndpoints
import tenbis.core.IsraelZone
import java.time.LocalDate
import javax.inject.Inject

/** Opens 10bis to buy a voucher by hand: the 10bis app when it is installed, else the site in a browser. */
object TenbisLauncher {
    /** The official 10bis app. Listed under <queries> in the manifest so it can be seen on Android 11+. */
    const val TENBIS_APP_PACKAGE = "com.tenbis.tbapp"

    /**
     * First choice: the voucher restaurant's web link, handed to the 10bis app itself. 10bis declares
     * /next/restaurants/... as an app link on iOS; on Android it is not verified (no assetlinks.json),
     * so the link is aimed at the app's package directly. If the app does not take it: open the app's
     * home screen; without the app: the site.
     */
    fun open(context: Context) {
        val pm = context.packageManager
        val site = Uri.parse(TenbisEndpoints().voucherShopUrl)
        val inApp =
            Intent(Intent.ACTION_VIEW, site)
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .setPackage(TENBIS_APP_PACKAGE)
                .takeIf { it.resolveActivity(pm) != null }
        val intent =
            (inApp ?: pm.getLaunchIntentForPackage(TENBIS_APP_PACKAGE) ?: Intent(Intent.ACTION_VIEW, site))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { Toast.makeText(context, context.getString(R.string.tenbis_cannot_open), Toast.LENGTH_LONG).show() }
    }
}

/**
 * Invisible step behind the reminder's "לקנייה" while in-app buying is off: counts as touching
 * today's reminder (no last call later), clears the notification, opens 10bis and closes.
 * An activity, not a receiver, because Android 12+ blocks starting activities from receivers.
 */
@AndroidEntryPoint
class OpenTenbisActivity : ComponentActivity() {
    @Inject lateinit var device: DeviceStateStore

    @Inject lateinit var appScope: CoroutineScope

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notifications.cancelBalance(this)
        appScope.launch {
            runSuspendCatching { device.update { it.copy(reminderTouchedDay = LocalDate.now(IsraelZone).toString()) } }
        }
        TenbisLauncher.open(this)
        finish()
    }
}
