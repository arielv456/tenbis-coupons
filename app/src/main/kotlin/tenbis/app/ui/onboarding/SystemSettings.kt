package tenbis.app.ui.onboarding

import android.annotation.SuppressLint
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import tenbis.app.widget.CheckoutWidgetReceiver

/** The few places where the app sends me to Android's own settings, or asks the launcher for a widget. */
internal object SystemSettings {
    fun isBatteryExempt(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

    /** Android's own "let this app run in the background?" dialog; falls back to the list of apps. */
    @SuppressLint("BatteryLife")
    fun requestBatteryExemption(context: Context) {
        val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
        if (!start(context, request)) openBatterySettings(context)
    }

    fun openBatterySettings(context: Context) {
        if (!start(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) openAppDetails(context)
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        if (!start(context, intent)) openAppDetails(context)
    }

    private fun openAppDetails(context: Context) {
        start(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
    }

    fun canPinWidget(context: Context): Boolean =
        runCatching { AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported }.getOrDefault(false)

    /** Asks the launcher to place the "לקופה" widget. True when the launcher took the request. */
    fun requestPinWidget(context: Context): Boolean = runCatching {
        AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, CheckoutWidgetReceiver::class.java), null, null)
    }.getOrDefault(false)

    private fun start(context: Context, intent: Intent): Boolean = runCatching {
        if (context.findActivity() == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.isSuccess
}

internal fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
