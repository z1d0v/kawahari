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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BluetoothAudio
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.AppThemeMode
import io.github.z1d0v.kawahari.BuildConfig
import io.github.z1d0v.kawahari.RouteLineColor
import io.github.z1d0v.kawahari.nav.data.RegionCoverageStatus
import io.github.z1d0v.kawahari.nav.data.RegionSpec
import io.github.z1d0v.kawahari.service.AudioOutputMode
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
            if (coveringPack != null && coveringPack != status.region.id && coveringPack != "_routing") {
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = KawahariPalette.TextPrimary,
                    maxLines = 1,
                )
                Text(
                    text = "Maps, voice guidance, appearance & H2 SX link",
                    fontSize = 12.sp,
                    color = KawahariPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Only surface permission prompt card when a permission is actually missing!
        if (!navPermsOk || !bikePermsOk) {
            MachinedCard(highlighted = !hasFineLoc) {
                SectionLabel("Permissions")
                TelemetryCheckStrip(
                    items = listOf(
                        TelemetryCheckItem("GPS", hasFineLoc, warnWhenFalse = true),
                        TelemetryCheckItem("Notify", hasNotif, warnWhenFalse = false),
                        TelemetryCheckItem("BT Dash", hasBt, warnWhenFalse = true),
                        TelemetryCheckItem("Wi-Fi P2P", hasWifiNearby, warnWhenFalse = true),
                    ),
                )
                if (!navPermsOk) {
                    Button(
                        onClick = onRequestPermissions,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KawahariPalette.KawasakiBright,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Grant Location & Notification Permissions",
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onRequestBikePermissions,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Grant Bluetooth & Wi-Fi Direct for H2 SX",
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = KawahariPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // 1. Offline Maps & Global Routing (Collapsed by default, expands on demand!)
        OfflineMapsSection(
            statuses = statuses,
            initialSelectedRegionId = initialSelectedRegionId,
            hasFineLoc = hasFineLoc,
            gpsProvider = gpsProvider,
            liveLocation = liveLocation,
            progress = progress,
            usedBytes = usedBytes,
            freeBytes = freeBytes,
            statusForRegion = { spec -> container.mapPackManager.statusFor(spec) },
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

        // 2. Map & Appearance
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
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = "Show Businesses & POIs",
                subtitle = "Rich places on phone map; dash stays focused on roads",
                checked = prefs.showBusinesses,
                onCheckedChange = { enabled -> controller.updatePreferences { it.copy(showBusinesses = enabled) } },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = "Live Fused + 1 Hz GNSS",
                subtitle = if (gnssActive) "Active · ${gpsProvider.uppercase()}" else "Instant indoor/outdoor position lock",
                checked = prefs.useLiveGnss,
                onCheckedChange = { enabled ->
                    controller.updatePreferences { it.copy(useLiveGnss = enabled) }
                    if (enabled) controller.gnssLocation.start() else controller.gnssLocation.stop()
                },
            )
        }

        // 3. Unified Voice & Guidance Card (Audio Output + Intercom Lead-In + Chatty + Walk Haptics)
        MachinedCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = when {
                            audioStatus.isMuted -> Icons.AutoMirrored.Rounded.VolumeOff
                            audioStatus.isBluetoothActive -> Icons.Rounded.BluetoothAudio
                            else -> Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = null,
                        tint = if (audioStatus.isMuted) KawahariPalette.AmberAlert else KawahariPalette.KawasakiBright,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        SectionLabel("Voice & Guidance")
                        Text(
                            text = audioStatus.connectedBtName?.let { "Bluetooth · $it" } ?: audioStatus.activeLabel,
                            fontSize = 12.sp,
                            color = KawahariPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    label = if (audioStatus.isMuted) "MUTED" else "ACTIVE",
                    dotColor = if (audioStatus.isMuted) KawahariPalette.AmberAlert else KawahariPalette.KawasakiBright,
                )
            }

            SegmentedPillRow(
                items = AudioOutputMode.entries,
                selected = audioStatus.mode,
                labelOf = { it.label },
                onSelect = { mode -> controller.setAudioOutputMode(mode) },
            )

            OutlinedButton(
                onClick = { controller.voiceGuidance.speak("In 300 meters, turn right. Speed camera ahead.") },
                enabled = !audioStatus.isMuted,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (audioStatus.isMuted) "Voice Muted" else "Test Voice Prompt",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.SemiBold,
                    color = if (audioStatus.isMuted) KawahariPalette.TextMuted else KawahariPalette.KawasakiBright,
                    maxLines = 1,
                )
            }

            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = "Bluetooth 300 ms Lead-In",
                subtitle = "Prevents helmet intercoms clipping first word",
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
                subtitle = "Vibration cues on foot: double-tap left, pulse right",
                checked = prefs.walkPocketHaptics,
                onCheckedChange = { on -> controller.updatePreferences { it.copy(walkPocketHaptics = on) } },
            )
        }

        // 4. H2 SX Bike Sync, Telemetry & Ride Recording
        MachinedCard {
            SectionLabel("H2 SX Bike & Ride Recording")

            KawahariToggleRow(
                title = "Auto-Sync Bike Clock & Date",
                subtitle = "Syncs H2 SX clock when stationary (units untouched)",
                checked = prefs.autoSyncBikeClock,
                onCheckedChange = { on -> controller.updatePreferences { it.copy(autoSyncBikeClock = on) } },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = "Bike Telemetry Display",
                subtitle = "Show RPM, gear & low-fuel alert in Cockpit & dash",
                checked = prefs.telemetryEnabled,
                onCheckedChange = { enabled -> controller.updatePreferences { it.copy(telemetryEnabled = enabled) } },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = "Auto-Record Trips (>10 km/h)",
                subtitle = "GPS, lean & ride stats with 500 m privacy trim",
                checked = prefs.autoRecordRides,
                onCheckedChange = { enabled -> controller.updatePreferences { it.copy(autoRecordRides = enabled) } },
            )
            HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
            KawahariToggleRow(
                title = "Log Full Telemetry to File",
                subtitle = if (prefs.logTelemetryToFile) {
                    "CSV + GPX ($logsCount files · ${NavFormatters.formatStorageBytes(logsBytes)})"
                } else {
                    "Off — summaries stay in memory only"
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
                        maxLines = 1,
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

        // 5. Collapsible Bike Diagnostics & Info (Zero VIN) + Studio About Ledger
        BikeInfoCard(bikeInfo = bikeInfo)
        AboutStudioSection(appVersion = BuildConfig.VERSION_NAME)
    }
}
