package pushkar.chorus.music.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import pushkar.chorus.music.constants.MaxSongCacheSizeKey
import pushkar.chorus.music.playback.CacheChangeBus
import pushkar.chorus.music.playback.CacheQualityStore
import pushkar.chorus.music.playback.SmartCacheEvictor
import pushkar.chorus.music.db.CommonDao
import pushkar.chorus.music.db.DatabaseDao
import pushkar.chorus.music.db.InternalDatabase
import pushkar.chorus.music.db.LibraryDatabase
import pushkar.chorus.music.db.MusicLibraryDatabase
import pushkar.chorus.music.utils.AndroidAppDirectories
import pushkar.chorus.music.utils.AndroidConnectivityCheck
import pushkar.chorus.music.utils.AppDirectories
import pushkar.chorus.music.utils.ArtistVideoCanvasLookup
import pushkar.chorus.music.utils.ConnectivityCheck
import pushkar.chorus.music.utils.ArtistVideoLookup
import pushkar.chorus.music.utils.LibrarySync
import pushkar.chorus.music.utils.SyncUtils
import pushkar.chorus.music.utils.SyncUtilsLibrarySync
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.utils.dataStore
import pushkar.chorus.music.utils.get
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope {
        return CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @Singleton
    @Provides
    fun provideSettingsDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = context.dataStore

    @Singleton
    @Provides
    fun provideDao(
        database: InternalDatabase,
    ) = database.dao

    @Singleton
    @Provides
    fun provideCommonDao(
        dao: DatabaseDao,
    ): CommonDao = dao

    @Singleton
    @Provides
    fun provideDatabase(
        internalDatabase: InternalDatabase,
    ): MusicDatabase = MusicDatabase(internalDatabase)

    @Singleton
    @Provides
    fun provideLibraryDatabase(
        database: MusicDatabase,
    ): LibraryDatabase = MusicLibraryDatabase(database)

    @Singleton
    @Provides
    fun provideArtistVideoLookup(): ArtistVideoLookup = ArtistVideoCanvasLookup()

    @Singleton
    @Provides
    fun provideConnectivityCheck(
        @ApplicationContext context: Context,
    ): ConnectivityCheck = AndroidConnectivityCheck(context)

    @Singleton
    @Provides
    fun provideAppDirectories(
        @ApplicationContext context: Context,
    ): AppDirectories = AndroidAppDirectories(context)

    @Singleton
    @Provides
    fun provideLibrarySync(
        syncUtils: SyncUtils,
    ): LibrarySync = SyncUtilsLibrarySync(syncUtils)

    @Singleton
    @Provides
    fun provideInternalDatabase(
        @ApplicationContext context: Context,
    ): InternalDatabase = InternalDatabase.buildInternalDatabase(context)

    @Singleton
    @Provides
    fun provideDatabaseProvider(
        @ApplicationContext context: Context,
    ): DatabaseProvider = StandaloneDatabaseProvider(context)

    @Singleton
    @Provides
    fun provideSmartCacheEvictor(
        @ApplicationContext context: Context,
        cacheChangeBus: CacheChangeBus,
        cacheQualityStore: CacheQualityStore,
    ): SmartCacheEvictor {
        val cacheSizeMb = context.dataStore[MaxSongCacheSizeKey] ?: 512
        val initialBytes = if (cacheSizeMb < 0) Long.MAX_VALUE else cacheSizeMb * 1024L * 1024L
        return SmartCacheEvictor(
            initialMaxBytes = initialBytes,
            cacheDir = context.filesDir.resolve("exoplayer"),
            cacheChangeBus = cacheChangeBus,
            cacheQualityStore = cacheQualityStore,
        )
    }

    @Singleton
    @Provides
    @PlayerCache
    fun providePlayerCache(
        @ApplicationContext context: Context,
        databaseProvider: DatabaseProvider,
        smartCacheEvictor: SmartCacheEvictor,
    ): SimpleCache {
        return SimpleCache(
            context.filesDir.resolve("exoplayer"),
            smartCacheEvictor,
            databaseProvider,
        )
    }

    @Singleton
    @Provides
    @DownloadCache
    fun provideDownloadCache(
        @ApplicationContext context: Context,
        databaseProvider: DatabaseProvider,
    ): SimpleCache {
        return SimpleCache(
            context.filesDir.resolve("download"),
            NoOpCacheEvictor(),
            databaseProvider
        )
    }

}
