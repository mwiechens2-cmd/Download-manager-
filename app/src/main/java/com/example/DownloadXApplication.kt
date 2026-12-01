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
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {
    private val sharedHttpDispatcher = Dispatcher().apply {
        maxRequests = 64
        maxRequestsPerHost = 16
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(sharedHttpDispatcher)
        .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val database: DownloadXDatabase = DownloadXDatabase.getInstance(application)
    val settingsDataStore = SettingsDataStore(application)
    val storageManager = MediaStorageManager(application)
    val rateLimiter = TokenBucketRateLimiter()
    val urlProber = UrlProber(okHttpClient)
    val downloadEngine = SegmentedDownloadEngine(
        downloadDao = database.downloadDao(),
        mediaDao = database.mediaDao(),
        storageManager = storageManager,
        rateLimiter = rateLimiter,
        settingsDataStore = settingsDataStore,
        urlProber = urlProber,
        okHttpClient = okHttpClient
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
