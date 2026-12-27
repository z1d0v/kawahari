package io.github.z1d0v.kawahari.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import io.github.z1d0v.kawahari.AppThemeMode
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.IncomingSharePayload
import io.github.z1d0v.kawahari.KawahariApplication
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.nav.data.GpxCodec
import io.github.z1d0v.kawahari.nav.data.SharedDestinationParser
import io.github.z1d0v.kawahari.service.BikeCompanionHelper
import io.github.z1d0v.kawahari.service.RideForegroundService
import io.github.z1d0v.kawahari.ui.cockpit.CockpitTab
import io.github.z1d0v.kawahari.ui.navigation.LiveRideScreen
import io.github.z1d0v.kawahari.ui.plan.PlanTab
import io.github.z1d0v.kawahari.ui.settings.SettingsAndMapsScreen
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.KawahariTheme

class MainActivity : ComponentActivity() {

    private var pendingAutoConnectBike = false
    private val autoWakeRefreshNonce = mutableIntStateOf(0)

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
        if (container.rideController.prefs.value.useLiveGnss) {
            container.gnssLocation.start()
        }
        if (pendingAutoConnectBike) {
            pendingAutoConnectBike = false
            val hasBt = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
            val hasNearby = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
            if (hasBt && hasNearby) {
                runCatching { RideForegroundService.start(this, autoConnectBike = true) }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val container = (application as KawahariApplication).container
        // Auto-start instant FUSED + 1 Hz GNSS on open whenever permission is already granted;
        // otherwise prompt once on first install so GPS & local map detection work immediately!
        if (container.gnssLocation.hasLocationPermission()) {
            if (container.rideController.prefs.value.useLiveGnss) {
                container.gnssLocation.start()
            }
        } else {
            val prefs = getSharedPreferences("kawahari_onboarding", MODE_PRIVATE)
            if (!prefs.getBoolean("prompted_initial_permissions", false)) {
                prefs.edit().putBoolean("prompted_initial_permissions", true).apply()
                requestNavigationPermissions()
            }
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val container = (application as KawahariApplication).container
        handleIncomingIntent(intent, container)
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
    // Map-first workflow (Waze / CoMaps style): 0 = Plan (Map), 1 = Cockpit (Live Bike Dash).
    // Offline Maps & Bike Setup live cleanly inside the Settings modal opened via the top-right gear icon.
    var selectedTab by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var showPhoneLiveRide by remember { mutableStateOf(false) }
    var focusedMapRegionId by remember { mutableStateOf<String?>(null) }
    val pendingShare by container.pendingShare.collectAsState()
    val linkStatus by container.dashLink.linkStatus.collectAsState()
    var prevLinkStatus by remember { mutableStateOf(linkStatus) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptic = LocalHapticFeedback.current

    val tabs = remember {
        listOf(
            NavTabItem("Plan", Icons.Rounded.Route),
            NavTabItem("Cockpit", Icons.Rounded.Speed),
        )
    }

    // Jump straight to Plan whenever user shares a Google Maps pin or opens a GPX file
    LaunchedEffect(pendingShare) {
        if (pendingShare != null) {
            showSettings = false
            showPhoneLiveRide = false
            selectedTab = 0
        }
    }

    // Automatically hand off from phone nav / Plan to Cockpit when the physical H2 SX connects
    LaunchedEffect(linkStatus) {
        if (linkStatus == LinkStatus.CONNECTED && prevLinkStatus != LinkStatus.CONNECTED) {
            showSettings = false
            showPhoneLiveRide = false
            selectedTab = 1
        }
        prevLinkStatus = linkStatus
    }

    // Settings renders above both LiveRideScreen and Scaffold so Back returns cleanly to active navigation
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
                        val bikeDotColor = if (linkStatus == LinkStatus.CONNECTED) {
                            KawahariPalette.KawasakiBright
                        } else {
                            KawahariPalette.AmberAlert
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
                            // Razor-thin 2dp Kawasaki Green trellis indicator along top edge of active tab
                            if (active) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .width(52.dp)
                                        .height(2.dp)
                                        .background(KawahariPalette.KawasakiBright),
                                )
                            }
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
                    onOpenPhoneRideView = { showPhoneLiveRide = true },
                    onRequestBikePermissions = { onRequestBikePermissions(true) },
                    onEnableAutoWake = onEnableAutoWake,
                )
            }
        }
    }
}
