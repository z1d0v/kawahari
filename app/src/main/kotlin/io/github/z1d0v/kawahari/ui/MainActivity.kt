package io.github.z1d0v.kawahari.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.AppThemeMode
import io.github.z1d0v.kawahari.IncomingSharePayload
import io.github.z1d0v.kawahari.KawahariApplication
import io.github.z1d0v.kawahari.R
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.dash.link.BikePreflightInspector
import io.github.z1d0v.kawahari.nav.data.GpxCodec
import io.github.z1d0v.kawahari.nav.data.SharedDestinationParser
import io.github.z1d0v.kawahari.service.BikeCompanionHelper
import io.github.z1d0v.kawahari.service.LocaleHelper
import io.github.z1d0v.kawahari.service.RideForegroundService
import io.github.z1d0v.kawahari.ui.cockpit.CockpitTab
import io.github.z1d0v.kawahari.ui.navigation.LiveRideScreen
import io.github.z1d0v.kawahari.ui.plan.PlanTab
import io.github.z1d0v.kawahari.ui.settings.SettingsAndMapsScreen
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.KawahariTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private var pendingAutoConnectBike = false
    private val autoWakeRefreshNonce = mutableIntStateOf(0)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    private val companionAssociationLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val container = (application as KawahariApplication).container
        if (result.resultCode == RESULT_OK) {
            val active = BikeCompanionHelper.ensureObservingPresence(this)
            container.dashLink.logDiagnostic(
                if (active) "Auto-wake ON: Android will wake Kawahari on ignition even when locked/closed"
                else "Bike associated with CompanionDeviceManager",
            )
        } else {
            container.dashLink.logDiagnostic("Auto-wake association cancelled")
        }
        autoWakeRefreshNonce.intValue++
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        val container = (application as KawahariApplication).container
        if (container.rideController.prefs.value.useLiveGnss && container.gnssLocation.hasLocationPermission()) {
            container.gnssLocation.start()
        }
        val forceFgs = pendingAutoConnectBike
        pendingAutoConnectBike = false
        tryAutoConnectBike(container, startForegroundServiceNow = forceFgs)
        autoWakeRefreshNonce.intValue++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val container = (application as KawahariApplication).container
        val onboardingPrefs = getSharedPreferences("kawahari_onboarding", MODE_PRIVATE)
        if (!onboardingPrefs.getBoolean("prompted_initial_permissions", false)) {
            onboardingPrefs.edit().putBoolean("prompted_initial_permissions", true).apply()
            requestAllStartupPermissions()
        } else {
            if (container.gnssLocation.hasLocationPermission() && container.rideController.prefs.value.useLiveGnss) {
                container.gnssLocation.start()
            }
            tryAutoConnectBike(container, startForegroundServiceNow = false)
        }

        handleIncomingIntent(intent, container)
        setContent {
            val prefs by container.rideController.prefs.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (prefs.appThemeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
            }
            DisposableEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                onDispose {}
            }
            KawahariTheme(appThemeMode = prefs.appThemeMode) {
                KawahariRoot(
                    container = container,
                    autoWakeNonce = autoWakeRefreshNonce.intValue,
                    onRequestPermissions = { requestNavigationPermissions() },
                    onRequestBikePermissions = { autoConnect -> requestBikeLinkPermissions(autoConnect) },
                    onEnableAutoWake = { startCompanionAssociation() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val container = (application as KawahariApplication).container
        tryAutoConnectBike(container, startForegroundServiceNow = false)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val container = (application as KawahariApplication).container
        handleIncomingIntent(intent, container)
    }

    /**
     * Automatically arms the zero-CPU Bluetooth RFCOMM + Wi-Fi Direct listener whenever
     * Kawahari opens and permissions are granted, unless the rider explicitly disconnected.
     */
    private fun tryAutoConnectBike(container: AppContainer, startForegroundServiceNow: Boolean) {
        val hasBt = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        val hasNearby = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
        if (!hasBt || !hasNearby) return

        runCatching { BikeCompanionHelper.ensureObservingPresence(this) }

        if (startForegroundServiceNow) {
            runCatching { RideForegroundService.start(this, autoConnectBike = true) }
            return
        }
        if (!container.dashLink.userDisconnectedManually.value &&
            container.dashLink.linkStatus.value == LinkStatus.DISCONNECTED
        ) {
            container.dashLink.startDirectBikeListener(forceRestart = false)
        }
    }

    private fun handleIncomingIntent(intent: Intent?, container: AppContainer) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (streamUri != null) {
                    parseGpxUri(streamUri, container)
                    return
                }
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                SharedDestinationParser.parse(sharedText)?.let { dest ->
                    container.pendingShare.value = IncomingSharePayload.Destination(dest)
                }
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return
                if (uri.scheme.equals("geo", ignoreCase = true)) {
                    SharedDestinationParser.parse(uri.toString())?.let { dest ->
                        container.pendingShare.value = IncomingSharePayload.Destination(dest)
                    }
                } else {
                    parseGpxUri(uri, container)
                }
            }
        }
    }

    private fun parseGpxUri(uri: Uri, container: AppContainer) {
        runCatching {
            contentResolver.openInputStream(uri)?.use { stream ->
                val parsed = GpxCodec.parse(stream, fallbackName = uri.lastPathSegment?.substringBeforeLast('.') ?: "Imported GPX")
                if (parsed.points.size >= 2) {
                    container.pendingShare.value = IncomingSharePayload.Gpx(parsed)
                }
            }
        }
    }

    private fun requestAllStartupPermissions() {
        val perms = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_SCAN)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun requestNavigationPermissions() {
        val perms = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun requestBikeLinkPermissions(autoConnectAfter: Boolean = false) {
        pendingAutoConnectBike = autoConnectAfter
        val perms = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_SCAN)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun startCompanionAssociation() {
        val container = (application as KawahariApplication).container
        BikeCompanionHelper.requestAssociation(
            context = this,
            onIntentSender = { sender ->
                runCatching {
                    companionAssociationLauncher.launch(IntentSenderRequest.Builder(sender).build())
                }.onFailure { err ->
                    container.dashLink.logDiagnostic("Auto-wake dialog error: ${err.message}")
                }
            },
            onAlreadyAssociated = {
                container.dashLink.logDiagnostic("Auto-wake ON: Android observes H2 SX ignition even when locked/closed")
                autoWakeRefreshNonce.intValue++
            },
            onFailure = { reason ->
                container.dashLink.logDiagnostic("Auto-wake unavailable: $reason")
            },
        )
    }
}

private data class NavTabItem(val label: String, val icon: ImageVector)

@Composable
private fun KawahariRoot(
    container: AppContainer,
    autoWakeNonce: Int,
    onRequestPermissions: () -> Unit,
    onRequestBikePermissions: (autoConnectAfter: Boolean) -> Unit,
    onEnableAutoWake: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var showPhoneLiveRide by remember { mutableStateOf(false) }
    var focusedMapRegionId by remember { mutableStateOf<String?>(null) }

    val pendingShare by container.pendingShare.collectAsState()
    val linkStatus by container.dashLink.linkStatus.collectAsState()
    val serviceRunning by container.rideController.serviceRunning.collectAsState()
    val prefs by container.rideController.prefs.collectAsState()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    if (!prefs.safetyNoticeAccepted) {
        AlertDialog(
            onDismissRequest = {
                container.rideController.updatePreferences { it.copy(safetyNoticeAccepted = true) }
            },
            containerColor = KawahariPalette.CarbonSurface,
            titleContentColor = KawahariPalette.TextPrimary,
            textContentColor = KawahariPalette.TextSecondary,
            title = {
                Text(
                    text = stringResource(R.string.safety_dialog_title),
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.safety_dialog_body),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        container.rideController.updatePreferences { it.copy(safetyNoticeAccepted = true) }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KawahariPalette.KawasakiBright,
                        contentColor = Color.Black,
                    ),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_understand),
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        )
    }

    // Live Wi-Fi AP check for non-blocking connection step banner
    var wifiRefreshTick by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val mainHandler = Handler(Looper.getMainLooper())
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { mainHandler.post { wifiRefreshTick++ } }
            override fun onLost(network: Network) { mainHandler.post { wifiRefreshTick++ } }
        }
        val req = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        val ok = runCatching { cm?.registerNetworkCallback(req, cb); cm != null }.getOrDefault(false)
        onDispose { if (ok) runCatching { cm?.unregisterNetworkCallback(cb) } }
    }
    val preflight = remember(linkStatus, wifiRefreshTick, autoWakeNonce) {
        BikePreflightInspector.inspect(context, hotspotOn = container.dashLink.isHotspotWarningActive())
    }

    var bannerDismissedForIdleListen by remember { mutableStateOf(false) }
    var showConnectedConfirmation by remember { mutableStateOf(false) }
    var showStartupListenWindow by remember { mutableStateOf(true) }

    // Auto-tuck idle "Waiting for ignition" banner after 9 s so couch trip-planning stays 100% clean,
    // while immediately popping back up whenever the H2 SX Bluetooth actually starts handshaking!
    LaunchedEffect(linkStatus) {
        when (linkStatus) {
            LinkStatus.LISTENING_BT -> {
                showConnectedConfirmation = false
                if (showStartupListenWindow && !bannerDismissedForIdleListen) {
                    delay(9_000L)
                    showStartupListenWindow = false
                }
            }
            LinkStatus.NEGOTIATING_BT,
            LinkStatus.JOINING_WIFI_DIRECT,
            LinkStatus.CONNECTING_TCP,
            -> {
                bannerDismissedForIdleListen = false
                showConnectedConfirmation = false
                if (!serviceRunning) {
                    runCatching { RideForegroundService.start(context, autoConnectBike = false) }
                }
            }
            LinkStatus.CONNECTED -> {
                if (!serviceRunning) {
                    runCatching { RideForegroundService.start(context, autoConnectBike = false) }
                }
                showConnectedConfirmation = true
                delay(4_000L)
                showConnectedConfirmation = false
            }
            LinkStatus.DISCONNECTED -> {
                showConnectedConfirmation = false
                bannerDismissedForIdleListen = false
            }
        }
    }

    val isHandshaking = linkStatus in setOf(
        LinkStatus.NEGOTIATING_BT,
        LinkStatus.JOINING_WIFI_DIRECT,
        LinkStatus.CONNECTING_TCP,
    )
    val showConnectionStepBanner = when {
        isHandshaking -> true
        linkStatus == LinkStatus.CONNECTED -> showConnectedConfirmation
        linkStatus == LinkStatus.LISTENING_BT ->
            !bannerDismissedForIdleListen && showStartupListenWindow && preflight.pairedBikeName != null
        else -> false
    }

    val tabPlanLabel = stringResource(R.string.tab_plan)
    val tabCockpitLabel = stringResource(R.string.tab_cockpit)
    val tabs = remember(tabPlanLabel, tabCockpitLabel) {
        listOf(
            NavTabItem(tabPlanLabel, Icons.Rounded.Route),
            NavTabItem(tabCockpitLabel, Icons.Rounded.Speed),
        )
    }

    LaunchedEffect(pendingShare) {
        if (pendingShare != null) {
            showSettings = false
            showPhoneLiveRide = false
            selectedTab = 0
        }
    }

    if (showSettings) {
        BackHandler { showSettings = false }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(KawahariPalette.VoidBlack)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            SettingsAndMapsScreen(
                container = container,
                initialSelectedRegionId = focusedMapRegionId,
                onClose = { showSettings = false },
                onRequestPermissions = onRequestPermissions,
                onRequestBikePermissions = { onRequestBikePermissions(false) },
            )
        }
        return
    }

    if (showPhoneLiveRide) {
        BackHandler { showPhoneLiveRide = false }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(KawahariPalette.VoidBlack)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            LiveRideScreen(
                container = container,
                onBrowseMap = {
                    showPhoneLiveRide = false
                    selectedTab = 0
                },
                onOpenCockpit = {
                    showPhoneLiveRide = false
                    selectedTab = 1
                },
                onOpenSettings = {
                    focusedMapRegionId = null
                    showSettings = true
                },
                onEndNavigation = {
                    container.rideController.clearActiveRoute()
                    if (linkStatus == LinkStatus.DISCONNECTED) {
                        runCatching { RideForegroundService.stop(context) }
                    }
                    showPhoneLiveRide = false
                    selectedTab = 0
                },
            )
        }
        return
    }

    Scaffold(
        containerColor = KawahariPalette.VoidBlack,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(KawahariPalette.CarbonSurface)
                    .navigationBarsPadding(),
            ) {
                AnimatedVisibility(
                    visible = showConnectionStepBanner,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    BikeConnectionStepOverlayBar(
                        linkStatus = linkStatus,
                        pairedBikeName = preflight.pairedBikeName,
                        wifiNetworkConnected = preflight.wifiNetworkConnected,
                        wifiNetworkName = preflight.wifiNetworkName,
                        showCockpitJump = selectedTab != 1,
                        onOpenWifiPanel = { openSystemWifiPanel(context) },
                        onOpenCockpit = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedTab = 1
                        },
                        onDismissIdle = if (linkStatus == LinkStatus.LISTENING_BT || linkStatus == LinkStatus.CONNECTED) {
                            {
                                bannerDismissedForIdleListen = true
                                showStartupListenWindow = false
                                showConnectedConfirmation = false
                            }
                        } else null,
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEachIndexed { idx, tab ->
                        if (idx > 0) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(20.dp)
                                    .background(KawahariPalette.HairlineBorder),
                            )
                        }
                        val active = selectedTab == idx
                        val showBikeDot = idx == 1 && linkStatus != LinkStatus.DISCONNECTED
                        val bikeDotColor = when (linkStatus) {
                            LinkStatus.CONNECTED -> KawahariPalette.KawasakiBright
                            LinkStatus.NEGOTIATING_BT,
                            LinkStatus.JOINING_WIFI_DIRECT,
                            LinkStatus.CONNECTING_TCP,
                            -> KawahariPalette.AmberAlert
                            else -> KawahariPalette.TextMuted
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedTab = idx
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 13.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label,
                                        tint = if (active) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    if (showBikeDot) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(bikeDotColor),
                                        )
                                    }
                                }
                                Text(
                                    text = "  ${tab.label.uppercase()}",
                                    fontFamily = KawahariFonts.Display,
                                    fontSize = 11.sp,
                                    letterSpacing = 1.2.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) KawahariPalette.TextPrimary else KawahariPalette.TextMuted,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(KawahariPalette.VoidBlack)
                .padding(padding),
        ) {
            when (selectedTab) {
                0 -> PlanTab(
                    container = container,
                    onRouteReady = { selectedTab = 1 },
                    onOpenPhoneRideView = { showPhoneLiveRide = true },
                    onOpenSettings = { regionId ->
                        focusedMapRegionId = regionId
                        showSettings = true
                    },
                    onRequestLocationPermission = onRequestPermissions,
                )
                else -> CockpitTab(
                    container = container,
                    autoWakeNonce = autoWakeNonce,
                    onOpenSettings = {
                        focusedMapRegionId = null
                        showSettings = true
                    },
                    onRequestBikePermissions = { onRequestBikePermissions(true) },
                    onEnableAutoWake = onEnableAutoWake,
                    onManualConnectStarted = {
                        bannerDismissedForIdleListen = false
                        showStartupListenWindow = true
                    },
                )
            }
        }
    }
}

private fun openSystemWifiPanel(context: Context) {
    val opened = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        runCatching {
            context.startActivity(Intent(Settings.Panel.ACTION_WIFI))
            true
        }.getOrDefault(false)
    } else false
    if (!opened) {
        runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
    }
}

/**
 * Non-blocking 3-step connection overlay docked cleanly above the bottom tab bar.
 * Shows live H2 SX handshake progress (`1 BT` -> `2 Wi-Fi Direct` -> `3 TFT Stream`)
 * without ever blocking Search, map pan/zoom, or route planning.
 */
@Composable
private fun BikeConnectionStepOverlayBar(
    linkStatus: LinkStatus,
    pairedBikeName: String?,
    wifiNetworkConnected: Boolean,
    wifiNetworkName: String?,
    showCockpitJump: Boolean,
    onOpenWifiPanel: () -> Unit,
    onOpenCockpit: () -> Unit,
    onDismissIdle: (() -> Unit)?,
) {
    val step = when (linkStatus) {
        LinkStatus.DISCONNECTED -> 0
        LinkStatus.LISTENING_BT, LinkStatus.NEGOTIATING_BT -> 1
        LinkStatus.JOINING_WIFI_DIRECT -> 2
        LinkStatus.CONNECTING_TCP -> 3
        LinkStatus.CONNECTED -> 4
    }
    val wifiBlocksLink = wifiNetworkConnected && linkStatus != LinkStatus.CONNECTED
    val headline = when {
        linkStatus == LinkStatus.CONNECTED -> "H2 SX TFT connected · 864×320 stream ready"
        wifiBlocksLink -> {
            val ssid = wifiNetworkName?.let { "\"$it\"" } ?: "Wi-Fi"
            "On $ssid — drop Wi-Fi network for H2 SX Direct"
        }
        linkStatus == LinkStatus.LISTENING_BT ->
            "Step 1/3 · Searching for ${pairedBikeName ?: "H2 SX"} (turn ignition ON)"
        linkStatus == LinkStatus.NEGOTIATING_BT ->
            "Step 1/3 · Negotiating H2 SX Bluetooth link…"
        linkStatus == LinkStatus.JOINING_WIFI_DIRECT ->
            "Step 2/3 · Joining H2 SX Wi-Fi Direct…"
        linkStatus == LinkStatus.CONNECTING_TCP ->
            "Step 3/3 · Opening 864×320 TFT screen stream…"
        else -> "H2 SX link standby"
    }
    val dotColor = when {
        linkStatus == LinkStatus.CONNECTED -> KawahariPalette.KawasakiBright
        else -> KawahariPalette.AmberAlert
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(KawahariPalette.VoidBlack)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = headline,
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = if (linkStatus == LinkStatus.CONNECTED) KawahariPalette.KawasakiBright else KawahariPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (wifiBlocksLink) {
                    Text(
                        text = "DROP WI-FI ›",
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = KawahariPalette.AmberAlert,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(KawahariPalette.AmberAlert.copy(alpha = 0.14f))
                            .border(1.dp, KawahariPalette.AmberAlert.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenWifiPanel)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                } else if (showCockpitJump) {
                    Text(
                        text = "COCKPIT ›",
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = KawahariPalette.KawasakiBright,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(KawahariPalette.KawasakiTint)
                            .clickable(onClick = onOpenCockpit)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                if (onDismissIdle != null) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onDismissIdle),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Hide connection banner",
                            tint = KawahariPalette.TextMuted,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }

        // Compact 3-segment live step strip: 1 BT | 2 Wi-Fi Direct | 3 TFT Live
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(KawahariPalette.CarbonSurface)
                .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(6.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepPillSegment("1 · Bluetooth", active = step == 1, done = step > 1, modifier = Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(14.dp).background(KawahariPalette.HairlineBorder))
            StepPillSegment("2 · Wi-Fi Direct", active = step == 2, done = step > 2, modifier = Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(14.dp).background(KawahariPalette.HairlineBorder))
            StepPillSegment("3 · TFT Stream", active = step == 3, done = step >= 4, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun StepPillSegment(
    label: String,
    active: Boolean,
    done: Boolean,
    modifier: Modifier = Modifier,
) {
    val bg = when {
        done -> KawahariPalette.KawasakiTint.copy(alpha = 0.50f)
        active -> KawahariPalette.AmberAlert.copy(alpha = 0.14f)
        else -> Color.Transparent
    }
    val fg = when {
        done -> KawahariPalette.KawasakiBright
        active -> KawahariPalette.AmberAlert
        else -> KawahariPalette.TextMuted
    }
    Row(
        modifier = modifier
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (done) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(11.dp))
            Spacer(Modifier.width(3.dp))
        }
        Text(
            text = label,
            fontFamily = KawahariFonts.Display,
            fontSize = 10.sp,
            fontWeight = if (active || done) FontWeight.Bold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
