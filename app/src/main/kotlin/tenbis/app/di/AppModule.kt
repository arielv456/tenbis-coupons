package tenbis.app.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import tenbis.app.data.AppStore
import tenbis.app.data.DeviceStateStore
import tenbis.app.data.LocalStore
import tenbis.app.data.SessionStore
import tenbis.app.ui.text.AndroidStrings
import tenbis.app.ui.text.Strings
import tenbis.client.TenbisApi
import tenbis.client.TenbisClient
import tenbis.client.TenbisEndpoints
import tenbis.client.TenbisPurchase
import tenbis.client.TenbisRemote
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    /** Outlives screens: saving a mark or the session must finish even if the UI is gone. */
    @Provides @Singleton
    fun dispatchers() = AppDispatchers()

    @Provides @Singleton
    fun appScope(dispatchers: AppDispatchers): CoroutineScope = CoroutineScope(SupervisorJob() + dispatchers.default)

    @Provides @Singleton
    fun deviceState(
        @ApplicationContext context: Context,
    ) = DeviceStateStore(context)

    @Provides @Singleton
    fun sessionStore(
        @ApplicationContext context: Context,
        scope: CoroutineScope,
    ) = SessionStore(context, scope)

    /** Everything is kept in one file on the phone. */
    @Provides @Singleton
    fun appStore(
        @ApplicationContext context: Context,
        dispatchers: AppDispatchers,
    ): AppStore = LocalStore(File(context.filesDir, "store.json"), dispatchers.io)

    @Provides @Singleton
    fun tenbisClient(session: SessionStore) = TenbisClient(endpoints = TenbisEndpoints(), cookieJar = session)

    @Provides @Singleton
    fun tenbisRemote(client: TenbisClient): TenbisRemote = TenbisApi(client)

    @Provides @Singleton
    fun tenbisPurchase(client: TenbisClient) = TenbisPurchase(client)

    /** The app is Hebrew only, so the words do not follow a configuration change. */
    @Provides @Singleton
    fun strings(
        @ApplicationContext context: Context,
    ): Strings = AndroidStrings(context.resources)
}
