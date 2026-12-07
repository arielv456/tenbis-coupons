package tenbis.app

import android.content.Intent
import tenbis.app.data.AppStore
import tenbis.app.data.DeviceStateStore

/** Release builds have no demo data. */
object DebugHooks {
    @Suppress("UNUSED_PARAMETER", "RedundantSuspendModifier")
    suspend fun onLaunch(intent: Intent?, store: AppStore, device: DeviceStateStore) = Unit
}
