package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.model.DownloadStatus
import com.example.service.ScreenRecordService
import com.example.ui.components.AddDownloadBottomSheet
import com.example.ui.components.DownloadXBackground
import com.example.ui.components.FloatingBottomNavBar
import com.example.ui.components.PrimaryNavDestination
import com.example.ui.screens.browser.BrowserScreen
import com.example.ui.screens.browser.BrowserViewModel
import com.example.ui.screens.downloads.DownloadsScreen
import com.example.ui.screens.downloads.DownloadsViewModel
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.library.LibraryScreen
import com.example.ui.screens.library.LibraryViewModel
import com.example.ui.screens.recorder.RecorderScreen
import com.example.ui.screens.recorder.RecorderViewModel
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.theme.DownloadXTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data class DownloadsRoute(val focusTaskId: Long = -1L)
@Serializable data object BrowserRoute
@Serializable data object RecorderRoute
@Serializable data object LibraryRoute
@Serializable data object SettingsRoute

class MainActivity : ComponentActivity() {

    private var sharedIncomingUrl by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        extractSharedUrl(intent)

        val container = (application as DownloadXApplication).container
        setContent {
            val settings by container.settingsDataStore.settingsFlow.collectAsStateWithLifecycle(
                initialValue = com.example.data.model.AppSettings()
            )
            DownloadXTheme(oledBlackMode = settings.oledBlackTheme) {
                DownloadXRootShell(
                    container = container,
                    incomingUrl = sharedIncomingUrl,
                    onConsumeIncomingUrl = { sharedIncomingUrl = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractSharedUrl(intent)
    }

    private fun extractSharedUrl(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            val match = Regex("https?://\\S+").find(text)?.value
            if (!match.isNullOrBlank()) {
                sharedIncomingUrl = match
            }
        }
    }
}

@Composable
private fun DownloadXRootShell(
    container: AppContainer,
    incomingUrl: String?,
    onConsumeIncomingUrl: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settings by container.settingsDataStore.settingsFlow.collectAsStateWithLifecycle(
        initialValue = com.example.data.model.AppSettings()
    )
    val allDownloads by container.repository.allDownloads.collectAsStateWithLifecycle(
        initialValue = emptyList()
    )
    val recorderLive by ScreenRecordService.liveState.collectAsStateWithLifecycle()

    val activeDownloadCount = remember(allDownloads) {
        allDownloads.count {
            it.task.status == DownloadStatus.DOWNLOADING ||
                it.task.status == DownloadStatus.PROBING ||
                it.task.status == DownloadStatus.QUEUED
        }
    }

    var addSheetUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(incomingUrl) {
        if (!incomingUrl.isNullOrBlank()) {
            addSheetUrl = incomingUrl
            onConsumeIncomingUrl()
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val homeVm: HomeViewModel = viewModel(factory = HomeViewModel.Factory(container.repository))
    val downloadsVm: DownloadsViewModel = viewModel(factory = DownloadsViewModel.Factory(container.repository))
    val browserVm: BrowserViewModel = viewModel(factory = BrowserViewModel.Factory(container.repository))
    val recorderVm: RecorderViewModel = viewModel(factory = RecorderViewModel.Factory(container.repository))
    val libraryVm: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory(container.repository))
    val settingsVm: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory(container.repository))

    val currentDestination = backStackEntry?.destination
    val isSettingsRoute = currentDestination?.hasRoute<SettingsRoute>() == true
    val selectedTab = when {
        currentDestination?.hasRoute<DownloadsRoute>() == true -> PrimaryNavDestination.DOWNLOADS
        currentDestination?.hasRoute<BrowserRoute>() == true -> PrimaryNavDestination.BROWSER
        currentDestination?.hasRoute<RecorderRoute>() == true -> PrimaryNavDestination.RECORDER
        currentDestination?.hasRoute<LibraryRoute>() == true -> PrimaryNavDestination.LIBRARY
        else -> PrimaryNavDestination.HOME
    }

    fun navigateToTab(dest: PrimaryNavDestination, focusTaskId: Long = -1L) {
        val targetRoute: Any = when (dest) {
            PrimaryNavDestination.HOME -> HomeRoute
            PrimaryNavDestination.DOWNLOADS -> DownloadsRoute(focusTaskId)
            PrimaryNavDestination.BROWSER -> BrowserRoute
            PrimaryNavDestination.RECORDER -> RecorderRoute
            PrimaryNavDestination.LIBRARY -> LibraryRoute
        }
        navController.navigate(targetRoute) {
            popUpTo(HomeRoute) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    DownloadXBackground {
        Scaffold(
            containerColor = Color.Transparent
        ) { _ ->
            val floatingNavReservedPadding = PaddingValues(bottom = 92.dp)

            Box(modifier = Modifier.fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    enterTransition = { fadeIn(tween(180)) + scaleIn(initialScale = 0.985f, animationSpec = tween(180)) },
                    exitTransition = { fadeOut(tween(150)) },
                    popEnterTransition = { fadeIn(tween(180)) },
                    popExitTransition = { fadeOut(tween(150)) },
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable<HomeRoute> {
                        HomeScreen(
                            viewModel = homeVm,
                            onOpenAddSheet = { url -> addSheetUrl = url },
                            onOpenDownloadsTab = { taskId ->
                                navigateToTab(PrimaryNavDestination.DOWNLOADS, taskId ?: -1L)
                            },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            bottomContentPadding = floatingNavReservedPadding
                        )
                    }
                    composable<DownloadsRoute> { entry ->
                        val focusId = entry.toRoute<DownloadsRoute>().focusTaskId
                        DownloadsScreen(
                            viewModel = downloadsVm,
                            initialFocusTaskId = if (focusId > 0L) focusId else null,
                            onOpenAddSheet = { addSheetUrl = "" },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            bottomContentPadding = floatingNavReservedPadding
                        )
                    }
                    composable<BrowserRoute> {
                        BrowserScreen(
                            viewModel = browserVm,
                            onRequestDownloadUrl = { url, _ -> addSheetUrl = url },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            bottomContentPadding = floatingNavReservedPadding
                        )
                    }
                    composable<RecorderRoute> {
                        RecorderScreen(
                            viewModel = recorderVm,
                            onOpenLibraryTab = { navigateToTab(PrimaryNavDestination.LIBRARY) },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            bottomContentPadding = floatingNavReservedPadding
                        )
                    }
                    composable<LibraryRoute> {
                        LibraryScreen(
                            viewModel = libraryVm,
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            bottomContentPadding = floatingNavReservedPadding
                        )
                    }
                    composable<SettingsRoute> {
                        SettingsScreen(
                            viewModel = settingsVm,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                if (!isSettingsRoute) {
                    FloatingBottomNavBar(
                        selected = selectedTab,
                        activeDownloadCount = activeDownloadCount,
                        isRecording = recorderLive.isRecording,
                        onSelect = { navigateToTab(it) },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }

    addSheetUrl?.let { initial ->
        AddDownloadBottomSheet(
            initialUrl = initial,
            defaultConnections = settings.maxConnectionsPerDownload,
            onProbeUrl = { raw -> container.repository.probeUrl(raw) },
            onConfirmDownload = { probe, fileName, connections, delayMins ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                addSheetUrl = null
                scope.launch {
                    val newId = container.repository.startDownload(
                        probe = probe,
                        customFileName = fileName,
                        connectionCount = connections,
                        scheduleDelayMinutes = delayMins
                    )
                    navigateToTab(PrimaryNavDestination.DOWNLOADS, newId)
                }
            },
            onDismiss = { addSheetUrl = null }
        )
    }
}
