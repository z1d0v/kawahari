package io.github.z1d0v.kawahari.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.AppThemeMode
import io.github.z1d0v.kawahari.BuildConfig
import io.github.z1d0v.kawahari.RouteLineColor
import io.github.z1d0v.kawahari.core.model.BikeProfileInfo
import io.github.z1d0v.kawahari.core.model.DashChromeMode
import io.github.z1d0v.kawahari.dash.render.MapRendererBackend
import io.github.z1d0v.kawahari.nav.data.DownloadProgress
import io.github.z1d0v.kawahari.nav.data.RegionCatalog
import io.github.z1d0v.kawahari.nav.data.RegionCoverageStatus
import io.github.z1d0v.kawahari.nav.data.RegionSpec
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsAndMapsScreen(
    container: AppContainer,
    initialSelectedRegionId: String? = null,
    onClose: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestBikePermissions: () -> Unit = onRequestPermissions,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val controller = container.rideController
    val prefs by controller.prefs.collectAsState()
    val rideState by controller.state.collectAsState()
    val mapStats by controller.mapLibreLayer.stats.collectAsState()
    val progress by container.mapPackDownloader.progress.collectAsState()
    val gnssActive by controller.gnssLocation.active.collectAsState()
    val liveLocation by controller.gnssLocation.location.collectAsState()
    val gpsProvider by controller.gnssLocation.providerName.collectAsState()
    val audioStatus by controller.voiceGuidance.routeStatus.collectAsState()
    val bikeInfo by controller.bikeInfo.collectAsState()
    val scope = rememberCoroutineScope()

    var refreshNonce by remember { mutableIntStateOf(0) }
    val logsBytes = remember(refreshNonce) { controller.rideRecorder.storedLogsBytes() }
    val logsCount = remember(refreshNonce) { controller.rideRecorder.storedLogsCount() }
    val statuses = remember(refreshNonce, progress.active) {
        container.mapPackManager.allRegionStatuses()
    }
    val usedBytes = remember(refreshNonce, progress.active) {
        container.mapPackManager.totalUsedBytes()
    }
    val freeBytes = remember(refreshNonce, progress.active) {
        runCatching { StatFs(context.filesDir.absolutePath).availableBytes }.getOrDefault(0L)
    }

    val detectedRegion = remember(liveLocation) {
        liveLocation?.let { RegionCatalog.detectRegion(it) }
    }
    var selectedRegionId by remember(initialSelectedRegionId) {
        mutableStateOf(initialSelectedRegionId)
    }
    var showPackServerDrawer by remember { mutableStateOf(false) }
    var customServerUrl by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (controller.gnssLocation.hasLocationPermission() && prefs.useLiveGnss && !gnssActive) {
            controller.gnssLocation.start()
        }
    }

    fun hasPerm(p: String): Boolean =
        ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    val hasFineLoc = hasPerm(Manifest.permission.ACCESS_FINE_LOCATION)
    val hasBt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) hasPerm(Manifest.permission.BLUETOOTH_CONNECT) else true
    val hasWifiNearby = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) hasPerm(Manifest.permission.NEARBY_WIFI_DEVICES) else true
    val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) hasPerm(Manifest.permission.POST_NOTIFICATIONS) else true
    val navPermsOk = hasFineLoc && hasNotif
    val bikePermsOk = hasBt && hasWifiNearby

    fun triggerDownload(region: RegionSpec) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            container.mapPackDownloader.downloadRegion(
                region = region,
                customServerUrl = customServerUrl.takeIf { it.startsWith("http") },
            )
            refreshNonce++
        }
    }

    fun triggerDelete(status: RegionCoverageStatus) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            val coveringPack = status.coveredByPackId
            if (coveringPack != null && coveringPack != status.region.id) {
                container.mapPackManager.deletePack(coveringPack)
            } else {
                container.mapPackManager.deleteRegion(status.region)
            }
            refreshNonce++
        }
    }

    val installedCount = statuses.count { it.isInstalled }
    val detectedStatus = detectedRegion?.let { det -> statuses.firstOrNull { it.region.id == det.id } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header with Back button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClose()
                },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(KawahariPalette.CarbonSurface)
                    .border(1.dp, KawahariPalette.HairlineBorder, CircleShape),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = KawahariPalette.TextPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Settings",
                    fontFamily = KawahariFonts.Display,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = KawahariPalette.TextPrimary,
                )
                Text(
                    text = "Appearance, audio, bike link & offline maps",
                    fontSize = 12.sp,
                    color = KawahariPalette.TextSecondary,
                )
            }
        }

        // 1. Appearance (Light / Dark / System), Route Line Color & Phone Map Detail
        MachinedCard {
            SectionLabel("Screen Appearance")
            SegmentedPillRow(
                items = AppThemeMode.entries,
                selected = prefs.appThemeMode,
                labelOf = { it.label },
                onSelect = { mode -> controller.updatePreferences { it.copy(appThemeMode = mode) } },
            )

            SectionLabel("Route Line Color")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RouteLineColor.entries.forEach { colorOpt ->
                    val selected = prefs.routeLineColor == colorOpt
                    val swatch = if (colorOpt == RouteLineColor.BLUE) KawahariPalette.RouteCyan else KawahariPalette.KawasakiBright
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) KawahariPalette.KawasakiTint else KawahariPalette.VoidBlack)
                            .border(
                                1.dp,
                                if (selected) swatch else KawahariPalette.HairlineBorder,
                                RoundedCornerShape(10.dp),
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controller.updatePreferences { it.copy(routeLineColor = colorOpt) }
                            }
                            .padding(vertical = 9.dp, horizontal = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(swatch),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = colorOpt.label,
                            fontFamily = KawahariFonts.Display,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) KawahariPalette.TextPrimary else KawahariPalette.TextMuted,
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = "Show Businesses & POIs",
                subtitle = "Rich places on phone map; H2 SX dash stays focused on roads",
                checked = prefs.showBusinesses,
                onCheckedChange = { enabled -> controller.updatePreferences { it.copy(showBusinesses = enabled) } },
            )
        }

        // 2. Voice & Audio Output Routing
        AudioOutputQuickCard(
            status = audioStatus,
            onSelectMode = { mode -> controller.setAudioOutputMode(mode) },
            onTestVoice = { controller.voiceGuidance.speak("In 300 meters, turn right. Speed camera ahead, limit 80.") },
        )

        // 3. Telemetry & Ride Recording
        MachinedCard {
            SectionLabel("Telemetry & Ride Recording")

            KawahariToggleRow(
                title = "Bike Telemetry Display",
                subtitle = "Show RPM, gear & fuel gauge on phone and 864×320 dash",
                checked = prefs.telemetryEnabled,
                onCheckedChange = { enabled -> controller.updatePreferences { it.copy(telemetryEnabled = enabled) } },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = "Auto-Record Trips (>10 km/h)",
                subtitle = "High-precision GPS, lean & stats with 500 m privacy trim",
                checked = prefs.autoRecordRides,
                onCheckedChange = { enabled -> controller.updatePreferences { it.copy(autoRecordRides = enabled) } },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = "Log Full Telemetry to File",
                subtitle = if (prefs.logTelemetryToFile) {
                    "Saves uncompressed CSV + GPX ($logsCount files · ${formatStorageSize(logsBytes)})"
                } else {
                    "Off — summaries stay in memory without raw log files"
                },
                checked = prefs.logTelemetryToFile,
                onCheckedChange = { enabled -> controller.updatePreferences { it.copy(logTelemetryToFile = enabled) } },
            )

            if (logsCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = "CLEAR STORED TELEMETRY LOGS",
                        fontFamily = KawahariFonts.Display,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = KawahariPalette.Redline,
                        modifier = Modifier
                            .clickable {
                                controller.rideRecorder.clearStoredLogs()
                                refreshNonce++
                            }
                            .padding(vertical = 4.dp),
                    )
                }
            }
        }

        // 3b. Bike Info Gathered from Ninja H2 SX SE (Read-Only, Zero VIN Stored)
        BikeInfoCard(bikeInfo = bikeInfo)

        // 4. Navigation Permissions, Voice & Optional H2 SX Dash Link
        MachinedCard(highlighted = !hasFineLoc) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionLabel("Navigation & Optional H2 SX Link")
                StatusPill(
                    label = when {
                        navPermsOk && bikePermsOk -> "ALL READY"
                        navPermsOk -> "NAV READY"
                        else -> "ENABLE GPS"
                    },
                    dotColor = if (navPermsOk) KawahariPalette.KawasakiBright else KawahariPalette.AmberAlert,
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ReadinessBadge("GPS", hasFineLoc, Modifier.weight(1f))
                ReadinessBadge("Notify", hasNotif, Modifier.weight(1f))
                ReadinessBadge("BT Dash", hasBt, Modifier.weight(1f))
                ReadinessBadge("Wi-Fi P2P", hasWifiNearby, Modifier.weight(1f))
            }
            if (!navPermsOk) {
                Button(
                    onClick = onRequestPermissions,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KawahariPalette.KawasakiGreen,
                        contentColor = Color.Black,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Grant Navigation Permissions", fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold)
                }
            } else if (!bikePermsOk) {
                OutlinedButton(
                    onClick = onRequestBikePermissions,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "Enable Optional H2 SX Dash Link (BT & Wi-Fi)",
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = KawahariPalette.TextSecondary,
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = "Live Fused + 1 Hz GNSS",
                subtitle = if (gnssActive) "Active · source: ${gpsProvider.uppercase()}" else "Enable instant indoor/outdoor lock",
                checked = prefs.useLiveGnss,
                onCheckedChange = { enabled ->
                    controller.updatePreferences { it.copy(useLiveGnss = enabled) }
                    if (enabled) controller.gnssLocation.start() else controller.gnssLocation.stop()
                },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = "Bluetooth 300 ms Lead-In",
                subtitle = "Prevents helmet intercoms (Cardo/Sena) or car BT clipping first word",
                checked = prefs.intercomLeadInMs > 0L,
                onCheckedChange = { on -> controller.updatePreferences { it.copy(intercomLeadInMs = if (on) 300L else 0L) } },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = "Less Chatty Voice",
                subtitle = "Announce only imminent turns and speed cameras",
                checked = prefs.lessChattyVoice,
                onCheckedChange = { on -> controller.updatePreferences { it.copy(lessChattyVoice = on) } },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = "Walking Pocket Haptics",
                subtitle = "Eyes-up vibration cues on foot: double-tap left, long pulse right",
                checked = prefs.walkPocketHaptics,
                onCheckedChange = { on -> controller.updatePreferences { it.copy(walkPocketHaptics = on) } },
            )

            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            SectionLabel("864×320 Dash Layout Mode")
            SegmentedPillRow(
                items = DashChromeMode.entries,
                selected = rideState.chromeMode,
                labelOf = {
                    when (it) {
                        DashChromeMode.FULL_864x320 -> "Full Cluster"
                        DashChromeMode.VIEWPORT_NO_CHROME -> "Map Viewport Only"
                    }
                },
                onSelect = { controller.setChromeMode(it) },
            )

            if (prefs.showDeveloperBench) {
                SectionLabel("Dash Map Engine (${mapStats.statusNote})")
                val realBackends = listOf(MapRendererBackend.MAPLIBRE_SNAPSHOTTER, MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY)
                SegmentedPillRow(
                    items = realBackends,
                    selected = mapStats.backend.takeIf { it in realBackends } ?: MapRendererBackend.MAPLIBRE_SNAPSHOTTER,
                    labelOf = {
                        when (it) {
                            MapRendererBackend.MAPLIBRE_SNAPSHOTTER -> "Snapshotter"
                            MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY -> "VirtualDisplay"
                            MapRendererBackend.MOCK_GRID -> "Snapshotter"
                        }
                    },
                    onSelect = { controller.setMapBackend(it) },
                )
            }

            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = "Developer Bench Lab",
                subtitle = "Show fake-dash TCP & switchgear simulator in Cockpit",
                checked = prefs.showDeveloperBench,
                onCheckedChange = { on -> controller.updatePreferences { it.copy(showDeveloperBench = on) } },
            )
        }

        // 5. Offline Maps Section (grouped cleanly at bottom, above Offline Storage)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Offline Maps",
                    fontFamily = KawahariFonts.Display,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = KawahariPalette.TextPrimary,
                )
                Text(
                    text = "$installedCount of ${statuses.size} European riding regions ready",
                    fontSize = 11.sp,
                    color = KawahariPalette.TextSecondary,
                )
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (showPackServerDrawer) KawahariPalette.KawasakiTint else KawahariPalette.CarbonSurface)
                    .border(
                        1.dp,
                        if (showPackServerDrawer) KawahariPalette.KawasakiGreen else KawahariPalette.HairlineBorder,
                        CircleShape,
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showPackServerDrawer = !showPackServerDrawer
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "LAN pack server",
                    tint = if (showPackServerDrawer) KawahariPalette.KawasakiBright else KawahariPalette.TextSecondary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "PACK SERVER",
                    fontFamily = KawahariFonts.Display,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (showPackServerDrawer) KawahariPalette.KawasakiBright else KawahariPalette.TextSecondary,
                )
            }
        }

        AnimatedVisibility(visible = showPackServerDrawer) {
            MachinedCard {
                SectionLabel("Custom LAN Pack Server (Full PMTiles + Search + Cameras)")
                Text(
                    "Run build_pack.py --serve on your PC to sync full offline map tiles, offline FTS search, and speed cameras over Wi-Fi.",
                    fontSize = 11.sp,
                    color = KawahariPalette.TextSecondary,
                )
                OutlinedTextField(
                    value = customServerUrl,
                    onValueChange = { customServerUrl = it },
                    placeholder = {
                        Text("http://192.168.1.50:8088/manifest.json", color = KawahariPalette.TextMuted, fontSize = 12.sp)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = KawahariPalette.KawasakiGreen,
                        unfocusedBorderColor = KawahariPalette.HairlineBorder,
                        focusedTextColor = KawahariPalette.TextPrimary,
                        unfocusedTextColor = KawahariPalette.TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = !progress.active && customServerUrl.trim().startsWith("http"),
                    onClick = {
                        scope.launch {
                            val url = customServerUrl.trim()
                            val manifest = if (url.endsWith(".json")) url else "${url.trimEnd('/')}/manifest.json"
                            container.mapPackDownloader.downloadFullPackFromManifest(manifest)
                            refreshNonce++
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KawahariPalette.KawasakiBright,
                        contentColor = Color.Black,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Sync Full Pack From Server", fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold)
                }
            }
        }

        AnimatedVisibility(visible = progress.active || progress.error != null) {
            DownloadBanner(progress = progress)
        }

        // "You Are Here" GPS Auto-Detected Region Card
        YouAreHereHeroCard(
            hasLocationPermission = hasFineLoc,
            gpsProvider = gpsProvider,
            liveLocationLat = liveLocation?.lat,
            liveLocationLon = liveLocation?.lon,
            detectedStatus = detectedStatus,
            downloading = progress.active,
            isThisDownloading = progress.active && progress.activeRegionId == detectedStatus?.region?.id,
            progress = progress,
            onRequestPermissions = onRequestPermissions,
            onDownload = { detectedStatus?.let { triggerDownload(it.region) } },
            onDelete = { detectedStatus?.let { triggerDelete(it) } },
        )

        // All European Riding Regions
        MachinedCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionLabel("European Riding Regions")
                Text(
                    text = "SEAMLESS CROSS-BORDER",
                    fontFamily = KawahariFonts.Display,
                    fontSize = 9.sp,
                    letterSpacing = 1.0.sp,
                    color = KawahariPalette.TextMuted,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                statuses.forEach { status ->
                    RegionListRow(
                        status = status,
                        isHere = status.region.id == detectedRegion?.id,
                        isSelected = status.region.id == selectedRegionId,
                        downloading = progress.active,
                        isThisDownloading = progress.active && progress.activeRegionId == status.region.id,
                        progress = progress,
                        onSelect = { selectedRegionId = status.region.id },
                        onDownload = { triggerDownload(status.region) },
                        onDelete = { triggerDelete(status) },
                    )
                }
            }
        }

        // 6. Offline Storage (below Offline Maps)
        StorageMeterCard(usedBytes = usedBytes, freeBytes = freeBytes)

        // 7. About — Studio Card & Structured Key-Value Ledger
        AboutStudioSection(appVersion = BuildConfig.VERSION_NAME)
    }
}

@Composable
private fun YouAreHereHeroCard(
    hasLocationPermission: Boolean,
    gpsProvider: String,
    liveLocationLat: Double?,
    liveLocationLon: Double?,
    detectedStatus: RegionCoverageStatus?,
    downloading: Boolean,
    isThisDownloading: Boolean,
    progress: DownloadProgress,
    onRequestPermissions: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    MachinedCard(highlighted = true) {
        if (!hasLocationPermission) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = null,
                    tint = KawahariPalette.RouteCyan,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Detect Your Riding Region",
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = KawahariPalette.TextPrimary,
                    )
                    Text(
                        "Allow GPS so Kawahari suggests the exact offline map where you are.",
                        fontSize = 12.sp,
                        color = KawahariPalette.TextSecondary,
                    )
                }
            }
            Button(
                onClick = onRequestPermissions,
                colors = ButtonDefaults.buttonColors(
                    containerColor = KawahariPalette.KawasakiBright,
                    contentColor = Color.Black,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Enable GPS Detection", fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold)
            }
            return@MachinedCard
        }

        if (detectedStatus == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    label = if (liveLocationLat == null) "LOCKING GPS…" else "GPS ACTIVE",
                    dotColor = KawahariPalette.RouteCyan,
                    pulsing = liveLocationLat == null,
                )
                Text(
                    text = gpsProvider.uppercase(),
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 10.sp,
                    color = KawahariPalette.TextMuted,
                )
            }
            Text(
                text = if (liveLocationLat == null) {
                    "Acquiring location via Android Fused + GNSS… pick any European region below to download now."
                } else {
                    String.format(Locale.US, "Located at %.3f, %.3f — pick a European region below to download.", liveLocationLat, liveLocationLon)
                },
                fontSize = 12.sp,
                color = KawahariPalette.TextSecondary,
            )
            return@MachinedCard
        }

        val region = detectedStatus.region
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusPill(
                label = "YOU ARE HERE · ${gpsProvider.uppercase()}",
                dotColor = KawahariPalette.RouteCyan,
                pulsing = true,
            )
            if (liveLocationLat != null && liveLocationLon != null) {
                Text(
                    text = String.format(Locale.US, "%.3f, %.3f", liveLocationLat, liveLocationLon),
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 10.sp,
                    color = KawahariPalette.TextSecondary,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = region.displayName,
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    color = KawahariPalette.TextPrimary,
                )
                Text(
                    text = region.subtitle,
                    fontSize = 12.sp,
                    color = KawahariPalette.TextSecondary,
                )
            }
            if (detectedStatus.isInstalled) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Installed",
                    tint = KawahariPalette.KawasakiBright,
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReadinessBadge("Curvy Route", detectedStatus.hasRouting, Modifier.weight(1f))
            ReadinessBadge("Offline Map", detectedStatus.hasOfflineMap, Modifier.weight(1f))
            ReadinessBadge("Search", detectedStatus.hasSearchDb, Modifier.weight(1f))
            ReadinessBadge("Cameras", detectedStatus.hasHazardsDb, Modifier.weight(1f))
        }

        if (isThisDownloading) {
            LinearProgressIndicator(
                progress = { if (progress.totalBytes > 0) progress.fraction else 0.35f },
                color = KawahariPalette.KawasakiBright,
                trackColor = KawahariPalette.VoidBlack,
                modifier = Modifier.fillMaxWidth().clip(CircleShape),
            )
        }

        if (!detectedStatus.hasRouting) {
            Button(
                enabled = !downloading,
                onClick = onDownload,
                colors = ButtonDefaults.buttonColors(
                    containerColor = KawahariPalette.KawasakiBright,
                    contentColor = Color.Black,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(46.dp),
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "DOWNLOAD ${region.displayName.uppercase()} (~${region.approxRoutingMb} MB)",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (detectedStatus.isFullOffline) {
                        "Full offline pack ready (${formatStorageSize(detectedStatus.installedBytes)})"
                    } else {
                        "Offline curvy routing ready · tap Pack Server to sync PMTiles"
                    },
                    fontSize = 11.sp,
                    color = KawahariPalette.KawasakiBright,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDelete, enabled = !downloading) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove ${region.displayName}",
                        tint = KawahariPalette.TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RegionListRow(
    status: RegionCoverageStatus,
    isHere: Boolean,
    isSelected: Boolean,
    downloading: Boolean,
    isThisDownloading: Boolean,
    progress: DownloadProgress,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val region = status.region
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) KawahariPalette.ElevatedSlate else KawahariPalette.VoidBlack.copy(alpha = 0.65f))
            .border(
                1.dp,
                when {
                    isSelected -> KawahariPalette.KawasakiBright
                    status.isInstalled -> KawahariPalette.KawasakiGreen.copy(alpha = 0.65f)
                    else -> KawahariPalette.HairlineBorder
                },
                RoundedCornerShape(12.dp),
            )
            .clickable { onSelect() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            status.isFullOffline -> KawahariPalette.KawasakiBright
                            status.hasRouting -> KawahariPalette.KawasakiGreen
                            else -> KawahariPalette.TextMuted.copy(alpha = 0.45f)
                        },
                    ),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = region.displayName,
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = KawahariPalette.TextPrimary,
                    )
                    if (isHere) {
                        Text(
                            text = "HERE",
                            fontFamily = KawahariFonts.Display,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = KawahariPalette.RouteCyan,
                        )
                    }
                    val coveringPack = status.coveredByPackId
                    if (coveringPack != null && coveringPack != status.region.id) {
                        Text(
                            text = "${coveringPack.uppercase()} PACK",
                            fontFamily = KawahariFonts.Display,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = KawahariPalette.KawasakiBright,
                        )
                    }
                }
                Text(
                    text = if (status.hasRouting) {
                        buildList {
                            add("Routing")
                            if (status.hasOfflineMap) add("Map")
                            if (status.hasSearchDb) add("Search")
                            if (status.hasHazardsDb) add("Cameras")
                        }.joinToString(" · ")
                    } else {
                        "${region.subtitle} · ~${region.approxRoutingMb} MB"
                    },
                    fontSize = 11.sp,
                    color = KawahariPalette.TextMuted,
                    maxLines = 1,
                )
            }

            if (status.hasRouting) {
                IconButton(
                    onClick = onDelete,
                    enabled = !downloading,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete ${region.displayName}",
                        tint = KawahariPalette.TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                IconButton(
                    onClick = onDownload,
                    enabled = !downloading,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(KawahariPalette.KawasakiTint)
                        .border(1.dp, KawahariPalette.KawasakiGreen, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Download ${region.displayName}",
                        tint = KawahariPalette.KawasakiBright,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (isThisDownloading) {
            LinearProgressIndicator(
                progress = { if (progress.totalBytes > 0) progress.fraction else 0.35f },
                color = KawahariPalette.KawasakiBright,
                trackColor = KawahariPalette.ElevatedSlate,
                modifier = Modifier.fillMaxWidth().clip(CircleShape),
            )
        }
    }
}

@Composable
private fun DownloadBanner(progress: DownloadProgress) {
    MachinedCard(highlighted = progress.active) {
        if (progress.active) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = progress.label,
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = KawahariPalette.KawasakiBright,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${progress.bytesDownloaded / (1024 * 1024)} MB",
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 11.sp,
                    color = KawahariPalette.TextPrimary,
                )
            }
            if (progress.totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { progress.fraction },
                    color = KawahariPalette.KawasakiBright,
                    trackColor = KawahariPalette.VoidBlack,
                    modifier = Modifier.fillMaxWidth().clip(CircleShape),
                )
            } else {
                LinearProgressIndicator(
                    color = KawahariPalette.KawasakiBright,
                    trackColor = KawahariPalette.VoidBlack,
                    modifier = Modifier.fillMaxWidth().clip(CircleShape),
                )
            }
        } else if (progress.error != null) {
            Text(progress.error!!, color = KawahariPalette.Redline, fontSize = 12.sp)
        }
    }
}

@Composable
private fun BikeInfoCard(bikeInfo: BikeProfileInfo) {
    MachinedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel("Bike Info (Read-Only)")
            val syncText = if (bikeInfo.lastSyncedAtMs > 0L) {
                SimpleDateFormat("MMM d · HH:mm", Locale.US).format(Date(bikeInfo.lastSyncedAtMs))
            } else {
                "NOT SYNCED"
            }
            Text(
                text = syncText,
                fontFamily = KawahariFonts.Mono,
                fontSize = 10.sp,
                color = if (bikeInfo.hasAnyData) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
            )
        }

        if (!bikeInfo.hasAnyData) {
            Text(
                text = "Optional — connect a Kawasaki Ninja H2 SX SE to display odometer, service reminders, battery voltage, dash hardware part number, and mySPIN version. Works fully standalone without a bike; VIN is never stored.",
                style = TextStyle(
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    lineBreak = LineBreak.Heading,
                    color = KawahariPalette.TextSecondary,
                ),
            )
        } else {
            val rows = listOf(
                "Total Odometer" to (bikeInfo.odometerKm?.let { String.format(Locale.US, "%,d km", it) } ?: "—"),
                "Maintenance / Service" to (bikeInfo.serviceReminderText ?: "—"),
                "Battery / Coolant" to listOfNotNull(
                    bikeInfo.batteryVoltage?.let { String.format(Locale.US, "%.1f V", it) },
                    bikeInfo.coolantTempC?.let { "$it °C" },
                ).joinToString(" · ").ifBlank { "—" },
                "ECU Fault Codes" to if (bikeInfo.faultCodes.isEmpty()) "None (OK)" else bikeInfo.faultCodes.joinToString(", ") { "0x%04X".format(it) },
                "Dash Unit" to (bikeInfo.dashModel ?: "ICC_6_5"),
                "Part Number" to (bikeInfo.partNumber ?: "—"),
                "mySPIN Protocol" to (bikeInfo.mySpinProtocolVersion ?: "2.0.9"),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(KawahariPalette.VoidBlack.copy(alpha = 0.45f))
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(10.dp)),
            ) {
                rows.forEachIndexed { idx, (label, value) ->
                    if (idx > 0) {
                        HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
                    }
                    BikeInfoRow(label = label, value = value)
                }
            }
        }
    }
}

@Composable
private fun BikeInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, fontSize = 12.sp, color = KawahariPalette.TextSecondary)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = TextStyle(
                fontFamily = KawahariFonts.Mono,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
                color = KawahariPalette.TextPrimary,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StorageMeterCard(usedBytes: Long, freeBytes: Long) {
    val totalRelevant = (usedBytes + freeBytes).coerceAtLeast(1L)
    val usedFraction = (usedBytes.toFloat() / totalRelevant.toFloat()).coerceIn(0f, 1f)

    MachinedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Storage, contentDescription = null, tint = KawahariPalette.TextSecondary, modifier = Modifier.size(16.dp))
                SectionLabel("Offline Storage")
            }
            Text(
                text = "${formatStorageSize(usedBytes)} used · ${formatStorageSize(freeBytes)} free",
                style = TextStyle(
                    fontFamily = KawahariFonts.Mono,
                    fontSize = 11.sp,
                    fontFeatureSettings = "tnum",
                    color = KawahariPalette.TextSecondary,
                ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(KawahariPalette.VoidBlack),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = usedFraction.coerceAtLeast(if (usedBytes > 0L) 0.03f else 0f))
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(KawahariPalette.KawasakiBright),
            )
        }
    }
}

private fun formatStorageSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.1f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.0f MB", mb)
    }
}

@Composable
private fun ReadinessBadge(
    label: String,
    ok: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (ok) KawahariPalette.KawasakiTint else KawahariPalette.VoidBlack)
            .border(
                1.dp,
                if (ok) KawahariPalette.KawasakiGreen else KawahariPalette.HairlineBorder,
                RoundedCornerShape(8.dp),
            )
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (ok) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
        )
    }
}

@Composable
private fun AboutStudioSection(appVersion: String) {
    val uriHandler = LocalUriHandler.current
    val haptic = LocalHapticFeedback.current
    val accentHairline = KawahariPalette.KawasakiGreen.copy(alpha = 0.45f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionLabel("About")

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(KawahariPalette.CarbonSurface)
                .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(14.dp)),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KawahariPalette.VoidBlack)
                            .border(1.dp, accentHairline, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        KawahariLogoMark(size = 38.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Kawahari 川針",
                                fontFamily = KawahariFonts.Display,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                color = KawahariPalette.TextPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(KawahariPalette.KawasakiTint)
                                    .border(1.dp, accentHairline, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "v$appVersion",
                                    style = TextStyle(
                                        fontFamily = KawahariFonts.Mono,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 11.sp,
                                        fontFeatureSettings = "tnum",
                                        color = KawahariPalette.KawasakiBright,
                                    ),
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Offline maps & H2 SX navigation",
                            fontSize = 12.sp,
                            color = KawahariPalette.TextSecondary,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = "川 (kawa, river) + 針 (hari, needle) — Kawasaki's River Mark meeting the crisp directional blade of a touring compass.",
                    style = TextStyle(
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        lineBreak = LineBreak.Heading,
                        color = KawahariPalette.TextSecondary,
                    ),
                )
            }

            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            AboutMetaRow(
                label = "Developed by",
                value = "z1d0v",
                accentValue = true,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    runCatching { uriHandler.openUri("https://github.com/z1d0v") }
                },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            AboutMetaRow(
                label = "Source",
                value = "z1d0v/kawahari",
                accentValue = true,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    runCatching { uriHandler.openUri("https://github.com/z1d0v/kawahari") }
                },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            AboutMetaRow(label = "Modes", value = "Standalone phone · H2 SX TFT")
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            AboutMetaRow(label = "Bike link", value = "Read-only mySPIN · Zero VIN")
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            AboutMetaRow(label = "Privacy", value = "No accounts, ads, or tracking")
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            AboutMetaRow(label = "Map & routing", value = "MapLibre · OpenFreeMap · BRouter")
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            AboutMetaRow(label = "License", value = "MIT")
        }
    }
}

@Composable
private fun AboutMetaRow(
    label: String,
    value: String,
    accentValue: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = KawahariPalette.TextSecondary,
        )
        Spacer(Modifier.width(12.dp))
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = value,
                style = if (accentValue) {
                    TextStyle(
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = KawahariPalette.KawasakiBright,
                    )
                } else {
                    TextStyle(
                        fontFamily = KawahariFonts.Mono,
                        fontWeight = FontWeight.Normal,
                        fontSize = 11.sp,
                        fontFeatureSettings = "tnum",
                        color = KawahariPalette.TextPrimary.copy(alpha = 0.85f),
                    )
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (onClick != null) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = if (accentValue) KawahariPalette.KawasakiBright else KawahariPalette.TextMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
