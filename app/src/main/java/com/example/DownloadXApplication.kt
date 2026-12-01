package com.example

import android.app.Application
import com.example.data.local.DownloadXDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.repository.DownloadXRepository
import com.example.engine.DownloadCoordinator
import com.example.engine.MediaStorageManager
import com.example.engine.SegmentedDownloadEngine
import com.example.engine.TokenBucketRateLimiter
import com.example.engine.UrlProber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val database: DownloadXDatabase = DownloadXDatabase.getInstance(application)
    val settingsDataStore = SettingsDataStore(application)
    val storageManager = MediaStorageManager(application)
    val rateLimiter = TokenBucketRateLimiter()
    val urlProber = UrlProber()
    val downloadEngine = SegmentedDownloadEngine(
        downloadDao = database.downloadDao(),
        mediaDao = database.mediaDao(),
        storageManager = storageManager,
        rateLimiter = rateLimiter,
        settingsDataStore = settingsDataStore,
        urlProber = urlProber
    )
    val downloadCoordinator = DownloadCoordinator(
        context = application,
        downloadDao = database.downloadDao(),
        settingsDataStore = settingsDataStore,
        engine = downloadEngine,
        storageManager = storageManager
    )
    val repository = DownloadXRepository(
        downloadDao = database.downloadDao(),
        bookmarkDao = database.bookmarkDao(),
        mediaDao = database.mediaDao(),
        settingsDataStore = settingsDataStore,
        urlProber = urlProber,
        coordinator = downloadCoordinator,
        storageManager = storageManager
    )
}

class DownloadXApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.downloadCoordinator.triggerQueue()
        }
    }
}
