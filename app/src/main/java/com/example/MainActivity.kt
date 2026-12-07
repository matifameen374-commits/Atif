package com.example

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.CallType
import com.example.data.local.RecordingEntity
import com.example.data.local.ThemeMode
import com.example.ui.LibraryFilter
import com.example.ui.MainViewModel
import com.example.ui.UiEvent
import com.example.ui.components.InformedConsentDialog
import com.example.ui.components.PrivacyPolicySheet
import com.example.ui.screens.CapabilityInspectorSheet
import com.example.ui.screens.CloudBackupScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.PakCallRecorderTheme
import kotlinx.serialization.Serializable

@Serializable data object DashboardRoute
@Serializable data object LibraryRoute
@Serializable data object CloudBackupRoute
@Serializable data object SettingsRoute

private data class NavTab(
    val label: String,
    val route: Any,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PakCallRecorderRoot(activity = this)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PakCallRecorderRoot(
    activity: ComponentActivity,
    viewModel: MainViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val stats by viewModel.dashboardStats.collectAsStateWithLifecycle()
    val allRecordings by viewModel.allRecordings.collectAsStateWithLifecycle()
    val filteredRecordings by viewModel.filteredRecordings.collectAsStateWithLifecycle()
    val backupHistory by viewModel.backupHistory.collectAsStateWithLifecycle()
    val capability by viewModel.capabilityReport.collectAsStateWithLifecycle()
    val activeRecording by viewModel.activeRecordingState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val sortNewestFirst by viewModel.sortNewestFirst.collectAsStateWithLifecycle()
    val selectedBackupIds by viewModel.selectedBackupIds.collectAsStateWithLifecycle()
    val isAuthBusy by viewModel.isAuthBusy.collectAsStateWithLifecycle()

    val useDarkTheme = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    PakCallRecorderTheme(darkTheme = useDarkTheme) {
        val context = LocalContext.current
        val navController = rememberNavController()
        val snackbarHostState = remember { SnackbarHostState() }

        var showConsentDialog by remember { mutableStateOf(false) }
        var showPrivacySheet by remember { mutableStateOf(false) }
        var showCapabilitySheet by remember { mutableStateOf(false) }
        var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
        var pendingExportRecording by remember { mutableStateOf<RecordingEntity?>(null) }

        val permissionsLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions()
        ) {
            viewModel.refreshCapabilities()
        }

        val driveAuthLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            viewModel.handleDriveResolutionResult(result.data)
        }

        val importAudioLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                pendingImportUri = uri
            }
        }

        val exportAudioLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("audio/mp4")
        ) { destUri ->
            val rec = pendingExportRecording
            pendingExportRecording = null
            if (destUri != null && rec != null) {
                viewModel.exportRecordingToUri(rec, destUri)
            }
        }

        fun requestAppPermissions() {
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                add(Manifest.permission.READ_PHONE_STATE)
                add(Manifest.permission.READ_CALL_LOG)
                add(Manifest.permission.READ_CONTACTS)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            permissionsLauncher.launch(perms)
        }

        LaunchedEffect(Unit) {
            viewModel.events.collect { event ->
                when (event) {
                    is UiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                    is UiEvent.LaunchIntent -> {
                        runCatching { context.startActivity(event.intent) }
                            .onFailure { snackbarHostState.showSnackbar("No app available to handle action") }
                    }
                    is UiEvent.LaunchDriveResolution -> {
                        driveAuthLauncher.launch(
                            IntentSenderRequest.Builder(event.intentSender).build()
                        )
                    }
                }
            }
        }

        val tabs = remember {
            listOf(
                NavTab("Dashboard", DashboardRoute, Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
                NavTab("Library", LibraryRoute, Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_library"),
                NavTab("Cloud", CloudBackupRoute, Icons.Filled.CloudUpload, Icons.Outlined.CloudUpload, "nav_cloud"),
                NavTab("Settings", SettingsRoute, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
            )
        }

        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = backStackEntry?.destination

        fun navigateToTab(route: Any) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        val screenTitle = when {
            currentDestination?.hasRoute<LibraryRoute>() == true -> "Recording Library"
            currentDestination?.hasRoute<CloudBackupRoute>() == true -> "Cloud Backup"
            currentDestination?.hasRoute<SettingsRoute>() == true -> "Settings"
            else -> "Pak Call Recorder"
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    if (currentDestination?.hasRoute<DashboardRoute>() != true) {
                        TopAppBar(title = { Text(screenTitle) })
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(windowInsets = WindowInsets.navigationBars) {
                            tabs.forEach { tab ->
                                val selected = currentDestination?.hasRoute(tab.route::class) == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail {
                            tabs.forEach { tab ->
                                val selected = currentDestination?.hasRoute(tab.route::class) == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = DashboardRoute,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable<DashboardRoute> {
                            DashboardScreen(
                                stats = stats,
                                settings = settings,
                                capability = capability,
                                activeRecording = activeRecording,
                                onOpenLibrary = { filter ->
                                    viewModel.setLibraryFilter(filter)
                                    navigateToTab(LibraryRoute)
                                },
                                onOpenCloudBackup = { navigateToTab(CloudBackupRoute) },
                                onOpenSettings = { navigateToTab(SettingsRoute) },
                                onOpenCapabilities = { showCapabilitySheet = true },
                                onStartManualTest = {
                                    if (!capability.permissions.recordAudio) {
                                        requestAppPermissions()
                                    } else {
                                        viewModel.startManualCaptureTest()
                                    }
                                },
                                onStopRecording = { viewModel.stopActiveRecording() },
                                onImportAudio = { importAudioLauncher.launch(arrayOf("audio/*")) },
                                onRequestConsent = { showConsentDialog = true }
                            )
                        }

                        composable<LibraryRoute> {
                            LibraryScreen(
                                recordings = filteredRecordings,
                                searchQuery = searchQuery,
                                selectedFilter = selectedFilter,
                                sortNewestFirst = sortNewestFirst,
                                playbackState = playbackState,
                                capability = capability,
                                onSearchChange = viewModel::updateSearchQuery,
                                onSelectFilter = viewModel::setLibraryFilter,
                                onToggleSort = viewModel::toggleSortOrder,
                                onPlayOrToggle = viewModel::playOrToggle,
                                onSeek = viewModel::seekTo,
                                onStopPlayback = viewModel::stopPlayback,
                                onRename = viewModel::renameRecording,
                                onShare = viewModel::shareRecording,
                                onExport = { rec ->
                                    pendingExportRecording = rec
                                    val cleanName = rec.title.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                                    exportAudioLauncher.launch("${cleanName}.m4a")
                                },
                                onBackUpNow = viewModel::backUpSingleRecording,
                                onDownloadFromCloud = viewModel::downloadFromCloud,
                                onEmailDriveLink = viewModel::sendEmailNotificationWithDriveLink,
                                onDeleteLocalOnly = viewModel::deleteLocalOnly,
                                onDeleteCloudCopy = viewModel::deleteCloudCopyConfirmed,
                                onDeletePermanent = viewModel::deletePermanently,
                                onImportWhatsAppAudio = { importAudioLauncher.launch(arrayOf("audio/*")) },
                                onOpenCapabilities = { showCapabilitySheet = true }
                            )
                        }

                        composable<CloudBackupRoute> {
                            CloudBackupScreen(
                                settings = settings,
                                recordings = allRecordings,
                                backupHistory = backupHistory,
                                selectedIds = selectedBackupIds,
                                isAuthBusy = isAuthBusy,
                                oauthConfigured = viewModel.isOAuthConfigured(),
                                onSignInWithGoogle = { switch -> viewModel.signInWithGoogle(activity, switch) },
                                onConnectDrive = { viewModel.requestDriveAuthorization() },
                                onDisconnectAccount = { viewModel.disconnectGoogleAccount() },
                                onToggleWifiOnly = viewModel::setWifiOnlyBackup,
                                onToggleSelection = viewModel::toggleBackupSelection,
                                onBackUpSelected = viewModel::backUpSelectedRecordings,
                                onBackUpAll = viewModel::backUpAllPending,
                                onPauseUploads = viewModel::pauseBackups,
                                onResumeRetryUploads = viewModel::resumeOrRetryBackups,
                                onEmailDriveLink = viewModel::sendEmailNotificationWithDriveLink
                            )
                        }

                        composable<SettingsRoute> {
                            SettingsScreen(
                                settings = settings,
                                stats = stats,
                                capability = capability,
                                onToggleAutoRecord = { want ->
                                    if (want && !capability.permissions.coreSimRecordingReady) {
                                        requestAppPermissions()
                                    }
                                    viewModel.setAutoRecordEnabled(want)
                                },
                                onToggleSimRecording = viewModel::setSimRecordingEnabled,
                                onSelectQuality = viewModel::setAudioQuality,
                                onToggleAutoBackup = viewModel::setAutoBackupEnabled,
                                onToggleWifiOnly = viewModel::setWifiOnlyBackup,
                                onSelectBackupFrequency = viewModel::setBackupFrequency,
                                onToggleEmailNotification = viewModel::setEmailLinkNotificationEnabled,
                                onSelectRetention = viewModel::setRetentionPolicy,
                                onApplyRetentionNow = viewModel::applyRetentionNow,
                                onClearCache = viewModel::clearTempExportCache,
                                onSelectTheme = viewModel::setThemeMode,
                                onOpenCapabilities = { showCapabilitySheet = true },
                                onOpenGoogleAccount = { navigateToTab(CloudBackupRoute) },
                                onOpenPrivacyPolicy = { showPrivacySheet = true },
                                onRequestConsent = { showConsentDialog = true },
                                onRevokeConsent = viewModel::revokeConsent
                            )
                        }
                    }
                }
            }
        }

        // Informed Consent Dialog
        if (showConsentDialog) {
            InformedConsentDialog(
                onAccept = {
                    viewModel.acceptConsent()
                    showConsentDialog = false
                    requestAppPermissions()
                },
                onDismiss = { showConsentDialog = false }
            )
        }

        // Privacy Policy Sheet
        if (showPrivacySheet) {
            PrivacyPolicySheet(onDismiss = { showPrivacySheet = false })
        }

        // Capability Inspector Sheet
        if (showCapabilitySheet) {
            CapabilityInspectorSheet(
                report = capability,
                onRequestPermissions = { requestAppPermissions() },
                onRefresh = { viewModel.refreshCapabilities() },
                onDismiss = { showCapabilitySheet = false }
            )
        }

        // Categorize Imported Audio Dialog
        pendingImportUri?.let { uri ->
            AlertDialog(
                onDismissRequest = { pendingImportUri = null },
                title = { Text("Categorize Imported Audio") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Select the recording source so it is organized in your encrypted library:")
                        Button(
                            onClick = {
                                viewModel.importAudioFile(uri, CallType.WHATSAPP_VOICE)
                                pendingImportUri = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("WhatsApp Voice Call") }
                        Button(
                            onClick = {
                                viewModel.importAudioFile(uri, CallType.WHATSAPP_VIDEO)
                                pendingImportUri = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("WhatsApp Video Call") }
                        OutlinedButton(
                            onClick = {
                                viewModel.importAudioFile(uri, CallType.IMPORTED_AUDIO)
                                pendingImportUri = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("General Imported Audio") }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { pendingImportUri = null }) { Text("Cancel") }
                }
            )
        }
    }
}
