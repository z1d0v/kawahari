package io.github.z1d0v.kawahari.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.view.WindowCompat
import io.github.z1d0v.kawahari.AppThemeMode
import io.github.z1d0v.kawahari.BuildConfig
import kotlinx.coroutines.launch
import java.util.Locale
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

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        val container = (application as KawahariApplication).container
        if (container.rideController.prefs.value.useLiveGnss) {
            container.gnssLocation.start()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                requestRidePermissions()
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
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }
            KawahariTheme(appThemeMode = prefs.appThemeMode) {
                KawahariRoot(
                    container = container,
                    onRequestPermissions = { requestRidePermissions() },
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

    private fun requestRidePermissions() {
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
}

private data class NavTabItem(val label: String, val icon: ImageVector)

@Composable
private fun KawahariRoot(
    container: AppContainer,
    onRequestPermissions: () -> Unit,
) {
    // Map-first workflow (Waze / CoMaps style): 0 = Plan (Map), 1 = Cockpit (Live Bike Dash).
    // Offline Maps & Bike Setup live cleanly inside the Settings modal opened via the top-right gear icon.
    var selectedTab by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var showPhoneLiveRide by remember { mutableStateOf(false) }
    var focusedMapRegionId by remember { mutableStateOf<String?>(null) }
    val pendingShare by container.pendingShare.collectAsState()
    val linkStatus by container.dashLink.linkStatus.collectAsState()
    val updateState by container.appUpdateManager.state.collectAsState()
    var dismissedUpdateTag by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    // Quietly check GitHub Releases in the background on every app open
    LaunchedEffect(Unit) {
        container.appUpdateManager.checkForUpdates(silent = true)
    }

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
            selectedTab = 0
        }
    }

    // Automatically bring Cockpit forward when the physical H2 SX connects
    LaunchedEffect(linkStatus) {
        if (linkStatus == LinkStatus.CONNECTED) {
            showSettings = false
            selectedTab = 1
        }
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
                onExit = { showPhoneLiveRide = false },
            )
        }
        return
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
            )
        }
        return
    }

    val promptUpdate = updateState.available?.takeIf { it.tagName != dismissedUpdateTag }
    if (promptUpdate != null) {
        val mb = if (promptUpdate.sizeBytes > 0L) {
            String.format(Locale.US, " (~%.0f MB)", promptUpdate.sizeBytes / (1024.0 * 1024.0))
        } else ""
        AlertDialog(
            onDismissRequest = {
                if (!updateState.downloading) dismissedUpdateTag = promptUpdate.tagName
            },
            containerColor = KawahariPalette.CarbonSurface,
            titleContentColor = KawahariPalette.TextPrimary,
            textContentColor = KawahariPalette.TextSecondary,
            title = {
                Text(
                    text = "Update Available • ${promptUpdate.tagName}",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = KawahariPalette.KawasakiBright,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when {
                        updateState.downloading -> {
                            Text(
                                text = "Downloading ${promptUpdate.apkName} • ${updateState.sizeSummary}",
                                fontFamily = KawahariFonts.Mono,
                                fontSize = 12.sp,
                                color = KawahariPalette.TextPrimary,
                            )
                            if (updateState.totalBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { updateState.fraction },
                                    color = KawahariPalette.KawasakiBright,
                                    trackColor = KawahariPalette.VoidBlack,
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                )
                                Text(
                                    text = "${updateState.percentInt}%",
                                    fontFamily = KawahariFonts.Mono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = KawahariPalette.KawasakiBright,
                                )
                            } else {
                                LinearProgressIndicator(
                                    color = KawahariPalette.KawasakiBright,
                                    trackColor = KawahariPalette.VoidBlack,
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                )
                            }
                        }
                        updateState.downloadedApk != null -> {
                            Text(
                                text = updateState.statusText
                                    ?: "Downloaded and SHA-256 verified. Tap Install to upgrade from v${BuildConfig.VERSION_NAME} to ${promptUpdate.tagName}.",
                                fontSize = 13.sp,
                                color = KawahariPalette.TextPrimary,
                            )
                        }
                        else -> {
                            Text(
                                text = "A newer release (${promptUpdate.tagName}$mb) is available on GitHub. You are currently on v${BuildConfig.VERSION_NAME}. Download, verify SHA-256, and update now?",
                                fontSize = 13.sp,
                                color = KawahariPalette.TextPrimary,
                            )
                            updateState.error?.let { err ->
                                Text(text = err, fontSize = 12.sp, color = KawahariPalette.Redline)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                when {
                    updateState.downloading -> {
                        TextButton(onClick = { container.appUpdateManager.cancelDownload() }) {
                            Text("Cancel", color = KawahariPalette.TextSecondary)
                        }
                    }
                    updateState.downloadedApk != null -> {
                        Button(
                            onClick = { container.appUpdateManager.launchSystemInstaller() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = KawahariPalette.KawasakiBright,
                                contentColor = Color.Black,
                            ),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("INSTALL NOW", fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold)
                        }
                    }
                    else -> {
                        Button(
                            onClick = { scope.launch { container.appUpdateManager.downloadAndPromptInstall(promptUpdate) } },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = KawahariPalette.KawasakiBright,
                                contentColor = Color.Black,
                            ),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("UPDATE NOW", fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            dismissButton = {
                if (!updateState.downloading) {
                    TextButton(onClick = { dismissedUpdateTag = promptUpdate.tagName }) {
                        Text("Later", color = KawahariPalette.TextSecondary)
                    }
                }
            },
        )
    }

    Scaffold(
        containerColor = KawahariPalette.VoidBlack,
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(KawahariPalette.VoidBlack)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(KawahariPalette.CarbonSurface)
                        .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(18.dp))
                        .padding(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tabs.forEachIndexed { idx, tab ->
                        val active = selectedTab == idx
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (active) KawahariPalette.KawasakiTint else Color.Transparent)
                                .border(
                                    width = if (active) 1.dp else 0.dp,
                                    color = if (active) KawahariPalette.KawasakiGreen else Color.Transparent,
                                    shape = RoundedCornerShape(13.dp),
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedTab = idx
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (active) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
                                modifier = Modifier.size(19.dp),
                            )
                            Text(
                                text = "  ${tab.label.uppercase()}",
                                fontFamily = KawahariFonts.Display,
                                fontSize = 11.sp,
                                letterSpacing = 1.0.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) KawahariPalette.KawasakiBright else KawahariPalette.TextSecondary,
                            )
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
                .statusBarsPadding()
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
                    onOpenSettings = {
                        focusedMapRegionId = null
                        showSettings = true
                    },
                    onOpenPhoneRideView = { showPhoneLiveRide = true },
                )
            }
        }
    }
}
