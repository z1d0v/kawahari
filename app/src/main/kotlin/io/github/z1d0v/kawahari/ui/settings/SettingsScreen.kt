package io.github.z1d0v.kawahari.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.AppThemeMode
import io.github.z1d0v.kawahari.BuildConfig
import io.github.z1d0v.kawahari.RouteLineColor
import io.github.z1d0v.kawahari.core.model.DashChromeMode
import io.github.z1d0v.kawahari.dash.render.MapRendererBackend
import io.github.z1d0v.kawahari.nav.data.RegionCoverageStatus
import io.github.z1d0v.kawahari.nav.data.RegionSpec
import io.github.z1d0v.kawahari.ui.common.AudioOutputQuickCard
import io.github.z1d0v.kawahari.ui.common.NavFormatters
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import io.github.z1d0v.kawahari.ui.theme.KawahariToggleRow
import io.github.z1d0v.kawahari.ui.theme.MachinedCard
import io.github.z1d0v.kawahari.ui.theme.SectionLabel
import io.github.z1d0v.kawahari.ui.theme.SegmentedPillRow
import io.github.z1d0v.kawahari.ui.theme.StatusPill
import io.github.z1d0v.kawahari.ui.theme.TelemetryCheckItem
import io.github.z1d0v.kawahari.ui.theme.TelemetryCheckStrip
import kotlinx.coroutines.launch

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

    fun triggerDownload(region: RegionSpec, customServerUrl: String) {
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
                    .clip(RoundedCornerShape(10.dp))
                    .background(KawahariPalette.CarbonSurface)
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(10.dp)),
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(KawahariPalette.VoidBlack)
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(8.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RouteLineColor.entries.forEachIndexed { idx, colorOpt ->
                    if (idx > 0) {
                        Box(Modifier.width(1.dp).height(18.dp).background(KawahariPalette.HairlineBorder))
                    }
                    val selected = prefs.routeLineColor == colorOpt
                    val swatch = if (colorOpt == RouteLineColor.BLUE) KawahariPalette.RouteCyan else KawahariPalette.KawasakiBright
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .background(if (selected) KawahariPalette.ElevatedSlate else Color.Transparent)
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
                                .size(8.dp)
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
                    "Saves uncompressed CSV + GPX ($logsCount files · ${NavFormatters.formatStorageBytes(logsBytes)})"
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

        // 3b. Persisted Mode, Powertrain & KECS Suspension Setup + Bike Info Ledger (Zero VIN)
        BikeSetupCard(
            bikeInfo = bikeInfo,
            isLive = rideState.linkStatus == io.github.z1d0v.kawahari.core.model.LinkStatus.CONNECTED,
        )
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
            TelemetryCheckStrip(
                items = listOf(
                    TelemetryCheckItem("GPS", hasFineLoc, warnWhenFalse = true),
                    TelemetryCheckItem("Notify", hasNotif, warnWhenFalse = false),
                    TelemetryCheckItem("BT Dash", hasBt, warnWhenFalse = false),
                    TelemetryCheckItem("Wi-Fi P2P", hasWifiNearby, warnWhenFalse = false),
                ),
            )
            if (!navPermsOk) {
                Button(
                    onClick = onRequestPermissions,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KawahariPalette.KawasakiGreen,
                        contentColor = Color.Black,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Grant Navigation Permissions", fontFamily = KawahariFonts.Display, fontWeight = FontWeight.Bold)
                }
            } else if (!bikePermsOk) {
                OutlinedButton(
                    onClick = onRequestBikePermissions,
                    shape = RoundedCornerShape(10.dp),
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
            KawahariToggleRow(
                title = "Auto-Sync Bike Clock & Date",
                subtitle = "Updates H2 SX clock & date when stationary if off from phone (units & shift lamp untouched)",
                checked = prefs.autoSyncBikeClock,
                onCheckedChange = { on -> controller.updatePreferences { it.copy(autoSyncBikeClock = on) } },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            SectionLabel("864×320 Dash Layout Mode")
            SegmentedPillRow(
                items = listOf(DashChromeMode.VIEWPORT_NO_CHROME, DashChromeMode.FULL_864x320),
                selected = rideState.chromeMode,
                labelOf = {
                    when (it) {
                        DashChromeMode.VIEWPORT_NO_CHROME -> "Clean Viewport"
                        DashChromeMode.FULL_864x320 -> "Full Cluster"
                    }
                },
                onSelect = { controller.setChromeMode(it) },
            )

            if (prefs.showDeveloperBench) {
                SectionLabel("Dash Map Engine (${mapStats.statusNote})")
                val realBackends = listOf(MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY, MapRendererBackend.MAPLIBRE_SNAPSHOTTER)
                SegmentedPillRow(
                    items = realBackends,
                    selected = mapStats.backend.takeIf { it in realBackends } ?: MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY,
                    labelOf = {
                        when (it) {
                            MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY -> "VirtualDisplay"
                            MapRendererBackend.MAPLIBRE_SNAPSHOTTER -> "Snapshotter"
                            MapRendererBackend.MOCK_GRID -> "VirtualDisplay"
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

        // 5 & 6. Offline Maps & Offline Storage
        OfflineMapsSection(
            statuses = statuses,
            initialSelectedRegionId = initialSelectedRegionId,
            hasFineLoc = hasFineLoc,
            gpsProvider = gpsProvider,
            liveLocation = liveLocation,
            progress = progress,
            usedBytes = usedBytes,
            freeBytes = freeBytes,
            onRequestPermissions = onRequestPermissions,
            onDownloadRegion = { region, serverUrl -> triggerDownload(region, serverUrl) },
            onDeleteRegion = { status -> triggerDelete(status) },
            onSyncFullPackFromManifest = { manifestUrl ->
                scope.launch {
                    container.mapPackDownloader.downloadFullPackFromManifest(manifestUrl)
                    refreshNonce++
                }
            },
        )

        // 7. About — Studio Card & Structured Key-Value Ledger
        AboutStudioSection(appVersion = BuildConfig.VERSION_NAME)
    }
}
